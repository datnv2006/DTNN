package com.fis.report.utils;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PasswordEncrypterTest {

    private static final String KEY = "unit-test-desede-key-0123456789";

    /** Bản mã DESede/ECB của code cũ (trước 2026-10) — nay phải bị từ chối, không được giải ra rác. */
    private static final String LEGACY_ASCII = "I7YxDeRY0J2AhldFL3Q8ooHWCb8PA61A";

    private final PasswordEncrypter encrypter = new PasswordEncrypter(KEY);

    @Test
    void roundTripMoi() {
        String enc = encrypter.encrypt("S3cret!pass");
        assertThat(enc).startsWith("v2:").isNotEqualTo("S3cret!pass");
        assertThat(encrypter.decrypt(enc)).isEqualTo("S3cret!pass");
    }

    @Test
    void roundTripUnicode() {
        String plain = "mật-khẩu-Việt";
        assertThat(encrypter.decrypt(encrypter.encrypt(plain))).isEqualTo(plain);
    }

    @Test
    void moiLanMaHoaCoIvKhacNhau() {
        assertThat(encrypter.encrypt("same")).isNotEqualTo(encrypter.encrypt("same"));
    }

    @Test
    void giaTriMoiKhongBaoGioLaDesede() {
        String enc = encrypter.encrypt("P@ssw0rd-Legacy!");
        byte[] raw = Base64.getDecoder().decode(enc.substring("v2:".length()));
        // iv(12) + plaintext(16) + tag(16) = 44. DESede/PKCS5 của chuỗi 16 byte chỉ dài 24 byte và không có iv.
        assertThat(raw).hasSize(12 + "P@ssw0rd-Legacy!".getBytes(StandardCharsets.UTF_8).length + 16);
        assertThat(PasswordEncrypter.isCurrentFormat(enc)).isTrue();
        assertThat(encrypter.encrypt("P@ssw0rd-Legacy!")).isNotEqualTo(LEGACY_ASCII);
    }

    @Test
    void banMaCuDesedeBiTuChoi() {
        assertThat(PasswordEncrypter.isCurrentFormat(LEGACY_ASCII)).isFalse();
        assertThatThrownBy(() -> encrypter.decrypt(LEGACY_ASCII))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("v2:");
    }

    @Test
    void nullVaRongTraNguyen() {
        assertThat(encrypter.encrypt(null)).isNull();
        assertThat(encrypter.encrypt("")).isEmpty();
        assertThat(encrypter.decrypt(null)).isNull();
        assertThat(encrypter.decrypt("")).isEmpty();
    }

    @Test
    void khoaKhacKhongGiaiMaDuoc() {
        String enc = encrypter.encrypt("secret");
        PasswordEncrypter other = new PasswordEncrypter("another-key-another-key-123456");
        assertThatThrownBy(() -> other.decrypt(enc)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void banMaBiSuaBiTuChoi() {
        String enc = encrypter.encrypt("secret");
        byte[] raw = Base64.getDecoder().decode(enc.substring(3));
        raw[raw.length - 1] ^= 0x01; // lật 1 bit ở tag GCM
        String tampered = "v2:" + Base64.getEncoder().encodeToString(raw);
        assertThatThrownBy(() -> encrypter.decrypt(tampered)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void duLieuV2QuaNganHoacKhongPhaiBase64() {
        assertThatThrownBy(() -> encrypter.decrypt("v2:AAAA")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> encrypter.decrypt("v2:***")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void khoaCauHinhQuaNganBiTuChoi() {
        assertThatThrownBy(() -> new PasswordEncrypter("short"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PasswordEncrypter(null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
