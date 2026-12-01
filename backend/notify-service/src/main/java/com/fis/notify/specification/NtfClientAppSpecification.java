package com.fis.notify.specification;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import com.fis.notify.entity.NtfClientApp;
import com.fis.notify.entity.NtfClientAppModule;

import jakarta.persistence.criteria.Subquery;

/** Khuôn như {@link NtfTemplateSpecification}: guard rỗng trả {@code cb.conjunction()} để ghép {@code .and()}. */
public final class NtfClientAppSpecification {

    private NtfClientAppSpecification() {
    }

    public static Specification<NtfClientApp> hasChannelCode(String v) {
        return (root, query, cb) -> !StringUtils.hasText(v)
                ? cb.conjunction()
                : cb.equal(cb.upper(root.get("channelCode")), v.trim().toUpperCase());
    }

    public static Specification<NtfClientApp> hasStatus(Integer status) {
        return (root, query, cb) -> status == null
                ? cb.conjunction()
                : cb.equal(root.get("status"), status);
    }

    /** App có dòng bảng con khớp phân hệ — subquery {@code EXISTS}, không JOIN nên không nhân dòng. */
    public static Specification<NtfClientApp> servesModule(String moduleCode) {
        return (root, query, cb) -> {
            if (!StringUtils.hasText(moduleCode)) {
                return cb.conjunction();
            }
            Subquery<Long> sub = query.subquery(Long.class);
            var m = sub.from(NtfClientAppModule.class);
            sub.select(m.get("id")).where(
                    cb.equal(m.get("clientAppId"), root.get("id")),
                    cb.equal(m.get("moduleCode"), moduleCode.trim().toUpperCase()));
            return cb.exists(sub);
        };
    }

    /** Tìm nhanh: phủ {@code APP_CODE} + {@code APP_NAME}. Không bỏ dấu tiếng Việt, theo quy ước dự án. */
    public static Specification<NtfClientApp> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (!StringUtils.hasText(keyword)) {
                return cb.conjunction();
            }
            String like = "%" + keyword.trim().toUpperCase() + "%";
            return cb.or(
                    cb.like(cb.upper(root.get("appCode")), like),
                    cb.like(cb.upper(root.get("appName")), like));
        };
    }
}
