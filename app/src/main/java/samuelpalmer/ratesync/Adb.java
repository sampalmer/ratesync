package samuelpalmer.ratesync;

import android.content.Context;
import android.system.ErrnoException;
import android.system.OsConstants;
import android.util.Base64;

import androidx.annotation.Nullable;

import com.tananaev.adblib.AdbBase64;
import com.tananaev.adblib.AdbCrypto;

import java.io.File;
import java.io.IOException;
import java.net.ConnectException;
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
     * Determines whether the given exception is a "Connection refused" error. This typically means
     * network debugging is disabled on the target device.
     */
    public static boolean isConnectionRefused(IOException e) {
        if (!(e instanceof ConnectException))
            return false;

        Throwable cause = e.getCause();
        if (!(cause instanceof ErrnoException))
            return false;

        ErrnoException errnoException = (ErrnoException) cause;
        return errnoException.errno == OsConstants.ECONNREFUSED;
    }

    private static final AdbBase64 androidBase64 = data -> Base64.encodeToString(data, Base64.NO_WRAP);

    private Adb() {}

}
