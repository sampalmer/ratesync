package samuelpalmer.ratesync.adb;

import android.content.Context;
import android.net.TrafficStats;
import android.os.Handler;
import android.os.Looper;
import android.system.ErrnoException;
import android.system.OsConstants;
import android.util.Log;

import androidx.annotation.MainThread;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;
import androidx.core.os.HandlerCompat;

import com.tananaev.adblib.AdbConnection;
import com.tananaev.adblib.AdbCrypto;

import java.io.IOException;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import samuelpalmer.ratesync.utilities.State;

/**
 * Establishes a single ADB connection and runs a single command on it. Not re-using a connection
 * for multiple separate commands/streams because I'm not sure how thread-safe AdbLib is.
 */
public class AdbBackgroundConnection extends State {

    private static final String TAG = AdbBackgroundConnection.class.getSimpleName();
    private static final int DATA_USAGE_TAG = 1;

    private static final int TIMEOUT_CONNECT_MILLIS = 100;
    private static final int TIMEOUT_CONNECTION_ABORT_MILLIS = 5000;
    private static final int TIMEOUT_START_LISTENER_CALL_MILLIS = 2500;
    private static final int TIMEOUT_LISTENER_ABORT_MILLIS = 5000;
    private static final int TIMEOUT_CONNECTION_CLOSE_MILLIS = 5000;
    private static final int TIMEOUT_SOCKET_CONNECTION_MILLIS = 5000;

    public interface ConnectionCallbacks {
        /**
         * Called in a worker thread after the connection is established. This won't be called if
         * the connection fails.
         */
        @WorkerThread
        void onConnected(AdbConnection connection, RunningFlag runningFlag);

        /**
         * Called on the main thread if the connection is not established because the user has not
         * yet granted permanent ADB authorisation to the app
         */
        @MainThread
        void onPermanentAuthMissing();

        /**
         * Called on the main thread if the connection is not established because network debugging
         * is not available
         */
        @MainThread
        void onNetworkDebuggingDisabled();
    }

    public interface RunningFlag {
        /**
         * Call this to determine whether the connection is still in "running" state.
         * After calling {@link State#ensureStopped()}, this will return <c>false</c>, and you
         * should finish your main loop.
         */
        @WorkerThread
        boolean isRunning();
    }

    private final Handler handler;
    private final ConnectionCallbacks connectionCallbacks;
    private final AdbCrypto adbCrypto;

    private volatile CountDownLatch startedConnection;

    /**
     * Whether the ADB connection attempt has finished, regardless of whether it was successful.
     * We need to track this because the connection attempt may hang if we don't hear back from the
     * ADB server
     */
    private volatile boolean finishedConnection;

    /** When the listener has been called with the connection */
    private volatile CountDownLatch startedListenerCall;

    /** Whether the listener has returned */
    private volatile boolean finishedListenerCall;

    @Nullable
    private Thread thread;

    private volatile boolean isRunning;

    @MainThread
    public AdbBackgroundConnection(Context context, ConnectionCallbacks connectionCallbacks) {
        this.connectionCallbacks = connectionCallbacks;
        handler = HandlerCompat.createAsync(Looper.getMainLooper());
        adbCrypto = AdbCryptoStore.getAdbCrypto(context);
    }

    @MainThread
    @Override
    protected void start() {
        isRunning = true;
        startedConnection = new CountDownLatch(1);
        finishedConnection = false;
        startedListenerCall = new CountDownLatch(1);
        finishedListenerCall = false;

        thread = new Thread(() -> monitorLogStream(adbCrypto, connectionCallbacks), getClass().getSimpleName());
        thread.start();
    }

    @MainThread
    @Override
    protected void stop() {
        // Marking as stopped straight away so that the thread's main loop will see that it's ok to
        // finish up
        isRunning = false;

        // The connection thread could hang in the call to .connect(), so we'll interrupt it just in case
        // We need to do this in a loop in case the thread hasn't quite reached the call to .connect
        long connectionAbortStartMillis = System.currentTimeMillis();
        while (!finishedConnection) {
            thread.interrupt();
            try {
                //noinspection BusyWait
                Thread.sleep(1);
            } catch (InterruptedException e) {
                Log.w(TAG, "Interrupted while waiting for connection attempt to abort");
            }

            if (System.currentTimeMillis() >= connectionAbortStartMillis + TIMEOUT_CONNECTION_ABORT_MILLIS)
                throw new RuntimeException("Took longer than " + TIMEOUT_CONNECTION_ABORT_MILLIS + "ms to abort connection attempt");
        }

        // The worker thread might be waiting in a call to AdbStream.read(), so the only way to
        // break out is to interrupt the thread. But we don't want to interrupt if the code is
        // doing something else, such as closing the connection, so we'll wait for the right time.
        try {
            boolean success = startedListenerCall.await(TIMEOUT_START_LISTENER_CALL_MILLIS, TimeUnit.MILLISECONDS);
            if (!success)
                throw new RuntimeException("Took longer than " + TIMEOUT_START_LISTENER_CALL_MILLIS + "ms to start listener call");
        } catch (InterruptedException e) {
            throw new RuntimeException("Interrupted while waiting for the listener to be called", e);
        }

        long listenerFinishStartMillis = System.currentTimeMillis();
        while (!finishedListenerCall) {
            thread.interrupt();
            try {
                //noinspection BusyWait
                Thread.sleep(1);
            } catch (InterruptedException e) {
                Log.w(TAG, "Interrupted while waiting for the listener to finish");
            }

            if (System.currentTimeMillis() >= connectionAbortStartMillis + TIMEOUT_LISTENER_ABORT_MILLIS)
                throw new RuntimeException("Took longer than " + TIMEOUT_LISTENER_ABORT_MILLIS + "ms to abort listener");
        }

        // Interrupting the thread to break it out of its loop without waiting for the next response data payload
        thread.interrupt();
        try {
            // Waiting for the thread to finish to ensure we cleanly disconnect from ADB
            // Don't want to leave anything behind in case it causes issues
            thread.join(TIMEOUT_CONNECTION_CLOSE_MILLIS);
        } catch (InterruptedException e) {
            // We didn't get wait for the thread to finish, but we can live with that
            throw new RuntimeException("Interrupted while waiting for ADB reader thread to clean up", e);
        }

        if (thread.isAlive())
            throw new RuntimeException("Took longer than " + TIMEOUT_CONNECTION_CLOSE_MILLIS + "ms for ADB connection thread to die");

        thread = null;

        // Now that the worker thread is gone, we can safely remove callbacks without worrying about
        // it re-adding them
        handler.removeCallbacks(connectTimedOut);
        handler.removeCallbacks(connectionRefused);
    }

    /**
     * Runs the bulk of the work in a worker thread so we don't hold up the UI and since Android
     * won't let us do network IO on the main thread
     */
    @WorkerThread
    private void monitorLogStream(AdbCrypto crypto, ConnectionCallbacks connectionCallbacks) {
        // Connect to ADB server
        try (Socket socket = new Socket()) {
            // Setting tag to fix android.os.strictmode.UntaggedSocketViolation
            TrafficStats.setThreadStatsTag(DATA_USAGE_TAG);
            socket.connect(new InetSocketAddress("localhost", 5555), TIMEOUT_SOCKET_CONNECTION_MILLIS);

            try (AdbConnection connection = AdbConnection.create(socket, crypto)) {
                handler.postDelayed(connectTimedOut, TIMEOUT_CONNECT_MILLIS);
                startedConnection.countDown();
                try {
                    // This will prompt the user for ADB auth if they haven't granted permanent
                    // authorisation
                    connection.connect();
                } catch (InterruptedException ignored) {
                    // We've aborted the connection from the main thread, so we won't proceed to
                    // the callback
                    return;
                } finally {
                    finishedConnection = true;
                    handler.removeCallbacks(connectTimedOut);
                }

                // Calling the listener while also keeping track of when it's running so we know
                // when to interrupt the thread if necessary
                startedListenerCall.countDown();
                connectionCallbacks.onConnected(connection, () -> isRunning);
                finishedListenerCall = true;
            }
        } catch (IOException e) {
            if (isConnectionRefused(e)) {
                // Network debugging is probably switched off
                handler.post(connectionRefused);
            } else
                throw new RuntimeException("ADB comms error", e);
        } finally {
            // We must record everything as being finished, regardless of whether we crashed or
            // aborted part-way through, so that the main thread doesn't get stuck waiting for this
            // thread to finish.
            startedConnection.countDown();
            finishedConnection = true;
            startedListenerCall.countDown();
            finishedListenerCall = true;
        }
    }

    private final Runnable connectTimedOut = new Runnable() {
        @MainThread
        @Override
        public void run() {
            if (!isStarted()) {
                Log.w(TAG, "Got connection timeout when not started. Ignoring.");
                return;
            }

            connectionCallbacks.onPermanentAuthMissing();
        }
    };

    private final Runnable connectionRefused = new Runnable() {
        @MainThread
        @Override
        public void run() {
            if (!isStarted()) {
                Log.w(TAG, "Got connection refused when not started. Ignoring.");
                return;
            }

            connectionCallbacks.onNetworkDebuggingDisabled();
        }
    };

    /**
     * Determines whether the given exception is a "Connection refused" error. This typically means
     * network debugging is disabled on the target device.
     */
    private static boolean isConnectionRefused(Exception e) {
        if (!(e instanceof ConnectException))
            return false;

        Throwable cause = e.getCause();
        if (!(cause instanceof ErrnoException))
            return false;

        ErrnoException errnoException = (ErrnoException) cause;
        return errnoException.errno == OsConstants.ECONNREFUSED;
    }

}
