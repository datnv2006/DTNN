package com.fis.category.specification;

import com.business.common.specification.UnaccentedLike;
import com.fis.category.entity.GoodsComponent;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.Collection;

public final class GoodsComponentSpecification {

    private GoodsComponentSpecification() {
    }

    public static Specification<GoodsComponent> hasType(String type) {
        return (root, query, cb) -> type == null || type.isBlank()
                ? cb.conjunction()
                : cb.equal(root.get("componentType"), type.trim());
    }

    public static Specification<GoodsComponent> hasStatus(Integer status) {
        return (root, query, cb) -> status == null
                ? cb.conjunction()
                : cb.equal(root.get("status"), status);
    }

    public static Specification<GoodsComponent> inGoodsIds(Collection<Long> goodsIds) {
        return (root, query, cb) -> {
            if (goodsIds == null) {
                return cb.conjunction();
            }
            // Danh sách rỗng = không hàng hoá nào khớp -> kết quả rỗng (không phải "không lọc").
            return goodsIds.isEmpty() ? cb.disjunction() : root.get("goodsId").in(goodsIds);
        };
    }

    /** Tìm nhanh theo Mã hoặc Tên — gần đúng, bỏ dấu tiếng Việt, không phân biệt hoa thường. */
    public static Specification<GoodsComponent> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(keyword)) {
                return cb.conjunction();
            }
            return cb.or(
                    UnaccentedLike.like(cb, root.get("code"), keyword),
                    UnaccentedLike.like(cb, root.get("name"), keyword));
        };
    }

    /** Ngày cập nhật ≥ đầu ngày {@code from}. */
    public static Specification<GoodsComponent> updatedFrom(LocalDate from) {
        return (root, query, cb) -> from == null
                ? cb.conjunction()
                : cb.greaterThanOrEqualTo(root.get("updatedAt"), from.atStartOfDay());
    }

    /** Ngày cập nhật ≤ hết ngày {@code to} (tính trọn ngày đó). */
    public static Specification<GoodsComponent> updatedTo(LocalDate to) {
        return (root, query, cb) -> to == null
                ? cb.conjunction()
                : cb.lessThan(root.get("updatedAt"), to.plusDays(1).atStartOfDay());
    }
}
