package com.fis.inventory.specification;

import com.business.common.specification.UnaccentedLike;
import com.fis.inventory.entity.DocGridAttr;
import com.fis.inventory.entity.DocHeader;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.StockCard;
import com.fis.inventory.entity.StockLedger;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;

/**
 * Filter động cho Thẻ kho (STOCK_CARD, CARD_TYPE = STOCK_CARD) và cho nguồn ô Số phiếu (nay là DOC_HEADER,
 * thay STOCK_VOUCHER đã xoá 2026-09-22).
 *
 * <p>Lọc chung với Thẻ kiểm kê (loại thẻ, trạng thái, tên hàng của dòng) dùng lại
 * {@link StockCardSpecification}; ở đây chỉ giữ phần riêng của Thẻ kho.</p>
 *
 * <p>{@code DOC_HEADER} không còn cột {@code WAREHOUSE_ID}/{@code GOODS_ID}/{@code GOODS_CATEGORY_ID}
 * (đẩy xuống {@code DOC_ATTR} động) và {@code DOC_LINE} đã bị xoá hẳn, thay bằng
 * {@code DOC_GRID_ATTR}. {@link #voucherHasGoodsCategory} và {@link #voucherTouchesWarehouses} đọc
 * qua 2 bảng đó theo field-key/grid-key truyền vào (hằng {@code VOUCHER_*} của {@code BinCardServiceImpl}).</p>
 */
public final class BinCardSpecification {

    private static final String STOCK_CARD_ID = "stockCardId";
    private static final String GOODS_ID = "goodsId";
    private static final String DOC_HEADER_ID = "docHeaderId";
    private static final String FIELD_KEY = "fieldKey";
    private static final String VALUE = "value";
    private static final String F_ATTR_NUM = "F_ATTR_NUM";


    private BinCardSpecification() {
    }

    // ===== STOCK_CARD =====

    public static Specification<StockCard> hasVoucherDirection(String direction) {
        return (root, query, cb) -> (direction == null || direction.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("voucherDirection"), direction);
    }

    /** Ô lọc "Số phiếu": chứa, không phân biệt dấu tiếng Việt và hoa/thường (quy định chung tìm kiếm). */
    public static Specification<StockCard> voucherNoLike(String voucherNo) {
        return (root, query, cb) -> UnaccentedLike.isBlank(voucherNo)
                ? cb.conjunction()
                : UnaccentedLike.like(cb, root.get("voucherNo"), voucherNo);
    }

    public static Specification<StockCard> cardDateFrom(LocalDate from) {
        return (root, query, cb) -> from == null
                ? cb.conjunction()
                : cb.greaterThanOrEqualTo(root.get("cardDate"), from);
    }

    public static Specification<StockCard> cardDateTo(LocalDate to) {
        return (root, query, cb) -> to == null
                ? cb.conjunction()
                : cb.lessThanOrEqualTo(root.get("cardDate"), to);
    }

    /**
     * Ô "Tìm nhanh": tên hàng của dòng · số phiếu — không phân biệt dấu tiếng Việt và hoa/thường (quy định chung tìm
     * kiếm; cùng {@link UnaccentedLike} với Thẻ kiểm kê).
     */
    public static Specification<StockCard> keywordLike(String keyword) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(keyword)) {
                return cb.conjunction();
            }
            Subquery<Long> sub = query.subquery(Long.class);
            Root<StockLedger> line = sub.from(StockLedger.class);
            sub.select(line.get("ledgerId")).where(
                    cb.equal(line.get(STOCK_CARD_ID), root.get(STOCK_CARD_ID)),
                    UnaccentedLike.like(cb, line.get("goodsName"), keyword));
            return cb.or(UnaccentedLike.like(cb, root.get("voucherNo"), keyword), cb.exists(sub));
        };
    }

    /** Thẻ KHÔNG ở trạng thái {@code approvalStatus} (vd bỏ thẻ Đã hủy khỏi sổ). */
    public static Specification<StockCard> approvalStatusNot(String approvalStatus) {
        return (root, query, cb) -> cb.notEqual(root.get("approvalStatus"), approvalStatus);
    }

    public static Specification<StockCard> hasWarehouse(Long warehouseId) {
        return (root, query, cb) -> cb.equal(root.get("warehouseId"), warehouseId);
    }

    /** Như {@link #hasWarehouse} nhưng cho NHIỀU kho trong 1 lần — dùng khi tính tồn theo lô, tránh N+1. */
    public static Specification<StockCard> hasWarehouseIn(Collection<Long> warehouseIds) {
        return (root, query, cb) -> warehouseIds == null || warehouseIds.isEmpty()
                ? cb.disjunction()
                : root.get("warehouseId").in(warehouseIds);
    }

    /**
     * Thẻ có đúng đơn giá {@code unitPrice} — so theo GIÁ TRỊ số ở DB (9200000 = 9200000.00), để lọc ngay ở
     * truy vấn thay vì tải mọi thẻ rồi lọc trong bộ nhớ.
     */
    public static Specification<StockCard> hasUnitPrice(BigDecimal unitPrice) {
        return (root, query, cb) -> unitPrice == null
                ? cb.disjunction()
                : cb.equal(root.get("unitPrice"), unitPrice);
    }

    /** Như {@link #hasUnitPrice} nhưng cho NHIỀU đơn giá trong 1 lần — dùng khi tính tồn theo lô. */
    public static Specification<StockCard> hasUnitPriceIn(Collection<BigDecimal> unitPrices) {
        return (root, query, cb) -> unitPrices == null || unitPrices.isEmpty()
                ? cb.disjunction()
                : root.get("unitPrice").in(unitPrices);
    }

    /** Dùng cho công thức "Tồn tính tới phiếu" — tìm thẻ gần nhất cùng kho + hàng + đơn giá. */
    public static Specification<StockCard> hasGoodsId(Long goodsId) {
        return (root, query, cb) -> goodsId == null
                ? cb.disjunction()
                : cb.equal(root.get(GOODS_ID), goodsId);
    }

    /** Như {@link #hasGoodsId} nhưng cho NHIỀU hàng trong 1 lần — dùng khi tính tồn theo lô, tránh N+1. */
    public static Specification<StockCard> hasGoodsIdIn(Collection<Long> goodsIds) {
        return (root, query, cb) -> goodsIds == null || goodsIds.isEmpty()
                ? cb.disjunction()
                : root.get(GOODS_ID).in(goodsIds);
    }

    /** Thẻ lập trước thẻ {@code stockCardId}; {@code null} (thêm mới) = mọi thẻ đã có. */
    public static Specification<StockCard> idBefore(Long stockCardId) {
        return (root, query, cb) -> stockCardId == null
                ? cb.conjunction()
                : cb.lessThan(root.get(STOCK_CARD_ID), stockCardId);
    }

    /** Chỉ lấy đúng 1 trạng thái — dùng cho công thức tồn hệ thống (spec: chỉ tính Đã duyệt). */
    public static Specification<StockCard> approvalStatusEquals(String approvalStatus) {
        return (root, query, cb) -> cb.equal(root.get("approvalStatus"), approvalStatus);
    }

    // ===== DOC_HEADER — phiếu nguồn của Tổng hợp thẻ =====

    public static Specification<DocHeader> voucherHasDirection(String direction) {
        return (root, query, cb) -> cb.equal(root.get("direction"), direction);
    }

    /** Phiếu có loại thuộc {@code docTypeCodes}; danh sách rỗng ⇒ không phiếu nào. */
    public static Specification<DocHeader> voucherHasDocTypes(java.util.Collection<String> docTypeCodes) {
        return (root, query, cb) -> docTypeCodes == null || docTypeCodes.isEmpty()
                ? cb.disjunction() : root.get("docTypeCode").in(docTypeCodes);
    }

    public static Specification<DocHeader> voucherHasApprovalStatus(String approvalStatus) {
        return (root, query, cb) -> cb.equal(root.get("approvalStatus"), approvalStatus);
    }

    /**
     * Loại hàng của phiếu — tra dòng ĐẦU TIÊN của lưới {@code GOODS} (grid-key/field-key tạm ở
     * hằng {@code VOUCHER_*} của {@code BinCardServiceImpl}) → {@code GOODS_ID} → {@code GOODS.GOODS_CATEGORY_ID}.
     * {@code null} = không lọc (mọi phiếu, mọi loại hàng).
     */
    public static Specification<DocHeader> voucherHasGoodsCategory(Long goodsCategoryId, String goodsGridKey,
                                                                    String goodsIdKey) {
        return (root, query, cb) -> {
            if (goodsCategoryId == null) {
                return cb.conjunction();
            }
            Subquery<Long> sub = query.subquery(Long.class);
            Root<DocGridAttr> grid = sub.from(DocGridAttr.class);
            Root<Goods> goods = sub.from(Goods.class);
            sub.select(grid.get(DOC_HEADER_ID)).where(
                    cb.equal(grid.get(DOC_HEADER_ID), root.get(DOC_HEADER_ID)),
                    cb.equal(grid.get("gridKey"), goodsGridKey),
                    cb.equal(grid.get(FIELD_KEY), goodsIdKey),
                    // DocGridAttr.VALUE là String — ép số bằng F_ATTR_NUM (giá trị không phải số -> NULL, khớp index IX_*_KEY_NUM).
                    cb.equal(goods.get(GOODS_ID), cb.function(F_ATTR_NUM, Long.class, grid.get(VALUE))),
                    cb.equal(goods.get("goodsCategoryId"), goodsCategoryId));
            return cb.exists(sub);
        };
    }

    public static Specification<DocHeader> voucherDocNoIn(Collection<String> docNos) {
        return (root, query, cb) -> docNos == null || docNos.isEmpty()
                ? cb.disjunction()
                : root.get("docNo").in(docNos);
    }

    // ===== GOODS =====

    public static Specification<Goods> goodsCodeIn(Collection<String> codes) {
        return (root, query, cb) -> codes == null || codes.isEmpty()
                ? cb.disjunction()
                : root.get("goodsCode").in(codes);
    }
}
