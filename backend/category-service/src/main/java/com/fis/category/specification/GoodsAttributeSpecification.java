package com.fis.category.specification;

import com.business.common.specification.UnaccentedLike;
import com.business.common.service.support.SheetLegacyCodes;
import com.fis.category.entity.GoodsAttribute;
import org.springframework.data.jpa.domain.Specification;

/**
 * JPA Specification cho bảng GOODS_ATTRIBUTE.
 *
 * <p><b>Mọi điều kiện {@code LIKE} ở đây không phân biệt dấu tiếng Việt</b> (hanx chốt
 * 23/09/2026) — xem {@link UnaccentedLike}.</p>
 *
 * <p>⚠️ {@link #hasDataType(String)} <b>cố ý không đổi</b>: nó là {@code IN} trên danh sách cứng,
 * và danh sách đó ánh xạ <b>từ đồng nghĩa nghiệp vụ</b> ({@code DROPDOWN} ↔ "Danh sách (chọn 1)")
 * chứ không chỉ khác nhau ở dấu. Thay bằng bỏ dấu sẽ làm mất phần ánh xạ đồng nghĩa.</p>
 *
 * @author system
 * @since 2026-09-03
 */
public class GoodsAttributeSpecification {

    private static final String STATUS = "status";

    private GoodsAttributeSpecification() {
    }

    public static Specification<GoodsAttribute> hasCode(String code) {
        return (root, query, cb) -> UnaccentedLike.isBlank(code)
                ? cb.conjunction()
                : UnaccentedLike.like(cb, root.get("attributeCode"), code);
    }

    public static Specification<GoodsAttribute> hasName(String name) {
        return (root, query, cb) -> UnaccentedLike.isBlank(name)
                ? cb.conjunction()
                : UnaccentedLike.like(cb, root.get("attributeName"), name);
    }

    public static Specification<GoodsAttribute> hasDataType(String dataType) {
        return (root, query, cb) -> {
            if (dataType == null || dataType.trim().isEmpty()) {
                return cb.conjunction();
            }
            // Mã mới (SO, LIST-1…) + mã cũ (NUMBER, DROPDOWN…) + chữ tiếng Việt: dữ liệu chuyển mã sau deploy.
            return cb.upper(root.get("dataType")).in(SheetLegacyCodes.DataType.variants(dataType));
        };
    }

    /**
     * Lọc theo loại hàng hóa áp dụng — gồm cả thuộc tính "Áp dụng: Tất cả".
     *
     * <p>"Tất cả" được lưu là {@code GOODS_CATEGORY_ID = NULL}; so bằng thuần sẽ loại mất các
     * thuộc tính này (DTNN_2026_PM-298). Cùng luật với
     * {@code GoodsAttributeRepository#findAllByCategoryIdAndNullCategory}.</p>
     */
    public static Specification<GoodsAttribute> hasGoodsCategoryId(Long goodsCategoryId) {
        return (root, query, cb) -> {
            if (goodsCategoryId == null || goodsCategoryId <= 0) {
                return cb.conjunction();
            }
            return cb.or(
                    cb.equal(root.get("goodsCategoryId"), goodsCategoryId),
                    cb.isNull(root.get("goodsCategoryId"))
            );
        };
    }

    public static Specification<GoodsAttribute> hasStatus(Integer status) {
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

    /**
     * Tìm nhanh: khớp chứa Mã thuộc tính <b>hoặc</b> Tên thuộc tính, bỏ dấu.
     *
     * <p>Ghép bằng <b>OR</b>, khác các spec còn lại trong lớp (ghép AND bởi lời gọi). Đổi sang AND
     * thì lưới rỗng mà API vẫn trả 200.</p>
     */
    public static Specification<GoodsAttribute> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(keyword)) {
                return cb.conjunction();
            }
            return cb.or(
                    UnaccentedLike.like(cb, root.get("attributeCode"), keyword),
                    UnaccentedLike.like(cb, root.get("attributeName"), keyword)
            );
        };
    }
}
