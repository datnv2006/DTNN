package com.fis.inventory.specification;

import com.business.common.specification.UnaccentedLike;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.StockCard;
import com.fis.inventory.entity.StockLedger;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.Collection;

/**
 * Filter động cho Thẻ kiểm kê (STOCK_CARD, CARD_TYPE = COUNT_CARD).
 */
public final class StockCardSpecification {

    private static final String LEDGER_ID = "ledgerId";
    private static final String STOCK_CARD_ID = "stockCardId";

    private StockCardSpecification() {
    }

    public static Specification<StockCard> hasCardType(String cardType) {
        return (root, query, cb) -> cb.equal(root.get("cardType"), cardType);
    }

    /**
     * Có ít nhất một dòng chi tiết thuộc Loại hàng: STOCK_LEDGER.GOODS_ID → GOODS.GOODS_CATEGORY_ID
     * (STOCK_CARD không có cột loại hàng).
     */
    public static Specification<StockCard> hasGoodsCategory(Long goodsCategoryId) {
        return (root, query, cb) -> {
            if (goodsCategoryId == null) {
                return cb.conjunction();
            }
            Subquery<Long> sub = query.subquery(Long.class);
            Root<StockLedger> line = sub.from(StockLedger.class);
            Subquery<Long> goodsOfCategory = sub.subquery(Long.class);
            Root<Goods> goods = goodsOfCategory.from(Goods.class);
            goodsOfCategory.select(goods.get("goodsId"))
                    .where(cb.equal(goods.get("goodsCategoryId"), goodsCategoryId));
            sub.select(line.get(LEDGER_ID)).where(
                    cb.equal(line.get(STOCK_CARD_ID), root.get(STOCK_CARD_ID)),
                    line.get("goodsId").in(goodsOfCategory));
            return cb.exists(sub);
        };
    }

    public static Specification<StockCard> hasApprovalStatus(String approvalStatus) {
        return (root, query, cb) -> (approvalStatus == null || approvalStatus.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("approvalStatus"), approvalStatus);
    }

    /** {@code null} = không lọc; rỗng = lọc theo nút kho không có Lô con nào ⇒ không ra bản ghi. */
    public static Specification<StockCard> inWarehouses(Collection<Long> warehouseIds) {
        return (root, query, cb) -> {
            if (warehouseIds == null) {
                return cb.conjunction();
            }
            if (warehouseIds.isEmpty()) {
                return cb.disjunction();
            }
            return root.get("warehouseId").in(warehouseIds);
        };
    }

    public static Specification<StockCard> cutoffFrom(LocalDate from) {
        return (root, query, cb) -> from == null
                ? cb.conjunction()
                : cb.greaterThanOrEqualTo(root.get("cutoffTime"), from.atStartOfDay());
    }

    /** "Đến ngày" trên cột CÓ GIỜ: lấy trọn ngày cuối (< 00:00 ngày kế tiếp). */
    public static Specification<StockCard> cutoffTo(LocalDate to) {
        return (root, query, cb) -> to == null
                ? cb.conjunction()
                : cb.lessThan(root.get("cutoffTime"), to.plusDays(1).atStartOfDay());
    }

    /**
     * Tên hàng của DÒNG ĐẦU TIÊN của thẻ (dòng có LEDGER_ID nhỏ nhất) khớp {@code text} — đúng giá trị cột "Tên hàng"
     * ở danh sách (prototype: {@code item.tenHang = chiTiet[0].tenHang}). Dòng thứ hai trở đi KHÔNG được tìm/lọc: thẻ
     * "Thóc tẻ; Gạo tẻ" tìm "gạo" sẽ không ra, vì cột Tên hàng chỉ hiện "Thóc tẻ".
     * Không phân biệt dấu tiếng Việt và hoa/thường (cả cột lẫn từ khóa cùng qua UnaccentedLike).
     */
    private static Predicate firstLineGoodsNameLike(Root<StockCard> root, CriteriaQuery<?> query, CriteriaBuilder cb,
                                                    String text) {
        Subquery<Long> sub = query.subquery(Long.class);
        Root<StockLedger> line = sub.from(StockLedger.class);
        Subquery<Long> firstLine = sub.subquery(Long.class);
        Root<StockLedger> other = firstLine.from(StockLedger.class);
        firstLine.select(cb.min(other.<Long>get(LEDGER_ID)))
                .where(cb.equal(other.get(STOCK_CARD_ID), line.get(STOCK_CARD_ID)));
        sub.select(line.get(LEDGER_ID)).where(
                cb.equal(line.get(STOCK_CARD_ID), root.get(STOCK_CARD_ID)),
                cb.equal(line.get(LEDGER_ID), firstLine),
                UnaccentedLike.like(cb, line.get("goodsName"), text));
        return cb.exists(sub);
    }

    /** Ô lọc nâng cao "Tên hàng": chỉ theo tên hàng hiển thị ở danh sách (dòng chi tiết đầu tiên). */
    public static Specification<StockCard> hasLineGoodsName(String goodsName) {
        return (root, query, cb) -> (goodsName == null || goodsName.isBlank())
                ? cb.conjunction()
                : firstLineGoodsNameLike(root, query, cb, goodsName);
    }

    /**
     * Ô "Tìm nhanh" (placeholder "tên hàng, nhà kho, điểm kho"): chỉ các trường HIỂN THỊ ở danh sách — tên hàng
     * (dòng đầu tiên) và tên các cấp kho (Chi cục · Điểm kho · Nhà kho · Ngăn · Lô).
     *
     * @param keywordWarehouseIds Lô có tên Nhà kho/Điểm kho/... chứa từ khóa — service tra sẵn trên
     *                            cây kho vì tên kho không nằm trong bảng STOCK_CARD
     */
    public static Specification<StockCard> keywordLike(String keyword, Collection<Long> keywordWarehouseIds) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.isBlank()) {
                return cb.conjunction();
            }
            Predicate byGoods = firstLineGoodsNameLike(root, query, cb, keyword);
            if (keywordWarehouseIds == null || keywordWarehouseIds.isEmpty()) {
                return byGoods;
            }
            return cb.or(byGoods, root.get("warehouseId").in(keywordWarehouseIds));
        };
    }
}
