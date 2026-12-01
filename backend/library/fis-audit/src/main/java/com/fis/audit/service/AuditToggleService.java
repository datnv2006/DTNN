package com.fis.audit.service;

/**
 * Quyết định một entity có đang bật ghi audit cho một hành động hay không.
 *
 * <p>Nguồn sự thật: bảng Oracle {@code AUDIT_CONFIG}; cache chia sẻ: Redis SET {@code audit:enabled}
 * gồm các member dạng {@code "<entityName>:<ACTION>"}.</p>
 *
 * @since 30/06/2026
 */
public interface AuditToggleService {

    /** Khóa Redis SET chứa các member {@code "<entityName>:<ACTION>"} đang bật. */
    String REDIS_ENABLED_SET = "audit:enabled";

    /**
     * @param entityName tên JPA entity (simpleName)
     * @param action     INSERT | UPDATE | DELETE
     * @return true nếu đang bật ghi audit cho cặp (entity, action)
     */
    boolean isOn(String entityName, String action);

    /** Nạp lại danh sách bật từ DB → ghi đè Redis SET. */
    void reload();

    /** Admin bật/tắt ghi audit cho một bảng (ghi DB + cập nhật cache). */
    void toggle(String entityName, boolean enabled, String actor);
}
