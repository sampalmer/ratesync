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

import samuelpalmer.ratesync.CurrentProcess;

/**
 * Takes care of storage and access to our key-pair that is used to authenticate against the ADB
 * server. Uses AndroidKeyStore since this makes it hard for other users and apps to access the
 * private key, while saving us from needing to store secrets in the file system or app code.
 */
public class AdbCryptoStore {

    private static final String PROVIDER_ANDROID_KEY_STORE = "AndroidKeyStore";

    /**
     * The alias of our key-pair inside AndroidKeyStore. Note that this only needs to be unique
     * within our own application since apps can't access each others' AndroidKeyStore entries.
     */
    private static final String KEY_STORE_ALIAS = "adb";

    @Nullable
    private static AdbCrypto adbCrypto;

    public synchronized static AdbCrypto getAdbCrypto(Context context) {
        // 1. Check the cache
        if (adbCrypto != null)
            return adbCrypto;

        if (!CurrentProcess.isServiceProcess(context)) {
            // We can't allow access by multiple processes because of the risk that both processes
            // will generate a new key-pair at the same time. AndroidKeyStore will replace the first
            // generated key-pair with the second, so if the user authorises the first one, then it
            // will be unused and the user will then also need to authorise the second one.
            throw new RuntimeException("ADB crypto can only be accessed from service process");
        }

        try {
            // 2. Check if there's already a keypair in the keystore
            KeyStore keyStore = KeyStore.getInstance(PROVIDER_ANDROID_KEY_STORE);
            keyStore.load(null);
            KeyStore.Entry entry = keyStore.getEntry(KEY_STORE_ALIAS, null);
            if (entry != null) {
                KeyStore.PrivateKeyEntry privateKeyEntry = (KeyStore.PrivateKeyEntry) entry;
                KeyPair keyPair = new KeyPair(privateKeyEntry.getCertificate().getPublicKey(), privateKeyEntry.getPrivateKey());
                adbCrypto = AdbCrypto.loadAdbKeyPair(androidBase64, keyPair);
                return adbCrypto;
            }

            // 3. Enter a new key-pair into the keystore
            KeyGenParameterSpec parameterSpec = new KeyGenParameterSpec.Builder(KEY_STORE_ALIAS, KeyProperties.PURPOSE_ENCRYPT)
                    .setKeySize(AdbCrypto.KEY_LENGTH_BITS)
                    // Not using strongbox since NVIDIA Shield TV doesn't have one and if the keystore is compromised then the attacker would already have root/ADB access anyway
                    .setUnlockedDeviceRequired(false) // The user's Android TV box might not even have a lock on it
                    .setUserAuthenticationRequired(false) // The user's Android TV box might not even have a lock on it
                    .build();

            KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA", PROVIDER_ANDROID_KEY_STORE);
            keyGen.initialize(parameterSpec);
            KeyPair keyPair = keyGen.generateKeyPair();
        } catch (KeyStoreException | NoSuchAlgorithmException | UnrecoverableEntryException | NoSuchProviderException | InvalidAlgorithmParameterException | CertificateException | IOException e) {
            throw new RuntimeException(e);
        }

        return adbCrypto;
    }

    private static final AdbBase64 androidBase64 = data -> Base64.encodeToString(data, Base64.NO_WRAP);

    private AdbCryptoStore() {}

}
