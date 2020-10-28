package samuelpalmer.autorefreshrate;

import android.content.Context;

import java.util.Date;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import samuelpalmer.autorefreshrate.logcat.LogcatReader;

/**
 * Monitors NVIDIA Shield device logs to detect the frame rate of currently-playing videos.
 */
public class FrameRateMonitor {

    private final Context context;
    private final Listener listener;

    public interface Listener {
        void onFrameRateReceived(int frameRateFps);
    }

    /** Pattern of the log line that is output when a video first starts playing */
    private static final Pattern startOfVideoFrameRatePattern = Pattern.compile("\\bFrameRate\\b = (\\d+)\\b");

    private LogcatReader logcatReader;

    public FrameRateMonitor(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void start() {
        if (logcatReader != null)
            throw new IllegalStateException("Already started");

        // Checking the clock straight away so we don't miss any log entries in between the start of this method and the ADB call
        Date startTime = new Date();

        LogcatReader.Args logcatArgs = new LogcatReader.Args();
        logcatArgs.buffer = "main";
        logcatArgs.format = "raw";
        logcatArgs.filter = startOfVideoFrameRatePattern;
        logcatArgs.since = startTime;

        logcatReader = LogcatReader.start(context, logcatArgs, this::onLogLine);
    }

    public void stop() {
        if (logcatReader == null)
            throw new IllegalStateException("Already stopped");

        logcatReader.stop();
        logcatReader = null;
    }

    private void onLogLine(String line) {
        Matcher matcher = FrameRateMonitor.startOfVideoFrameRatePattern.matcher(line);
        if (!matcher.find())
            throw new RuntimeException("Didn't find framerate in log line " + line + " using pattern " + FrameRateMonitor.startOfVideoFrameRatePattern);

        String group = matcher.group(1);
        assert group != null;

        int frameRateFps = Integer.parseInt(group);
        listener.onFrameRateReceived(frameRateFps);
    }

}
