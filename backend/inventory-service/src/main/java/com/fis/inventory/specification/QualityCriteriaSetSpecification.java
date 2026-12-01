package com.fis.inventory.specification;

import com.business.common.specification.UnaccentedLike;
import com.fis.inventory.constants.QualityApplyScope;
import com.fis.inventory.entity.QualityCriteriaSet;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * Filter động cho Bộ chỉ tiêu chất lượng (QUALITY_CRITERIA_SET).
 *
 * <p>Mỗi điều kiện guard null/rỗng trả {@code cb.conjunction()} để ghép {@code .and()} an toàn
 * mà không phải kiểm tra ở nơi gọi.</p>
 */
public final class QualityCriteriaSetSpecification {

    /** Tên thuộc tính {@code goodsId} của entity — dùng ở nhiều điều kiện lọc. */
    private static final String GOODS_ID = "goodsId";
    private static final String STATUS = "status";

    private QualityCriteriaSetSpecification() {
    }

    /** Tìm nhanh: OR mã bộ chỉ tiêu / tên bộ chỉ tiêu, không phân biệt hoa thường. */
    public static Specification<QualityCriteriaSet> hasKeyword(String keyword) {
        return hasKeyword(keyword, List.of());
    }

    /**
     * Tìm nhanh: OR mã bộ / tên bộ / bộ của các mặt hàng có MÃ HÀNG khớp từ khoá.
     *
     * <p>Mã hiển thị của bộ là Mã hàng DTQG còn cột {@code CRITERIA_CODE} là mã nội bộ, nên chuỗi người dùng gõ
     * thường không nằm trong cột nào của bảng này — service tra danh mục hàng theo mã rồi truyền
     * {@code goodsIdsMatchingKeyword} vào đây.</p>
     */
    public static Specification<QualityCriteriaSet> hasKeyword(String keyword, Collection<Long> goodsIdsMatchingKeyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.isBlank()) {
                return cb.conjunction();
            }
            // md 21/10: tìm "gần đúng, bỏ dấu" — gõ "gao" ra "Gạo".
            Predicate byCodeOrName = cb.or(
                    UnaccentedLike.like(cb, root.get("criteriaCode"), keyword),
                    UnaccentedLike.like(cb, root.get("criteriaSetName"), keyword));
            if (goodsIdsMatchingKeyword == null || goodsIdsMatchingKeyword.isEmpty()) {
                return byCodeOrName;
            }
            return cb.or(byCodeOrName, root.get(GOODS_ID).in(goodsIdsMatchingKeyword));
        };
    }

    /**
     * Lọc theo NODE cây Loại hàng → Tên hàng: nhận danh sách mặt hàng cấp cuối của node.
     * {@code null} = chưa chọn node (không lọc); rỗng = node không có mặt hàng nào ⇒ không trả dòng nào.
     */
    public static Specification<QualityCriteriaSet> hasGoodsIdIn(Collection<Long> goodsIds) {
        return (root, query, cb) -> {
            if (goodsIds == null) {
                return cb.conjunction();
            }
            return goodsIds.isEmpty() ? cb.disjunction() : root.get(GOODS_ID).in(goodsIds);
        };
    }

    public static Specification<QualityCriteriaSet> hasCriteriaGroup(String criteriaGroup) {
        return (root, query, cb) -> (criteriaGroup == null || criteriaGroup.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("criteriaGroup"), criteriaGroup);
    }

    public static Specification<QualityCriteriaSet> hasGoodsCategoryId(Long goodsCategoryId) {
        return (root, query, cb) -> goodsCategoryId == null
                ? cb.conjunction()
                : cb.equal(root.get("goodsCategoryId"), goodsCategoryId);
    }

    /** Lọc theo mặt hàng (ô "Tên hàng hóa") — cascade sau khi đã chọn Loại hàng. */
    public static Specification<QualityCriteriaSet> hasGoodsId(Long goodsId) {
        return (root, query, cb) -> goodsId == null
                ? cb.conjunction()
                : cb.equal(root.get(GOODS_ID), goodsId);
    }

    public static Specification<QualityCriteriaSet> hasApplyScope(String applyScope) {
        return (root, query, cb) -> (applyScope == null || applyScope.isBlank())
                ? cb.conjunction()
                // Nhận cả mã mới (0/1) lẫn mã cũ (NhapHang/XuatHang) — dữ liệu chuyển sang mã mới sau deploy.
                : root.get("applyScope").in(QualityApplyScope.codesOf(applyScope));
    }

    /**
     * Bộ CHƯA bị xóa mềm. Cột {@code STATUS} của bảng là cờ xóa mềm (0 = đã xóa — md 21/10: bộ bị xóa "không còn hiển
     * thị trong danh sách, không chuyển sang Hết hiệu lực"); {@code STATUS} rỗng của dữ liệu cũ vẫn tính là còn.
     */
    public static Specification<QualityCriteriaSet> notDeleted() {
        return (root, query, cb) -> cb.or(cb.isNull(root.get(STATUS)), cb.notEqual(root.get(STATUS), 0));
    }

    /**
     * Lọc theo trạng thái HIỆU LỰC (1) / HẾT HIỆU LỰC (0) / CHƯA HIỆU LỰC (3), TÍNH THEO {@code today} chứ không đọc cột {@code STATUS}: bộ
     * hết hiệu lực khi Ngày hết hiệu lực nhỏ hơn ngày hiện tại, còn lại (kể cả để trống) là hiệu lực. {@code null} =
     * không lọc.
     *
     * <p>Hiệu lực viết rõ {@code expiry IS NULL OR expiry >= today} thay vì phủ định của "hết hạn": {@code NOT (expiry <
     * today)} với {@code expiry} rỗng ra UNKNOWN trong SQL nên dòng không hạn bị loại mất.</p>
     */
    public static Specification<QualityCriteriaSet> hasValidity(Integer validity, LocalDate today) {
        return (root, query, cb) -> {
            if (validity == null) {
                return cb.conjunction();
            }
            Path<LocalDate> expiry = root.get("expiryDate");
            Path<LocalDate> effective = root.get("effectiveDate");
            Predicate notExpired = cb.or(cb.isNull(expiry), cb.greaterThanOrEqualTo(expiry, today));
            if (validity == 0) {
                return cb.lessThan(expiry, today);
            }
            // 3 = Chưa hiệu lực: Ngày hiệu lực ở tương lai (và chưa quá hạn). Mã khác 0/3 giữ nghĩa cũ (hiệu lực).
            if (validity == 3) {
                return cb.and(notExpired, cb.greaterThan(effective, today));
            }
            return cb.and(notExpired, cb.or(cb.isNull(effective), cb.lessThanOrEqualTo(effective, today)));
        };
    }
}
