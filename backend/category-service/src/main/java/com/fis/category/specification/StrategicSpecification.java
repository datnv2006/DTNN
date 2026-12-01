package com.fis.category.specification;

import com.business.common.specification.UnaccentedLike;
import com.fis.category.entity.Strategic;
import org.springframework.data.jpa.domain.Specification;

public class StrategicSpecification {
    private StrategicSpecification() {
    }

    public static Specification<Strategic> hasCode(String code) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(code)) {
                return cb.conjunction();
            }
            return UnaccentedLike.like(cb, root.get("code"), code);
        };
    }

    public static Specification<Strategic> hasName(String name) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(name)) {
                return cb.conjunction();
            }
            return UnaccentedLike.like(cb, root.get("name"), name);
        };
    }

    public static Specification<Strategic> hasStatus(Integer status) {
        return (root, query, cb) -> {
            if (status == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("status"), status);
        };
    }

    /** Quét từ khóa trên cả mã và tên, không phân biệt dấu và hoa/thường. */
    public static Specification<Strategic> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(keyword)) {
                return cb.conjunction();
            }
            return cb.or(
                    UnaccentedLike.like(cb, root.get("code"), keyword),
                    UnaccentedLike.like(cb, root.get("name"), keyword));
        };
    }

}