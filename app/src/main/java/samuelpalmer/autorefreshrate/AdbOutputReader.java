package samuelpalmer.autorefreshrate;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.Log;

import androidx.annotation.MainThread;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.core.os.HandlerCompat;

import com.tananaev.adblib.AdbBase64;
import com.tananaev.adblib.AdbConnection;
import com.tananaev.adblib.AdbCrypto;
import com.tananaev.adblib.AdbStream;

import java.io.File;
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.NoSuchAlgorithmException;
import java.security.spec.InvalidKeySpecException;

import samuelpalmer.autorefreshrate.utilities.State;

/**
 * Runs an ADB shell command and sends back each line of response text continuously
 */
public class AdbOutputReader extends State {

    private static final String TAG = AdbOutputReader.class.getSimpleName();

    public interface Listener {
        /**
         * Called on the main thread after a complete line of text arrives.
         * Will never be called after a call to {@link #ensureStopped()}.
         */
        @MainThread
        void onLine(String line);
    }

    @Nullable
    private static AdbCrypto adbCrypto;

    private final Handler handler;
    private final String shellCommand;
    private final Listener listener;

    @Nullable
    private Thread thread;

    private volatile boolean isRunning;

    public AdbOutputReader(Context context, String shellCommand, Listener listener) {
        this.shellCommand = shellCommand;
        this.listener = listener;
        handler = HandlerCompat.createAsync(Looper.getMainLooper());
        getAdbCrypto(context);
    }

    private static void getAdbCrypto(Context context) {
        if (adbCrypto != null)
            return;

        File privateKey = new File(context.getFilesDir(), "id_rsa");
        File publicKey = new File(context.getFilesDir(), "id_rsa.pub");

        try {
            if (privateKey.exists() && publicKey.exists()) {
                // The keys were previously generated, so we'll re-use them so the user doesn't have to re-authorise our app with ADB
                adbCrypto = AdbCrypto.loadAdbKeyPair(androidBase64, privateKey, publicKey);
            } else {
                // This must be our first time, so we'll generate the keys. The user will have to authorise our app.
                adbCrypto = AdbCrypto.generateAdbKeyPair(androidBase64);
                adbCrypto.saveAdbKeyPair(privateKey, publicKey);
            }
        } catch (IOException | NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new RuntimeException(e);
        }
    }

    private static final AdbBase64 androidBase64 = data -> Base64.encodeToString(data, Base64.NO_WRAP);

    @Override
    protected void start() {
        isRunning = true;
        thread = new Thread(() -> monitorLogStream(shellCommand, adbCrypto, listener), getClass().getSimpleName());
        thread.start();
    }

    @Override
    protected void stop() {
        // Marking as stopped straight away so that the thread will see that it's ok to finish up
        isRunning = false;

        // Interrupting the thread to break it out of its loop without waiting for the next response data payload
        assert thread != null;
        thread.interrupt();
        try {
            // Waiting for the thread to finish to ensure we cleanly disconnect from ADB
            // Don't want to leave anything behind in case it causes issues
            thread.join();
        } catch (InterruptedException e) {
            // We didn't get wait for the thread to finish, but we can live with that
            Log.w(TAG, "Interrupted while waiting for ADB reader thread to clean up", e);
        }

        thread = null;
    }

    /**
     * Runs the bulk of the work in a worker thread so we don't hold up the UI
     */
    @WorkerThread
    private void monitorLogStream(String shellCommand, AdbCrypto crypto, Listener listener) {
        // Doing all ADB code in worker thread because the OS doesn't allow network comms in main thread

        // Connect to ADB server
        try (Socket socket = new Socket("localhost", 5555)) {
            try (AdbConnection connection = AdbConnection.create(socket, crypto)) {
                connection.connect();

                // Send ADB command
                try (AdbStream stream = connection.open("shell:" + shellCommand)) {
                    // Start processing response data
                    StringBuilder buffer = new StringBuilder();

                    while (isRunning) {
                        // Reading the next chunk of data
                        byte[] chunkBytes;
                        try {
                            chunkBytes = stream.read();
                        } catch (InterruptedException e) {
                            // This probably means the client has asked us to stop, but we have no guarantee that's the case.
                            // So we'll ignore the interruption and rely on the running flag instead.
                            continue;
                        }

                        // Decoding chunk
                        String chunkText = new String(chunkBytes, StandardCharsets.US_ASCII); // Using ASCII because we don't care about special characters here
                        buffer.append(chunkText);

                        // Splitting chunk into lines
                        while (true) {
                            int lineBreakIndex = buffer.indexOf("\n");
                            if (lineBreakIndex < 0)
                                break;

                            String line = buffer.substring(0, lineBreakIndex);

                            // We're still in the worker thread, so we need to post the result back to the main thread
                            handler.post(() -> {
                                if (isRunning)
                                    listener.onLine(line);
                            });

                            buffer.delete(0, lineBreakIndex + 1);
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("ADB comms error", e);
        } catch (InterruptedException e) {
            if (isRunning) {
                // We were interrupted by something external. Not much we can do about that.
                throw new RuntimeException("Unexpectedly interrupted", e);
            }

            // We were interrupted because the client requested us to stop, so exiting cleanly here
        }
    }

}
