package samuelpalmer.autorefreshrate.logcat;

import android.annotation.SuppressLint;
import android.content.Context;

import androidx.annotation.MainThread;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Date;
import java.util.regex.Pattern;

import samuelpalmer.autorefreshrate.BuildConfig;

/**
 * Runs logcat and reports its output in real-time as it arrives.
 */
public abstract class LogcatReader {

    public interface Listener {
        /**
         * Called on the main thread after a complete log line arrives.
         * Will never be called after a call to {@link #stop()}.
         */
        @MainThread
        void onLogLine(String logLine);
    }

    final Listener listener;

    /**
     * Begins listening to logs
     * @param args Command-line arguments to pass to logcat
     */
    public static LogcatReader start(Context context, Args args, Listener listener) {
        if (BuildConfig.DEBUG && isEmulator())
            return new BroadcastLogcatReader(context, args, listener);
        else
            return new AdbLogcatReader(context, args, listener);
    }

    public abstract void stop();

    /** Command-line argumemnts to pass to logcat */
    @SuppressWarnings({"unused", "RedundantSuppression"})
    public static class Args {
        public String buffer;
        public String format;
        public Pattern filter;
        public Date since;
    }

    @SuppressWarnings({"unused", "RedundantSuppression"})
    LogcatReader(Listener listener) {
        this.listener = listener;
    }

    private static boolean isEmulator() {
        // We only want to detect the official Android emulator since that's the one with
        // the special device orientation controls that we can use.
        //
        // Apparently some devices may contain this property but have it set to <c>0</c>, so it's
        // not enough to just check for the property's presence: https://stackoverflow.com/q/46643273/238753
        String qemuValue = getSystemProperty("ro.kernel.qemu");
        return qemuValue != null && qemuValue.equals("1");
    }

    private static String getSystemProperty(@SuppressWarnings("SameParameterValue") String name) {
        try {
            @SuppressLint("PrivateApi")
            Class<?> systemPropertyClazz = Class.forName("android.os.SystemProperties");
            Method getSystemProperty = systemPropertyClazz.getMethod("get", String.class);
            return (String) getSystemProperty.invoke(systemPropertyClazz, name);
        } catch (ClassNotFoundException | NoSuchMethodException | IllegalAccessException | InvocationTargetException e) {
            throw new RuntimeException(e);
        }
    }

}
