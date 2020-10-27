package samuelpalmer.autorefreshrate;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.MainThread;
import androidx.annotation.WorkerThread;
import androidx.core.os.HandlerCompat;

import com.tananaev.adblib.AdbStream;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class LogReader {

    public interface Listener {
        /**
         * Called on the main thread after a complete log line arrives.
         * Will never be called after a call to {@link #stop()}.
         */
        @MainThread
        void onLogLine(String logLine);
    }

    private final AdbStream stream;
    private final Listener listener;
    private final Handler handler;
    private final Thread thread;

    private volatile boolean isRunning;

    /**
     * Begins listening to logs from the ADB stream
     */
    @MainThread
    public LogReader(AdbStream stream, Listener listener) {
        this.stream = stream;
        this.listener = listener;
        isRunning = true;
        handler = HandlerCompat.createAsync(Looper.getMainLooper());
        thread = new Thread(this::monitorLogStream, getClass().getSimpleName());

        thread.start();
    }

    @MainThread
    public void stop() {
        isRunning = false;

        // Interrupting the thread it breaks out of its loop without waiting for the next log data payload
        thread.interrupt();
    }

    @WorkerThread
    private void monitorLogStream() {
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
            } catch (IOException e) {
                // TODO: Test what happens when this gets thrown from the worker thread
                throw new RuntimeException(e);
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
                        listener.onLogLine(line);
                });

                buffer.delete(0, lineBreakIndex + 1);
            }
        }
    }

}
