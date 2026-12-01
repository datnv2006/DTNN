package com.fis.core.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jasypt.encryption.pbe.PooledPBEStringEncryptor;
import org.jasypt.encryption.pbe.config.SimpleStringPBEConfig;

/**
 * @author Phuc Vu Minh
 * @since 28/07/2025
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EncryptionUtils {

    /**
     * Legacy algorithm (DES 56-bit, weak) — DECRYPT-ONLY: {@link #DEFAULT_ENCRYPTOR} still uses it to
     * read {@code ENC(...)} values without the {@code v2:} prefix (CI/CD variables, server {@code .env}).
     * Remove once every value has been re-encrypted to {@code ENC(v2:...)}.
     */
    private static final String SIMPLE_ALGORITHM = "PBEWithMD5AndDES";
    /** Strong AES-256 PBE with HMAC-SHA512 key derivation (requires a random IV). */
    private static final String ADVANCED_ALGORITHM = "PBEWITHHMACSHA512ANDAES_256";
    private static final int SIMPLE_ITERATIONS = 1000;
    private static final int ADVANCED_ITERATIONS = 100_000;
    private static final String MASTER_PASSWORD = EnvironmentUtils.getEnv("MASTER_PASSWORD");

    public static final PooledPBEStringEncryptor SIMPLE_ENCRYPTOR =
            createEncryptor(MASTER_PASSWORD, SIMPLE_ALGORITHM, SIMPLE_ITERATIONS, false);
    public static final PooledPBEStringEncryptor ADVANCED_ENCRYPTOR =
            createEncryptor(MASTER_PASSWORD, ADVANCED_ALGORITHM, ADVANCED_ITERATIONS, true);
    /**
     * Bộ mặc định của ứng dụng (bean {@code jasyptStringEncryptor}): mã hoá bằng AES-256 với tiền tố
     * {@code v2:}, vẫn giải được chuỗi cũ PBEWithMD5AndDES — xem {@link VersionedStringEncryptor}.
     */
    public static final VersionedStringEncryptor DEFAULT_ENCRYPTOR =
            new VersionedStringEncryptor(ADVANCED_ENCRYPTOR, SIMPLE_ENCRYPTOR);
    
    /**
     * Encrypts the given plain text using {@link #DEFAULT_ENCRYPTOR} ({@value #ADVANCED_ALGORITHM}, prefix {@code v2:}).
     *
     * @param plainText the text to encrypt
     * @return the encrypted text (base64 encoded)
     */
    public static String encrypt(String plainText) {
        return DEFAULT_ENCRYPTOR.encrypt(plainText);
    }
    
    /**
     * Decrypts with {@link #DEFAULT_ENCRYPTOR}: {@code v2:} values via {@value #ADVANCED_ALGORITHM}, others via legacy {@value #SIMPLE_ALGORITHM}.
     *
     * @param encryptedText the encrypted text to decrypt (base64 encoded)
     * @return the decrypted plain text
     */
    public static String decrypt(String encryptedText) {
        return DEFAULT_ENCRYPTOR.decrypt(encryptedText);
    }
    
    /**
     * Encrypts the given plain text using the advanced encryptor {@value #ADVANCED_ALGORITHM}.
     *
     * @param plainText the text to encrypt
     * @return the encrypted text (base64 encoded)
     */
    public static String encryptAdvanced(String plainText) {
        return ADVANCED_ENCRYPTOR.encrypt(plainText);
    }
    
    /**
     * Decrypts the given encrypted text using the advanced encryptor {@value #ADVANCED_ALGORITHM}.
     *
     * @param encryptedText the encrypted text to decrypt (base64 encoded)
     * @return the decrypted plain text
     */
    public static String decryptAdvanced(String encryptedText) {
        return ADVANCED_ENCRYPTOR.decrypt(encryptedText);
    }
    
    /**
     * Creates a PooledPBEStringEncryptor with the specified algorithm.
     *
     * @param password    the password to use for encryption
     * @param algorithm   the PBE algorithm (e.g., "PBEWithMD5AndDES" or "PBEWITHHMACSHA512ANDAES_256")
     * @param iterations  key obtention iteration count (higher = stronger key derivation)
     * @param useRandomIv {@code true} for AES-based algorithms (which require a random IV);
     *                    {@code false} for legacy DES-based algorithms
     * @return a configured PooledPBEStringEncryptor
     */
    public static PooledPBEStringEncryptor createEncryptor(String password, String algorithm,
                                                           int iterations, boolean useRandomIv) {
        PooledPBEStringEncryptor encryptor = new PooledPBEStringEncryptor();
        SimpleStringPBEConfig config = new SimpleStringPBEConfig();
        config.setPassword(password);
        config.setAlgorithm(algorithm);
        config.setKeyObtentionIterations(String.valueOf(iterations));
        config.setPoolSize("1");
        config.setProviderName("SunJCE");
        config.setSaltGeneratorClassName("org.jasypt.salt.RandomSaltGenerator");
        // AES-based PBE requires a random IV; DES-based PBE must not use one.
        config.setIvGeneratorClassName(useRandomIv
                ? "org.jasypt.iv.RandomIvGenerator"
                : "org.jasypt.iv.NoIvGenerator");
        config.setStringOutputType("base64");

        encryptor.setConfig(config);
        return encryptor;
    }
}
