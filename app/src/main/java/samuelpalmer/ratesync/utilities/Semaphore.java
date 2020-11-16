package samuelpalmer.ratesync.utilities;

import android.content.Context;
import android.net.LocalServerSocket;

import java.io.Closeable;
import java.io.IOException;

/**
 * Provides mutual exclusion for multiple processes and/or threads. Note that this class itself
 * isn't "thread-safe"; you shouldn't use one instance in multiple threads. Instead, use a different
 * instance in each thread but with the same identifier.
 */
public class Semaphore implements Closeable {

    private static final int TIMEOUT_MILLISECONDS = 10000;
    private LocalServerSocket lock;

    /**
     * @param name Uniquely identifies the lock within this app
     */
    public Semaphore(Context context, String name, long timeoutMillis) {
        long timeout = System.currentTimeMillis() + TIMEOUT_MILLISECONDS;
        String globalName = context.getPackageName() + ":" + name;

        do {
            try {
                lock = new LocalServerSocket(globalName);
            } catch (IOException e) {
                try {
                    //noinspection BusyWait
                    Thread.sleep(1);
                } catch (InterruptedException ignored) {}

                if (System.currentTimeMillis() > timeout)
                    throw new RuntimeException("Locking took longer than " + TIMEOUT_MILLISECONDS + "ms.");
            }
        } while (lock == null);
    }

    @Override
    public void close() throws IOException {
        if (lock == null)
            throw new IllegalStateException("Already closed");

        lock.close();
        lock = null;
    }

}
