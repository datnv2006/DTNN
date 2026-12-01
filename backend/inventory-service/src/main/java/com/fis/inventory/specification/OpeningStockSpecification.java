package com.fis.inventory.specification;

import com.business.common.specification.UnaccentedLike;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.OpeningStock;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.Collection;

/** Filter động cho Tồn kho ban đầu của Bộ/Ngành (OPENING_STOCK). */
public final class OpeningStockSpecification {

    private static final String GOODS_ID = "goodsId";
    private static final String WAREHOUSE_ID = "warehouseId";
    private static final String GOODS_CATEGORY_ID = "goodsCategoryId";
    private static final String OPENING_DATE = "openingDate";

    private OpeningStockSpecification() {
    }

    /**
     * Tìm nhanh (bỏ dấu, khớp chứa): Tên hàng / Danh mục hàng DTQG qua subquery sang GOODS, GOODS_CATEGORY;
     * Bộ/Ngành và Kho dự trữ khớp theo tên ở service (cây kho) rồi truyền vào {@code matchedWarehouseIds}.
     */
    public static Specification<OpeningStock> hasKeyword(String keyword, Collection<Long> matchedWarehouseIds) {
        return (root, query, cb) -> {
            if (UnaccentedLike.isBlank(keyword)) {
                return cb.conjunction();
            }
            Subquery<Long> matchedCategories = query.subquery(Long.class);
            Root<GoodsCategory> category = matchedCategories.from(GoodsCategory.class);
            matchedCategories.select(category.get("id"))
                    .where(UnaccentedLike.like(cb, category.get("categoryName"), keyword));

            Subquery<Long> matchedGoods = query.subquery(Long.class);
            Root<Goods> goods = matchedGoods.from(Goods.class);
            matchedGoods.select(goods.get(GOODS_ID))
                    .where(cb.or(
                            UnaccentedLike.like(cb, goods.get("goodsName"), keyword),
                            goods.get(GOODS_CATEGORY_ID).in(matchedCategories)));

            if (matchedWarehouseIds == null || matchedWarehouseIds.isEmpty()) {
                return root.get(GOODS_ID).in(matchedGoods);
            }
            return cb.or(root.get(GOODS_ID).in(matchedGoods), root.get(WAREHOUSE_ID).in(matchedWarehouseIds));
        };
    }

    /**
     * Kho thuộc tập nút cho trước (nhánh của Bộ/Ngành hoặc nhánh của Kho dự trữ đang lọc). {@code null} = không lọc;
     * tập RỖNG = Bộ/kho không có nút nào ⇒ không trả dòng nào (khác với không lọc).
     */
    public static Specification<OpeningStock> inWarehouses(Collection<Long> warehouseIds) {
        return (root, query, cb) -> {
            if (warehouseIds == null) {
                return cb.conjunction();
            }
            if (warehouseIds.isEmpty()) {
                return cb.disjunction();
            }
            return root.get(WAREHOUSE_ID).in(warehouseIds);
        };
    }

    /** Danh mục hàng DTQG — bảng không có cột danh mục nên lọc qua GOODS.GOODS_CATEGORY_ID. */
    public static Specification<OpeningStock> hasGoodsCategoryId(Long goodsCategoryId) {
        return (root, query, cb) -> {
            if (goodsCategoryId == null) {
                return cb.conjunction();
            }
            Subquery<Long> goodsOfCategory = query.subquery(Long.class);
            Root<Goods> goods = goodsOfCategory.from(Goods.class);
            goodsOfCategory.select(goods.get(GOODS_ID)).where(cb.equal(goods.get(GOODS_CATEGORY_ID), goodsCategoryId));
            return root.get(GOODS_ID).in(goodsOfCategory);
        };
    }

    public static Specification<OpeningStock> hasGoodsId(Long goodsId) {
        return (root, query, cb) -> goodsId == null ? cb.conjunction() : cb.equal(root.get(GOODS_ID), goodsId);
    }

    public static Specification<OpeningStock> openingDateFrom(LocalDate from) {
        return (root, query, cb) -> from == null ? cb.conjunction()
                : cb.greaterThanOrEqualTo(root.get(OPENING_DATE), from);
    }

    public static Specification<OpeningStock> openingDateTo(LocalDate to) {
        return (root, query, cb) -> to == null ? cb.conjunction()
                : cb.lessThanOrEqualTo(root.get(OPENING_DATE), to);
    }
}
