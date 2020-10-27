package samuelpalmer.autorefreshrate;

import android.content.Context;
import android.util.Base64;

import com.tananaev.adblib.AdbBase64;
import com.tananaev.adblib.AdbConnection;
import com.tananaev.adblib.AdbCrypto;
import com.tananaev.adblib.AdbStream;

import java.io.File;
import java.io.IOException;
import java.net.Socket;
import java.security.NoSuchAlgorithmException;
import java.security.spec.InvalidKeySpecException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class FrameRateMonitor {

    private final Listener listener;

    public interface Listener {
        void onFrameRateReceived(int frameRateFps);
    }

    private static final Pattern startOfVideoFrameRate = Pattern.compile("\\bFrameRate\\b = (\\d+)\\b");

    private final AdbCrypto adbCrypto;

    private AdbConnection connection;
    private AdbStream stream;
    private LogReader logReader;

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
        // Checking the clock straight away so we don't miss any log entries in between the start of this method and the ADB call
        Date startTime = new Date();

        try {
            Socket socket = new Socket("localhost", 5555);

            connection = AdbConnection.create(socket, adbCrypto);
            connection.connect();

            String formattedStartTime = new SimpleDateFormat("yyyy-MM-dd HH-mm-ss.SSS", Locale.US).format(startTime);
            String command = String.format("shell:logcat -b main -v raw -e '%s' -T '%s'", startOfVideoFrameRate.pattern(), formattedStartTime);
            stream = connection.open(command);
        } catch (IOException | InterruptedException e) {
            throw new RuntimeException(e);
        }

        logReader = new LogReader(stream, this::onLogLine);
    }

    public void stop() {
        logReader.stop();
        logReader = null;

        try {
            stream.close();
            stream = null;

            connection.close();
            connection = null;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void onLogLine(String line) {
        Matcher matcher = FrameRateMonitor.startOfVideoFrameRate.matcher(line);
        String group = matcher.group(1);
        if (group == null)
            throw new RuntimeException("Didn't find framerate in log line " + line + " using pattern " + FrameRateMonitor.startOfVideoFrameRate);

        int frameRateFps = Integer.parseInt(group);
        listener.onFrameRateReceived(frameRateFps);
    }

    private static final AdbBase64 androidBase64 = data -> Base64.encodeToString(data, Base64.NO_WRAP);

}
