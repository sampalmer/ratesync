package samuelpalmer.autorefreshrate;

import android.content.Context;
import android.util.Base64;

import com.tananaev.adblib.AdbBase64;
import com.tananaev.adblib.AdbCrypto;

import java.io.File;
import java.io.IOException;
import java.security.NoSuchAlgorithmException;
import java.security.spec.InvalidKeySpecException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Monitors NVIDIA Shield device logs to detect the frame rate of currently-playing videos.
 */
public class FrameRateMonitor {

    private final Listener listener;

    public interface Listener {
        void onFrameRateReceived(int frameRateFps);
    }

    /** Pattern of the log line that is output when a video first starts playing */
    private static final Pattern startOfVideoFrameRatePattern = Pattern.compile("\\bFrameRate\\b = (\\d+)\\b");

    private final AdbCrypto adbCrypto;

    private LogcatReader logcatReader;

    public FrameRateMonitor(Context context, Listener listener) {
        this.listener = listener;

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

    public void start() {
        if (logcatReader != null)
            throw new IllegalStateException("Already started");

        // Checking the clock straight away so we don't miss any log entries in between the start of this method and the ADB call
        Date startTime = new Date();

        String formattedStartTime = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(startTime);
        String logcatArgs = String.format("-b main -v raw -e '%s' -T '%s'", startOfVideoFrameRatePattern.pattern(), formattedStartTime);

        logcatReader = new LogcatReader(adbCrypto, logcatArgs, this::onLogLine);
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

    private static final AdbBase64 androidBase64 = data -> Base64.encodeToString(data, Base64.NO_WRAP);

}
