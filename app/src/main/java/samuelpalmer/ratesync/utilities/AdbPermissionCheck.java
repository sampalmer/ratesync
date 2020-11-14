package samuelpalmer.ratesync.utilities;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.system.ErrnoException;
import android.system.OsConstants;
import android.util.Log;

import androidx.annotation.MainThread;
import androidx.annotation.WorkerThread;
import androidx.core.os.HandlerCompat;

import com.tananaev.adblib.AdbConnection;
import com.tananaev.adblib.AdbCrypto;

import java.io.IOException;
import java.net.ConnectException;
import java.net.Socket;

import samuelpalmer.ratesync.Adb;
import samuelpalmer.ratesync.utilities.eventhandling.UpdatingEventRegistrar;

/**
 * Determines whether the user has given this app permanent permission to use ADB.
 * Unfortunately, the only way to check this is to make an ADB connection, which
 * can make a permission popup appear.
 *
 * Permission is only considered granted when the user has checked the
 * "Always allow from this computer" box in the permission dialog.
 */
public class AdbPermissionCheck extends State {

    private static final String TAG = AdbPermissionCheck.class.getSimpleName();
    private static final int MAX_CONNECTION_TIME_MILLIS = 100;

    public final UpdatingEventRegistrar onResult = new UpdatingEventRegistrar();

    private final AdbCrypto crypto;
    private final Handler handler;

    private Thread thread;
    private boolean gotResult;
    private boolean isPermanentlyAuthorised;

    @MainThread
    public AdbPermissionCheck(Context context) {
        crypto = Adb.getAdbCrypto(context);
        handler = HandlerCompat.createAsync(Looper.getMainLooper());
    }

    /** Whether the user has granted ADB permission with the "Always allow from this computer" box checked */
    public boolean isPermanentlyAuthorised() {
        if (!isStarted())
            throw new IllegalStateException("Cannot check result before we get it");

        return isPermanentlyAuthorised;
    }

    @MainThread
    @Override
    protected void start() {
        gotResult = false;
        isPermanentlyAuthorised = false;

        handler.postDelayed(connectionFailed, MAX_CONNECTION_TIME_MILLIS);

        thread = new Thread(this::attemptConnection);
        thread.start();
    }

    @MainThread
    @Override
    protected void stop() {
        if (thread != null)
            stopThread();

        handler.removeCallbacks(connectionFailed);
        handler.removeCallbacks(connectionSuccessul);
    }

    @WorkerThread
    private void attemptConnection() {
        try (Socket socket = new Socket("localhost", 5555)) {
            try (AdbConnection connection = AdbConnection.create(socket, crypto)) {
                connection.connect();
            } catch (InterruptedException e) {
                Log.d(TAG, "Interrupted. Aborting connection attempt.", e);
            }

            handler.post(connectionSuccessul);
        } catch (IOException e) {
            if (isConnectFailed(e)) {
                // Network debugging is probably switched off
                handler.post(connectionFailed);
            } else
                throw new RuntimeException(e);
        }
    }

    private static boolean isConnectFailed(IOException e) {
        if (!(e instanceof ConnectException))
            return false;

        Throwable cause = e.getCause();
        if (!(cause instanceof ErrnoException))
            return false;

        ErrnoException errnoException = (ErrnoException) cause;
        return errnoException.errno == OsConstants.ECONNREFUSED;
    }

    private final Runnable connectionFailed = () -> setIsPermanentlyAuthorised(false);
    private final Runnable connectionSuccessul = () -> setIsPermanentlyAuthorised(true);

    @MainThread
    private void setIsPermanentlyAuthorised(boolean result) {
        if (!isStarted()) {
            Log.w(TAG, "Setting connection result to " + result + " when not started. Ignoring.");
            return;
        }

        if (gotResult) {
            Log.d(TAG, "Setting connection result to " + result + " when we already have a result. Ignoring.");
            return;
        }

        stopThread();
        
        isPermanentlyAuthorised = result;
        gotResult = true;
        onResult.report();
    }

    private void stopThread() {
        if (thread == null)
            throw new IllegalStateException("Thread is already stopped");

        thread.interrupt();

        try {
            thread.join();
        } catch (InterruptedException e) {
            Log.w(TAG, "Interrupted while waiting for thread to finish", e);
        }

        thread = null;
    }

}
