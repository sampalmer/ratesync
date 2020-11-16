package samuelpalmer.ratesync.adb;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import androidx.annotation.Nullable;

import com.tananaev.adblib.AdbBase64;
import com.tananaev.adblib.AdbCrypto;

import java.io.IOException;
import java.security.InvalidAlgorithmParameterException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.UnrecoverableEntryException;
import java.security.cert.CertificateException;

import samuelpalmer.ratesync.utilities.Semaphore;

/**
 * Takes care of storage and access to our key-pair that is used to authenticate against the ADB
 * server. Uses AndroidKeyStore since this makes it hard for other users and apps to access the
 * private key, while saving us from needing to store secrets in the file system or app code.
 */
public class AdbCryptoStore {

    private static final String TAG = AdbCryptoStore.class.getSimpleName();

    private static final String PROVIDER_ANDROID_KEY_STORE = "AndroidKeyStore";

    /**
     * The alias of our key-pair inside AndroidKeyStore. Note that this only needs to be unique
     * within our own application since apps can't access each others' AndroidKeyStore entries.
     */
    private static final String KEY_STORE_ALIAS = "adb";

    @Nullable
    private static AdbCrypto adbCrypto;

    public synchronized static AdbCrypto getAdbCrypto(Context context) {
        if (adbCrypto != null)
            return adbCrypto;

        // If two processes run the below code, then there is a risk that both processes
        // will generate a new key-pair at the same time. AndroidKeyStore will replace the first
        // generated key-pair with the second, so if the user authorises the first one, then it
        // will be unused and the user will then also need to authorise the second one. So we are
        // using a semaphore to ensure only one process does this at a time.

        try (Semaphore semaphore = new Semaphore(context, "adbcrypto", 5000)) {
            KeyPair keyPair = fetchKeyPair();
            if (keyPair == null)
                keyPair = createNewKeyPair();

            adbCrypto = AdbCrypto.loadAdbKeyPair(androidBase64, keyPair);
        }

        return adbCrypto;
    }

    private static KeyPair fetchKeyPair() {
        try {
            KeyStore keyStore = KeyStore.getInstance(PROVIDER_ANDROID_KEY_STORE);
            keyStore.load(null);

            // We need to check if the key is in the store before attempting to retrieve it so we
            // don't get a warning logged on Android 9: https://stackoverflow.com/q/52024752/238753
            if (!keyStore.containsAlias(KEY_STORE_ALIAS))
                return null;

            KeyStore.Entry entry = keyStore.getEntry(KEY_STORE_ALIAS, null);
            KeyStore.PrivateKeyEntry privateKeyEntry = (KeyStore.PrivateKeyEntry) entry;
            return new KeyPair(privateKeyEntry.getCertificate().getPublicKey(), privateKeyEntry.getPrivateKey());
        } catch (IOException | CertificateException | NoSuchAlgorithmException | KeyStoreException | UnrecoverableEntryException e) {
            throw new RuntimeException("Error fetching key-pair", e);
        }
    }

    private static KeyPair createNewKeyPair() {
        KeyGenParameterSpec parameterSpec = new KeyGenParameterSpec.Builder(KEY_STORE_ALIAS, KeyProperties.PURPOSE_ENCRYPT)
                .setKeySize(AdbCrypto.KEY_LENGTH_BITS)
                // Not using strongbox since NVIDIA Shield TV doesn't have one and if the keystore is compromised then the attacker would already have root/ADB access anyway
                .setUnlockedDeviceRequired(false) // The user's Android TV box might not even have a lock on it
                .setUserAuthenticationRequired(false) // The user's Android TV box might not even have a lock on it
                .build();

        try {
            KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA", PROVIDER_ANDROID_KEY_STORE);
            keyGen.initialize(parameterSpec);
            return keyGen.generateKeyPair();
        } catch (NoSuchAlgorithmException | InvalidAlgorithmParameterException | NoSuchProviderException e) {
            throw new RuntimeException("Error creating key-pair", e);
        }
    }

    private static final AdbBase64 androidBase64 = data -> Base64.encodeToString(data, Base64.NO_WRAP);

    private AdbCryptoStore() {}

}
