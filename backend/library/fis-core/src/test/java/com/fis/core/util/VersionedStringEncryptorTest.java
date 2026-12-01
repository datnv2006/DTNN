package com.fis.core.util;

import org.jasypt.encryption.pbe.PooledPBEStringEncryptor;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class VersionedStringEncryptorTest {

    private static final String KEY = "unit-test-master-key";

    private final PooledPBEStringEncryptor legacy =
            EncryptionUtils.createEncryptor(KEY, "PBEWithMD5AndDES", 1000, false);
    private final PooledPBEStringEncryptor strong =
            EncryptionUtils.createEncryptor(KEY, "PBEWITHHMACSHA512ANDAES_256", 100_000, true);
    private final VersionedStringEncryptor encryptor = new VersionedStringEncryptor(strong, legacy);

    @Test
    void encryptProducesV2ValueReadableOnlyByStrongEncryptor() {
        String cipher = encryptor.encrypt("s3cret-Đ");

        assertThat(cipher).startsWith(VersionedStringEncryptor.V2_PREFIX);
        assertThat(strong.decrypt(cipher.substring(VersionedStringEncryptor.V2_PREFIX.length()))).isEqualTo("s3cret-Đ");
        assertThat(encryptor.decrypt(cipher)).isEqualTo("s3cret-Đ");
    }

    @Test
    void decryptStillReadsLegacyValuesWithoutPrefix() {
        String legacyCipher = legacy.encrypt("old-password");

        assertThat(legacyCipher).doesNotStartWith(VersionedStringEncryptor.V2_PREFIX);
        assertThat(encryptor.decrypt(legacyCipher)).isEqualTo("old-password");
    }
}
