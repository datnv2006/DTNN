package com.fis.notify.specification;

import com.fis.notify.entity.NtfTemplate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

/**
 * Mỗi filter một method, **guard null/rỗng trả {@code cb.conjunction()}** (no-op) để ghép
 * {@code .and()} an toàn — khuôn giống {@code WarehouseSpecification} của category-service.
 *
 * <p>Tham chiếu field bằng <b>tên property Java</b> ({@code orgUnitCode}), không phải tên cột DB.</p>
 */
public final class NtfTemplateSpecification {

    private NtfTemplateSpecification() {
    }

    public static Specification<NtfTemplate> hasOrgUnitCode(String v) {
        return eqUpper("orgUnitCode", v);
    }

    public static Specification<NtfTemplate> hasModuleCode(String v) {
        return eqUpper("moduleCode", v);
    }

    public static Specification<NtfTemplate> hasChannelCode(String v) {
        return eqUpper("channelCode", v);
    }

    public static Specification<NtfTemplate> hasEventCode(String v) {
        return eqUpper("eventCode", v);
    }

    public static Specification<NtfTemplate> hasStatus(Integer status) {
        return (root, query, cb) -> status == null
                ? cb.conjunction()
                : cb.equal(root.get("status"), status);
    }

    /**
     * Tìm nhanh: phủ {@code EVENT_CODE} + {@code TITLE_TEMPLATE}. KHÔNG bỏ dấu tiếng Việt —
     * cố ý, theo quy ước tìm nhanh của dự án.
     */
    public static Specification<NtfTemplate> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (!StringUtils.hasText(keyword)) {
                return cb.conjunction();
            }
            String like = "%" + keyword.trim().toUpperCase() + "%";
            return cb.or(
                    cb.like(cb.upper(root.get("eventCode")), like),
                    cb.like(cb.upper(root.get("titleTemplate")), like));
        };
    }

    private static Specification<NtfTemplate> eqUpper(String field, String value) {
        return (root, query, cb) -> !StringUtils.hasText(value)
                ? cb.conjunction()
                : cb.equal(cb.upper(root.get(field)), value.trim().toUpperCase());
    }
}
