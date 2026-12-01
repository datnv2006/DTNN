package com.fis.integration.constants;

/**
 * Khóa Redis dùng trong fis-integration (cache cấu hình endpoint + idempotency).
 *
 * @author system
 * @since 2026-07-16
 */
public final class IntegrationCacheKeys {

    private IntegrationCacheKeys() {
    }

    /** Cache cấu hình endpoint đã phân giải: {@code itg:endpoint:{code}}. */
    public static String endpoint(String prefix, String code) {
        return prefix + code;
    }

    /** Khóa kết quả idempotent: {@code itg:idem:{code}:{key}:result}. */
    public static String idemResult(String prefix, String code, String key) {
        return prefix + code + ":" + key + ":result";
    }

    /** Khóa lock idempotent: {@code itg:idem:{code}:{key}:lock}. */
    public static String idemLock(String prefix, String code, String key) {
        return prefix + code + ":" + key + ":lock";
    }
}
