package net.programmierecke.radiodroid2.backup.portable;

import androidx.annotation.NonNull;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.Charset;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Encrypts the credential section of a portable backup.
 *
 * <p>The key of the device cannot be used for a backup that has to move to
 * another device: Android Keystore keys never leave the phone they were made
 * on. The section is therefore protected with a passphrase that the user
 * types. PBKDF2 derives the key and AES-GCM protects both the secrecy and the
 * integrity of the JSON. A wrong passphrase and a changed byte both fail in
 * the same way: nothing of the section is restored.</p>
 */
public final class PortableBackupCrypto {

    public static final String KDF = "PBKDF2WithHmacSHA256";
    public static final String CIPHER = "AES/GCM/NoPadding";
    public static final int ITERATIONS = 210000;
    public static final int KEY_BITS = 256;
    public static final int SALT_BYTES = 16;
    public static final int IV_BYTES = 12;
    public static final int TAG_BITS = 128;

    private static final Charset UTF8 = Charset.forName("UTF-8");

    private PortableBackupCrypto() {
    }

    /** Encrypts a settings object with a passphrase. */
    @NonNull
    public static JSONObject encryptSettings(@NonNull JSONObject settings, char[] passphrase)
            throws PortableBackupException {
        if (passphrase == null || passphrase.length == 0) {
            throw new PortableBackupException("A passphrase is needed for the credentials.");
        }
        byte[] salt = new byte[SALT_BYTES];
        byte[] iv = new byte[IV_BYTES];
        SecureRandom random = new SecureRandom();
        random.nextBytes(salt);
        random.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, keyOf(passphrase, salt, ITERATIONS), new GCMParameterSpec(TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(settings.toString().getBytes(UTF8));

            JSONObject out = new JSONObject();
            out.put("kdf", KDF);
            out.put("iterations", ITERATIONS);
            out.put("salt", PortableBase64.encode(salt));
            out.put("cipher", CIPHER);
            out.put("iv", PortableBase64.encode(iv));
            out.put("data", PortableBase64.encode(encrypted));
            return out;
        } catch (GeneralSecurityException | JSONException e) {
            throw new PortableBackupException("The credentials could not be encrypted.", e);
        }
    }

    /** Decrypts the credential section of a backup. */
    @NonNull
    public static JSONObject decryptSettings(@NonNull JSONObject section, char[] passphrase)
            throws PortableBackupException {
        if (passphrase == null || passphrase.length == 0) {
            throw new PortableBackupException("A passphrase is needed for the credentials.");
        }
        try {
            if (!KDF.equals(section.optString("kdf", ""))
                    || !CIPHER.equals(section.optString("cipher", ""))) {
                throw new PortableBackupException("The credential protection of the backup is unknown.");
            }
            int iterations = section.optInt("iterations", 0);
            if (iterations < 100000 || iterations > 2000000) {
                throw new PortableBackupException("The credential protection of the backup is broken.");
            }
            byte[] salt = PortableBase64.decode(section.optString("salt", ""));
            byte[] iv = PortableBase64.decode(section.optString("iv", ""));
            byte[] encrypted = PortableBase64.decode(section.optString("data", ""));
            if (salt.length != SALT_BYTES || iv.length != IV_BYTES || encrypted.length == 0) {
                throw new PortableBackupException("The credential section of the backup is broken.");
            }

            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.DECRYPT_MODE, keyOf(passphrase, salt, iterations), new GCMParameterSpec(TAG_BITS, iv));
            byte[] plain = cipher.doFinal(encrypted);
            return new JSONObject(new String(plain, UTF8));
        } catch (PortableBackupException e) {
            throw e;
        } catch (GeneralSecurityException | JSONException e) {
            throw new PortableBackupException("The passphrase does not fit the backup, or the credentials were changed.", e);
        }
    }

    @NonNull
    private static SecretKeySpec keyOf(char[] passphrase, byte[] salt, int iterations)
            throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(passphrase, salt, iterations, KEY_BITS);
        try {
            byte[] key = SecretKeyFactory.getInstance(KDF).generateSecret(spec).getEncoded();
            return new SecretKeySpec(key, "AES");
        } finally {
            spec.clearPassword();
        }
    }

    /** Clears a passphrase copy. */
    public static void clear(char[] passphrase) {
        if (passphrase != null) {
            Arrays.fill(passphrase, '\0');
        }
    }
}
