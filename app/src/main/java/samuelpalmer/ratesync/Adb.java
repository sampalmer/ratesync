package samuelpalmer.ratesync;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.util.Base64;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.tananaev.adblib.AdbBase64;
import com.tananaev.adblib.AdbCrypto;

import java.io.File;
import java.io.IOException;
import java.security.NoSuchAlgorithmException;
import java.security.spec.InvalidKeySpecException;

public class Adb {

    @Nullable
    private static AdbCrypto adbCrypto;

    public static AdbCrypto getAdbCrypto(Context context) {
        if (adbCrypto != null)
            return adbCrypto;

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

        return adbCrypto;
    }

    /**
     * Checks whether the device is an NVIDIA Shield TV.
     * This is needed because other Android TV devices don't make video frame rates available.
     */
    public static boolean isNvidiaShield() {
        return "NVIDIA".equals(Build.BRAND) && "SHIELD Android TV".equals(Build.MODEL);
    }

    public static boolean isDeveloperOptionsEnabled(Context context) {
        ContentResolver contentResolver = context.getContentResolver();
        int developmentSettingsEnabled = Settings.Global.getInt(contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0);
        return developmentSettingsEnabled == 1;
    }

    public static void requestDeveloperOptions(Activity activity) {
        activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        Toast.makeText(activity, "Switch on Enable developer options", Toast.LENGTH_LONG).show();
    }

    public static boolean isNetworkDebuggingEnabled(Context context) {
        ContentResolver contentResolver = context.getContentResolver();
        int adbTcpEnabled = Settings.Secure.getInt(contentResolver, "adb_tcp_enabled", -1);
        switch (adbTcpEnabled) {
            case 0:
                return false;
            case 1:
                return true;
            default:
                throw new RuntimeException("Network debugging is not supported on this device");
        }
    }

    public static void requestNetworkDebugging(Activity activity) {
        activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        Toast.makeText(activity, "Turn on Network debugging", Toast.LENGTH_LONG).show();
    }

    private static final AdbBase64 androidBase64 = data -> Base64.encodeToString(data, Base64.NO_WRAP);

    private Adb() {}

}
