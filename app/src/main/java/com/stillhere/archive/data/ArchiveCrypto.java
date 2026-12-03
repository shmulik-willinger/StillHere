package com.stillhere.archive.data;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

final class ArchiveCrypto {
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final String PROVIDER = "AndroidKeyStore";

    private final SecretKey encryptionKey;
    private final SecretKey indexKey;

    ArchiveCrypto() {
        try {
            KeyStore store = KeyStore.getInstance(PROVIDER);
            store.load(null);
            encryptionKey = key(store, "stillhere.archive.v1", KeyProperties.KEY_ALGORITHM_AES,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT, true);
            indexKey = key(store, "stillhere.index.v1", KeyProperties.KEY_ALGORITHM_HMAC_SHA256,
                KeyProperties.PURPOSE_SIGN, false);
        } catch (GeneralSecurityException | IOException error) {
            throw new IllegalStateException("Could not open archive keys", error);
        }
    }

    private static SecretKey key(KeyStore store, String alias, String algorithm,
            int purposes, boolean encryption) throws GeneralSecurityException {
        SecretKey existing = (SecretKey) store.getKey(alias, null);
        if (existing != null) return existing;
        KeyGenParameterSpec.Builder spec = new KeyGenParameterSpec.Builder(alias, purposes)
            .setKeySize(256);
        if (encryption) {
            spec.setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE);
        } else {
            spec.setDigests(KeyProperties.DIGEST_SHA256);
        }
        KeyGenerator generator = KeyGenerator.getInstance(algorithm, PROVIDER);
        generator.init(spec.build());
        return generator.generateKey();
    }

    String token(String... parts) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(indexKey);
            for (String part : parts) {
                byte[] bytes = part.getBytes(StandardCharsets.UTF_8);
                for (int shift = 24; shift >= 0; shift -= 8) mac.update((byte) (bytes.length >>> shift));
                mac.update(bytes);
            }
            return Base64.encodeToString(mac.doFinal(), Base64.NO_WRAP);
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("Could not index archive entry", error);
        }
    }

    byte[] seal(String id, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        return sealBytes(id, bytes, bytes.length);
    }

    byte[] sealBytes(String id, byte[] value, int length) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey);
            cipher.updateAAD(id.getBytes(StandardCharsets.UTF_8));
            byte[] encrypted = cipher.doFinal(value, 0, length);
            byte[] output = Arrays.copyOf(cipher.getIV(), NONCE_BYTES + encrypted.length);
            System.arraycopy(encrypted, 0, output, NONCE_BYTES, encrypted.length);
            return output;
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("Could not encrypt archive entry", error);
        }
    }

    String open(String id, byte[] value) {
        return new String(openBytes(id, value), StandardCharsets.UTF_8);
    }

    byte[] openBytes(String id, byte[] value) {
        try {
            if (value.length < NONCE_BYTES + TAG_BITS / 8) {
                throw new IllegalStateException("Invalid ciphertext");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey, new GCMParameterSpec(TAG_BITS, value, 0, NONCE_BYTES));
            cipher.updateAAD(id.getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(value, NONCE_BYTES, value.length - NONCE_BYTES);
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("Could not decrypt archive entry", error);
        }
    }
}
