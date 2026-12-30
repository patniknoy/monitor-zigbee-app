package com.patniknoy.monitorzigbee;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Encrypts the password with a key that Android keeps and never gives out. */
class Vault {

    private static final String NAME = "password";
    private static final int IV = 12;

    private Vault() {
    }

    private static Cipher cipher(int mode, byte[] iv) throws Exception {
        KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
        keys.load(null);
        SecretKey key = (SecretKey) keys.getKey(NAME, null);
        if (key == null) {
            KeyGenerator maker = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            maker.init(new KeyGenParameterSpec.Builder(NAME,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            key = maker.generateKey();
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        if (iv == null) {
            cipher.init(mode, key);
        } else {
            cipher.init(mode, key, new GCMParameterSpec(128, iv));
        }
        return cipher;
    }

    /** The encrypted text, or null if this phone cannot do it. */
    static String close(String text) {
        try {
            Cipher cipher = cipher(Cipher.ENCRYPT_MODE, null);
            byte[] secret = cipher.doFinal(text.getBytes(StandardCharsets.UTF_8));
            byte[] all = new byte[IV + secret.length];
            System.arraycopy(cipher.getIV(), 0, all, 0, IV);
            System.arraycopy(secret, 0, all, IV, secret.length);
            return Store.encode(all);
        } catch (Exception e) {
            return null;
        }
    }

    /** The text again, or null. */
    static String open(String closed) {
        try {
            byte[] all = Store.decode(closed);
            return new String(cipher(Cipher.DECRYPT_MODE, java.util.Arrays.copyOf(all, IV))
                    .doFinal(all, IV, all.length - IV), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }
}
