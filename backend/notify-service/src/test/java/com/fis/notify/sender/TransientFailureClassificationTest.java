package com.fis.notify.sender;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Lỗi nào của FCM được coi là tạm thời (gửi lại) — cấu hình sai và token chết thì không. */
class TransientFailureClassificationTest {

    private static FcmClient.Result r(int http, String code) {
        return new FcmClient.Result(false, http, code, "", false);
    }

    @Test
    void fcm_tam_thoi_la_mang_circuit_429_5xx() {
        assertThat(MobileNotifySender.isTransient(r(0, "CALL_FAILED"))).isTrue();
        assertThat(MobileNotifySender.isTransient(r(0, "CIRCUIT_OPEN"))).isTrue();
        assertThat(MobileNotifySender.isTransient(r(429, "QUOTA_EXCEEDED"))).isTrue();
        assertThat(MobileNotifySender.isTransient(r(503, "UNAVAILABLE"))).isTrue();
    }

    @Test
    void fcm_khong_tam_thoi_la_cau_hinh_va_4xx() {
        assertThat(MobileNotifySender.isTransient(r(0, "NO_CREDENTIAL"))).isFalse();
        assertThat(MobileNotifySender.isTransient(r(400, "INVALID_ARGUMENT"))).isFalse();
        assertThat(MobileNotifySender.isTransient(r(404, "UNREGISTERED"))).isFalse();
    }

    @Test
    void sms_chi_call_failed_la_tam_thoi() {
        assertThat(SmsNotifySender.TRANSIENT_ERROR).isEqualTo("CALL_FAILED");
    }
}
