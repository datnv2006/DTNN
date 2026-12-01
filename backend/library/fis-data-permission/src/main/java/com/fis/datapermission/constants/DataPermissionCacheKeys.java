package com.fis.datapermission.constants;

/**
 * Chuẩn hóa khóa cache Redis cho phân quyền dữ liệu (dùng chung toàn backend).
 * Prefix {@code dp:} để dễ soi/flush theo nhóm.
 *
 * @author system
 */
public final class DataPermissionCacheKeys {

    private DataPermissionCacheKeys() {
    }

    /** Prefix chung. */
    public static final String PREFIX = "dp:";

    /** TTL mặc định (giây) cho cache rule — 1 giờ. */
    public static final long DEFAULT_TTL_SECONDS = 3600L;

    /** Khóa 1 rule theo id: {@code dp:rule:{id}}. */
    public static String rule(Long ruleId) {
        return PREFIX + "rule:" + ruleId;
    }

    /** Khóa danh sách rule active theo entity: {@code dp:rule:entity:{entityName}}. */
    public static String rulesByEntity(String entityName) {
        return PREFIX + "rule:entity:" + normalizeEntity(entityName);
    }

    /**
     * Bộ đếm "thế hệ" cache effective theo entity: {@code dp:eff:gen:{entity}}.
     * Tăng mỗi khi assignment của entity đổi -> mọi key effective thế hệ cũ bị bỏ (TTL dọn),
     * giúp thay đổi GLOBAL/GROUP có hiệu lực ngay mà không cần enumerate user.
     */
    public static String effectiveGen(String entityName) {
        return PREFIX + "eff:gen:" + normalizeEntity(entityName);
    }

    /** Khóa rule hiệu lực của 1 user cho 1 entity kèm thế hệ: {@code dp:eff:{entity}:g{gen}:{userId}}. */
    public static String effectiveRule(String entityName, long generation, String userId) {
        return PREFIX + "eff:" + normalizeEntity(entityName) + ":g" + generation + ":" + userId;
    }

    private static String normalizeEntity(String entityName) {
        return entityName == null ? "" : entityName.trim().toUpperCase();
    }
}
