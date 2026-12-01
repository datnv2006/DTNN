package com.fis.category.specification;

import com.business.common.specification.UnaccentedLike;
import com.fis.category.constants.PurposeCodes;
import com.fis.category.entity.GoodsCategory;
import org.springframework.data.jpa.domain.Specification;

/**
 * Filter động cho Danh mục loại hàng hóa (GOODS_CATEGORY).
 *
 * <p><b>Mọi điều kiện {@code LIKE} ở đây không phân biệt dấu tiếng Việt</b> (hanx chốt
 * 23/09/2026) — xem {@link UnaccentedLike}. Khớp với tài liệu nghiệp vụ
 * {@code Document/business/docs/nhap-hang/danh-muc/danh-muc-loai-hang.md} §Search: "ô tìm nhanh
 * giới hạn đúng {@code maLoaiHang} + {@code loaiHang}, khớp chứa + <b>bỏ dấu</b>".</p>
 */
public final class GoodsCategorySpecification {

    private GoodsCategorySpecification() {
    }

    /**
     * Khớp khi chuỗi categoryCode của bản ghi CHỨA giá trị đã chọn.
     */
    public static Specification<GoodsCategory> hasCategoryCode(String categoryCode) {
        return (root, query, cb) -> UnaccentedLike.isBlank(categoryCode)
                ? cb.conjunction()
                : UnaccentedLike.like(cb, root.get("categoryCode"), categoryCode);
    }

    /**
     * Khớp khi chuỗi categoryName của bản ghi CHỨA giá trị đã chọn.
     */
    public static Specification<GoodsCategory> hasCategoryName(String categoryName) {
        return (root, query, cb) -> UnaccentedLike.isBlank(categoryName)
                ? cb.conjunction()
                : UnaccentedLike.like(cb, root.get("categoryName"), categoryName);
    }

    public static Specification<GoodsCategory> hasGoodsClassName(String goodsClassName) {
        return hasCategoryName(goodsClassName);
    }

    /**
     * Khớp khi mã Bộ/ngành quản lý thuộc bảng con GOODS_CATEGORY_MINISTRY.
     */
    public static Specification<GoodsCategory> hasMinistryCode(String ministryCode) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(ministryCode)) {
                return cb.conjunction();
            }
            var subquery = query.subquery(Long.class);
            var subRoot = subquery.from(com.fis.category.entity.GoodsCategoryMinistry.class);
            subquery.select(subRoot.get("goodsCategoryId"))
                    .where(UnaccentedLike.like(cb, subRoot.get("ministryCode"), ministryCode));
            return root.get("id").in(subquery);
        };
    }

    /**
     * Khớp chính xác mã Mục đích (AP_DOMAIN TYPE=PURPOSE).
     */
    public static Specification<GoodsCategory> hasPurpose(String purpose) {
        return (root, query, cb) -> UnaccentedLike.isBlank(purpose)
                ? cb.conjunction()
                // Nhận cả mã mới (0/1/2) lẫn mã cũ (BAO_QUAN/DU_TRU/KHAC) — dữ liệu chuyển mã sau deploy.
                : root.get("purpose").in(PurposeCodes.ALIAS.codesOf(purpose));
    }

    /**
     * Khớp chính xác với trạng thái (status).
     */
    public static Specification<GoodsCategory> hasStatus(Integer status) {
        return (root, query, cb) -> status == null
                ? cb.conjunction()
                : cb.equal(root.get("status"), status);
    }

    /**
     * Tìm nhanh (quick search): Khớp chứa Mã loại hàng hoặc Tên loại hàng.
     *
     * <p>Ghép bằng <b>OR</b>, khác mọi spec còn lại trong lớp (ghép AND bởi lời gọi). Ai "dọn code"
     * cho nó về cùng khuôn sẽ biến tìm nhanh thành "phải khớp CẢ 2 cột" — lưới rỗng, API vẫn 200.</p>
     */
    public static Specification<GoodsCategory> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(keyword)) {
                return cb.conjunction();
            }
            return cb.or(
                    UnaccentedLike.like(cb, root.get("categoryCode"), keyword),
                    UnaccentedLike.like(cb, root.get("categoryName"), keyword)
            );
        };
    }
}
