package com.fis.inventory.specification;

import com.business.common.specification.UnaccentedLike;
import com.fis.inventory.constants.PreservationCodes;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.entity.PreservationLog;
import com.fis.inventory.entity.Warehouse;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Filter động cho Sổ theo dõi bảo quản (PRESERVATION_BOOK). */
public final class PreservationBookSpecification {

    private static final String FIELD_GOODS_ID = "goodsId";
    private static final String FIELD_GOODS_CATEGORY_ID = "goodsCategoryId";
    private static final String FIELD_WAREHOUSE_ID = "warehouseId";
    private static final String FIELD_BOOK_ID = "bookId";
    private static final String FIELD_ID = "id";

    private PreservationBookSpecification() {
    }

    /**
     * Tìm nhanh: OR Số sổ / Loại hàng — đúng 2 field đặc tả ghi ở placeholder
     * "Tìm theo Số sổ, Loại hàng".
     *
     * <p>Loại hàng không có cột trên bảng sổ (chỉ {@code GOODS_CATEGORY_ID}) nên khớp qua subquery
     * sang {@code GOODS_CATEGORY}.</p>
     * 
     * Tìm nhanh (tra-cuu-nhat-ky-bao-quan):
     * Tìm gần đúng theo Tên hàng hóa · Ngăn/Lô · Nhà kho · Điểm kho · Số sổ · Số hợp đồng · Loại hàng.
     * Sử dụng {@link UnaccentedLike} chuẩn của dự án: tự động chuẩn hoá Unicode NFD sang NFC,
     * tìm kiếm không phân biệt dấu tiếng Việt và hoa/thường, escape ký tự đặc biệt.
     */
    public static Specification<PreservationBook> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(keyword)) {
                return cb.conjunction();
            }

            // Subquery tìm theo Tên hàng hóa (GOODS)
            Subquery<Long> matchedGoods = query.subquery(Long.class);
            Root<Goods> goods = matchedGoods.from(Goods.class);
            matchedGoods.select(goods.get(FIELD_GOODS_ID))
                    .where(UnaccentedLike.like(cb, goods.get("goodsName"), keyword));

            // Subquery tìm theo Loại hàng (GOODS_CATEGORY)
            Subquery<Long> matchedCategories = query.subquery(Long.class);
            Root<GoodsCategory> category = matchedCategories.from(GoodsCategory.class);
            matchedCategories.select(category.get(FIELD_ID))
                    .where(UnaccentedLike.like(cb, category.get("categoryName"), keyword));

            // Subquery tìm theo Tên kho / Nhà kho / Ngăn / Lô / Điểm kho (WAREHOUSE - name hoặc code)
            Subquery<Long> matchedWarehouses = query.subquery(Long.class);
            Root<Warehouse> warehouse = matchedWarehouses.from(Warehouse.class);
            matchedWarehouses.select(warehouse.get(FIELD_ID))
                    .where(cb.or(
                            UnaccentedLike.like(cb, warehouse.get("name"), keyword),
                            UnaccentedLike.like(cb, warehouse.get("code"), keyword)));

            return cb.or(
                    UnaccentedLike.like(cb, root.get("bookNo"), keyword),
                    UnaccentedLike.like(cb, root.get("contractNo"), keyword),
                    root.get(FIELD_GOODS_ID).in(matchedGoods),
                    root.get(FIELD_GOODS_CATEGORY_ID).in(matchedCategories),
                    root.get(FIELD_WAREHOUSE_ID).in(matchedWarehouses));
        };
    }

    /**
     * Lọc theo DANH SÁCH nút kho — dùng cho ô "Điểm kho dự trữ": service đã đổi điểm kho thành
     * toàn bộ cây con của nó.
     *
     * <p>Danh sách RỖNG nghĩa là điểm kho đó không có nút con nào: trả {@code disjunction()} (không
     * khớp gì) chứ KHÔNG phải {@code conjunction()} — nếu không, chọn điểm kho rỗng lại hóa ra bỏ
     * luôn điều kiện và hiện toàn bộ sổ.</p>
     */
    public static Specification<PreservationBook> warehouseIdIn(List<Long> warehouseIds) {
        return (root, query, cb) -> {
            if (warehouseIds == null) {
                return cb.conjunction();
            }
            return warehouseIds.isEmpty() ? cb.disjunction() : root.get(FIELD_WAREHOUSE_ID).in(warehouseIds);
        };
    }

    /** Lọc theo danh sách bookId khớp điều kiện chứng từ (tra-cuu-nhat-ky-bao-quan.md:147-155). */
    public static Specification<PreservationBook> bookIdIn(List<Long> bookIds) {
        return (root, query, cb) -> {
            if (bookIds == null) {
                return cb.conjunction();
            }
            return bookIds.isEmpty() ? cb.disjunction() : root.get(FIELD_BOOK_ID).in(bookIds);
        };
    }

    /**
     * Ô "Số lô/ngăn/kho" — khớp gần đúng theo TÊN **hoặc MÃ** nút kho mà sổ đang gắn.
     *
     * <p>Khớp cả hai vì đặc tả và map DB nói khác nhau: cột trên lưới hiển thị TÊN nút
     * ("Ngăn 113 / Lô 02-1") nên người dùng gõ theo tên, còn map của hanx gắn ô lọc này vào
     * {@code WAREHOUSE.CODE} ("mã nút lá cây kho"). Chỉ khớp một bên thì nửa số người dùng gõ
     * đúng vẫn ra bảng rỗng; khớp cả hai không có ca nào sai.</p>
     */
    public static Specification<PreservationBook> hasBinName(String binName) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(binName)) {
                return cb.conjunction();
            }
            Subquery<Long> matched = query.subquery(Long.class);
            Root<Warehouse> warehouse = matched.from(Warehouse.class);
            matched.select(warehouse.get(FIELD_ID))
                    .where(cb.or(
                            UnaccentedLike.like(cb, warehouse.get("name"), binName),
                            UnaccentedLike.like(cb, warehouse.get("code"), binName)));
            return root.get(FIELD_WAREHOUSE_ID).in(matched);
        };
    }

    /** Thanh chọn cụm "Loại hàng": null = không lọc; rỗng = cụm không có loại hàng nào → không khớp gì. */
    public static Specification<PreservationBook> goodsCategoryIdIn(List<Long> goodsCategoryIds) {
        return (root, query, cb) -> {
            if (goodsCategoryIds == null) {
                return cb.conjunction();
            }
            return goodsCategoryIds.isEmpty() ? cb.disjunction() : root.get(FIELD_GOODS_CATEGORY_ID).in(goodsCategoryIds);
        };
    }

    /** Ô "Tên hàng" — tên không nằm trên bảng sổ (chỉ {@code GOODS_ID}) nên khớp qua subquery sang {@code GOODS}. */
    public static Specification<PreservationBook> hasGoodsName(String goodsName) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(goodsName)) {
                return cb.conjunction();
            }
            Subquery<Long> matched = query.subquery(Long.class);
            Root<Goods> goods = matched.from(Goods.class);
            matched.select(goods.get(FIELD_GOODS_ID))
                    .where(UnaccentedLike.like(cb, goods.get("goodsName"), goodsName));
            return root.get(FIELD_GOODS_ID).in(matched);
        };
    }

    /** Ô "Loại kiểm tra" — sổ có ít nhất 1 lần ghi chép đúng loại kiểm tra (loại kiểm tra thuộc từng lần ghi). */
    public static Specification<PreservationBook> hasLogOfCheckType(String checkType) {
        return (root, query, cb) -> {
            if (checkType == null || checkType.isBlank()) {
                return cb.conjunction();
            }
            Subquery<Long> matched = query.subquery(Long.class);
            Root<PreservationLog> log = matched.from(PreservationLog.class);
            matched.select(log.get(FIELD_BOOK_ID)).where(log.get("checkType").in(PreservationCodes.CheckType.ALIAS.codesOf(checkType)));
            return root.get(FIELD_BOOK_ID).in(matched);
        };
    }

    public static Specification<PreservationBook> hasLogStatus(String logStatus) {
        return (root, query, cb) -> logStatus == null || logStatus.isBlank()
                ? cb.conjunction()
                // Nhận cả mã cũ (da-mo…) lẫn mã mới (0/1/2): dữ liệu chuyển sang mã mới sau deploy.
                : root.get("logStatus").in(PreservationCodes.LogStatus.ALIAS.codesOf(logStatus));
    }

    /** Họ và tên thủ kho — khớp gần đúng, không phân biệt hoa thường. */
    public static Specification<PreservationBook> hasKeeper(String keeper) {
        return (root, query, cb) -> UnaccentedLike.isBlank(keeper)
                ? cb.conjunction()
                : UnaccentedLike.like(cb, root.get("keeper"), keeper);
    }

    /** Khoảng Số lượng; chỉ truyền một đầu thì chặn một phía. */
    public static Specification<PreservationBook> inQtyRange(BigDecimal from, BigDecimal to) {
        return (root, query, cb) -> {
            if (from == null && to == null) {
                return cb.conjunction();
            }
            if (from == null) {
                return cb.lessThanOrEqualTo(root.get("qty"), to);
            }
            if (to == null) {
                return cb.greaterThanOrEqualTo(root.get("qty"), from);
            }
            return cb.between(root.get("qty"), from, to);
        };
    }

    /**
     * Ô "Số lượng" (So-bao-quan.md dòng 22): khớp CHỨA trên chuỗi số lượng; trống thì không lọc. Dấu thập phân của chuỗi
     * quy về "." ({@code REPLACE}) để không phụ thuộc NLS_NUMERIC_CHARACTERS của phiên Oracle; % _ \ người dùng gõ là chữ
     * thường (thoát bằng \), không phải ký tự đại diện của LIKE.
     */
    public static Specification<PreservationBook> qtyContains(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.isBlank()) {
                return cb.conjunction();
            }
            String literal = keyword.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
            return cb.like(
                    cb.function("REPLACE", String.class, root.get("qty").as(String.class), cb.literal(","), cb.literal(".")),
                    "%" + literal + "%", '\\');
        };
    }

    /** Quy cách phẩm chất — khớp gần đúng. */
    public static Specification<PreservationBook> hasQualitySpec(String qualitySpec) {
        return (root, query, cb) -> UnaccentedLike.isBlank(qualitySpec)
                ? cb.conjunction()
                : UnaccentedLike.like(cb, root.get("qualitySpec"), qualitySpec);
    }

    /** Phương thức bảo quản — khớp gần đúng. */
    public static Specification<PreservationBook> hasPreservationMethod(String preservationMethod) {
        return (root, query, cb) -> UnaccentedLike.isBlank(preservationMethod)
                ? cb.conjunction()
                : UnaccentedLike.like(cb, root.get("preservationMethod"), preservationMethod);
    }

    public static Specification<PreservationBook> hasWarehouseId(Long warehouseId) {
        return (root, query, cb) -> warehouseId == null
                ? cb.conjunction()
                : cb.equal(root.get(FIELD_WAREHOUSE_ID), warehouseId);
    }

    public static Specification<PreservationBook> hasGoodsCategoryId(Long goodsCategoryId) {
        return (root, query, cb) -> goodsCategoryId == null
                ? cb.conjunction()
                : cb.equal(root.get(FIELD_GOODS_CATEGORY_ID), goodsCategoryId);
    }

    public static Specification<PreservationBook> hasApprovalStatus(String approvalStatus) {
        return (root, query, cb) -> (approvalStatus == null || approvalStatus.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("approvalStatus"), approvalStatus);
    }

    /**
     * Lọc theo khoảng thời gian nhập kho: lấy sổ có khoảng nhập GIAO với khoảng người dùng chọn,
     * chứ không bắt nằm trọn bên trong — lô nhập rải nhiều ngày vẫn phải tìm ra.
     */
    public static Specification<PreservationBook> inImportDateRange(LocalDate fromDate, LocalDate toDate) {
        return (root, query, cb) -> {
            if (fromDate == null && toDate == null) {
                return cb.conjunction();
            }
            if (fromDate == null) {
                return cb.lessThanOrEqualTo(root.get("importFromDate"), toDate);
            }
            if (toDate == null) {
                return cb.greaterThanOrEqualTo(root.get("importToDate"), fromDate);
            }
            return cb.and(
                    cb.lessThanOrEqualTo(root.get("importFromDate"), toDate),
                    cb.greaterThanOrEqualTo(root.get("importToDate"), fromDate));
        };
    }
}
