package ru.orangesoftware.financisto.sync;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Encrypts the refresh token with an AES key that never leaves the Android Keystore, so the
 * preferences file alone is not enough to use it.
 */
abstract class SecretBox {

    private static SecretBox instance = new KeystoreBox();

    static SecretBox get() {
        return instance;
    }

    /** Tests run without the Android Keystore. */
    static void setForTesting(SecretBox box) {
        instance = box != null ? box : new KeystoreBox();
    }

    abstract String encrypt(String plain) throws GeneralSecurityException;

    abstract String decrypt(String sealed) throws GeneralSecurityException;

    /** Removes the key, which makes anything sealed with it unreadable. */
    abstract void destroy();

    static final class KeystoreBox extends SecretBox {

        private static final String ALIAS = "financisto_sync_token";
        private static final String KEYSTORE = "AndroidKeyStore";
        private static final int IV_LENGTH = 12;

        private SecretKey key() throws GeneralSecurityException {
            try {
                KeyStore ks = KeyStore.getInstance(KEYSTORE);
                ks.load(null);
                KeyStore.Entry entry = ks.getEntry(ALIAS, null);
                if (entry instanceof KeyStore.SecretKeyEntry) {
                    return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
                }
                KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
                generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build());
                return generator.generateKey();
            } catch (java.io.IOException e) {
                throw new GeneralSecurityException(e);
            }
        }

        @Override
        String encrypt(String plain) throws GeneralSecurityException {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = cipher.getIV();
            byte[] sealed = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            ByteBuffer out = ByteBuffer.allocate(iv.length + sealed.length);
            out.put(iv).put(sealed);
            return Base64.encodeToString(out.array(), Base64.NO_WRAP);
        }

        @Override
        String decrypt(String value) throws GeneralSecurityException {
            byte[] all = Base64.decode(value, Base64.NO_WRAP);
            if (all.length <= IV_LENGTH) {
                throw new GeneralSecurityException("Sealed value is too short");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, all, 0, IV_LENGTH));
            byte[] plain = cipher.doFinal(all, IV_LENGTH, all.length - IV_LENGTH);
            return new String(plain, StandardCharsets.UTF_8);
        }

        @Override
        void destroy() {
            try {
                KeyStore ks = KeyStore.getInstance(KEYSTORE);
                ks.load(null);
                ks.deleteEntry(ALIAS);
            } catch (Exception ignored) {
                // nothing to remove
            }
        }
    }
}
