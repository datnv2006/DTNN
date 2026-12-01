package com.fis.category.specification;

import com.business.common.specification.UnaccentedLike;
import com.business.common.util.VietnameseText;
import com.business.common.service.support.SheetLegacyCodes;
import com.fis.category.entity.PreservationCriteria;
import org.springframework.data.jpa.domain.Specification;

/**
 * JPA Specification cho bảng PRESERVATION_CRITERIA.
 *
 * <p>Tìm kiếm bỏ dấu tiếng Việt theo chuẩn {@link UnaccentedLike}
 * (chi_tieu_so_bq.md: "Tìm gần đúng, bỏ dấu, khớp chứa theo Mã chỉ tiêu hoặc Tên chỉ tiêu").</p>
 *
 * @author system
 * @since 2026-09-08
 */
public class PreservationCriteriaSpecification {

    private static final String STATUS = "status";

    private PreservationCriteriaSpecification() {
    }

    public static Specification<PreservationCriteria> hasCode(String code) {
        return (root, query, cb) -> UnaccentedLike.isBlank(code)
                ? cb.conjunction()
                : UnaccentedLike.like(cb, root.get("criteriaCode"), code);
    }

    public static Specification<PreservationCriteria> hasName(String name) {
        return (root, query, cb) -> UnaccentedLike.isBlank(name)
                ? cb.conjunction()
                : UnaccentedLike.like(cb, root.get("criteriaName"), name);
    }

    public static Specification<PreservationCriteria> hasGoodsCategoryId(Long goodsCategoryId) {
        return (root, query, cb) -> {
            if (goodsCategoryId == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("goodsCategoryId"), goodsCategoryId);
        };
    }

    public static Specification<PreservationCriteria> hasGoodsId(Long goodsId) {
        return (root, query, cb) -> {
            if (goodsId == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("goodsId"), goodsId);
        };
    }

    /**
     * Lọc theo Loại hàng — KHỚP CHÍNH XÁC tên (không phân biệt hoa/thường, dấu, khoảng trắng hai đầu).
     * Ô lọc nâng cao và cây Loại hàng → Tên hàng đều gửi nguyên tên trong danh mục; khớp chứa ({@code LIKE %x%})
     * sẽ kéo thêm cả các loại hàng có tên chứa chuỗi đó.
     */
    public static Specification<PreservationCriteria> hasGoodsClassName(String goodsClassName) {
        return equalsUnaccented("goodsClassName", goodsClassName);
    }

    /** Lọc theo Tên hàng — khớp chính xác, xem {@link #hasGoodsClassName(String)}. */
    public static Specification<PreservationCriteria> hasGoodsName(String goodsName) {
        return equalsUnaccented("goodsName", goodsName);
    }

    private static Specification<PreservationCriteria> equalsUnaccented(String attribute, String value) {
        return (root, query, cb) -> UnaccentedLike.isBlank(value)
                ? cb.conjunction()
                : cb.equal(UnaccentedLike.normalizedColumn(cb, cb.trim(root.<String>get(attribute))),
                        VietnameseText.chuanHoa(value.trim()));
    }

    public static Specification<PreservationCriteria> hasDataType(String dataType) {
        return (root, query, cb) -> {
            if (dataType == null || dataType.trim().isEmpty()) {
                return cb.conjunction();
            }
            // Mã mới (SO, LIST-1…) + mã cũ (NUMBER, DROPDOWN…) + chữ tiếng Việt: dữ liệu chuyển mã sau deploy.
            return cb.upper(root.get("dataType")).in(SheetLegacyCodes.DataType.variants(dataType));
        };
    }

    public static Specification<PreservationCriteria> hasCheckType(String checkType) {
        return (root, query, cb) -> checkType == null || checkType.trim().isEmpty()
                ? cb.conjunction()
                : root.get("checkType").in(SheetLegacyCodes.StorageCheck.ALIAS.codesOf(checkType.trim().toUpperCase()));
    }

    public static Specification<PreservationCriteria> hasIndicatorType(String indicatorType) {
        return (root, query, cb) -> indicatorType == null || indicatorType.trim().isEmpty()
                ? cb.conjunction()
                : root.get("indicatorType").in(SheetLegacyCodes.Indicator.ALIAS.codesOf(indicatorType.trim().toUpperCase()));
    }

    public static Specification<PreservationCriteria> hasStatus(Integer status) {
        return (root, query, cb) -> {
            if (status == null) {
                return cb.conjunction();
            }
            if (status == 1) {
                return cb.or(cb.equal(root.get(STATUS), 1), cb.isNull(root.get(STATUS)));
            }
            return cb.equal(root.get(STATUS), 0);
        };
    }

    public static Specification<PreservationCriteria> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(keyword)) {
                return cb.conjunction();
            }
            return cb.or(
                    UnaccentedLike.like(cb, root.get("criteriaCode"), keyword),
                    UnaccentedLike.like(cb, root.get("criteriaName"), keyword)
            );
        };
    }
}
