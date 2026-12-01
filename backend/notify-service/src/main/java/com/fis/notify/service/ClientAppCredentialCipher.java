package com.fis.notify.service;

import org.springframework.stereotype.Component;

import com.fis.core.util.EncryptionUtils;

/**
 * Mã hoá / giải mã credential Firebase lưu ở {@code NTF_CLIENT_APP.FCM_CREDENTIAL_ENC}.
 *
 * <p>Bọc {@link EncryptionUtils} (khoá {@code MASTER_PASSWORD} ở env, cùng cơ chế với giá trị
 * {@code ENC(...)} trong cấu hình) thành bean để test thay được — {@code EncryptionUtils} đọc khoá
 * lúc nạp lớp nên unit test không có {@code MASTER_PASSWORD} thì không mã hoá được gì.
 *
 * @since 2026-10-13
 */
@Component
public class ClientAppCredentialCipher {

    public String encrypt(String plain) {
        return EncryptionUtils.encrypt(plain);
    }

    public String decrypt(String encrypted) {
        return EncryptionUtils.decrypt(encrypted);
    }
}
