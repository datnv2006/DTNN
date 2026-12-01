package com.fis.category.specification;

import com.fis.category.entity.Goods;
import org.springframework.data.jpa.domain.Specification;

/**
 * Filter động cho Danh mục hàng hóa (GOODS).
 */
public final class GoodsSpecification {

    private GoodsSpecification() {
    }

    public static Specification<Goods> hasGoodsCode(String goodsCode) {
        return (root, query, cb) -> (goodsCode == null || goodsCode.isBlank())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("goodsCode")), "%" + goodsCode.toUpperCase() + "%");
    }

    public static Specification<Goods> hasGoodsName(String goodsName) {
        return (root, query, cb) -> (goodsName == null || goodsName.isBlank())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("goodsName")), "%" + goodsName.toUpperCase() + "%");
    }

    public static Specification<Goods> hasGoodsClass(String goodsClass) {
        return (root, query, cb) -> (goodsClass == null || goodsClass.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("goodsClass"), goodsClass);
    }

    /** Loc theo KHOA loai hang — dung cho cascade Loai hang -> Ten hang hoa. */
    public static Specification<Goods> hasGoodsCategoryId(Long goodsCategoryId) {
        return (root, query, cb) -> goodsCategoryId == null
                ? cb.conjunction()
                : cb.equal(root.get("goodsCategoryId"), goodsCategoryId);
    }

    public static Specification<Goods> hasStatus(Integer status) {
        return (root, query, cb) -> status == null
                ? cb.conjunction()
                : cb.equal(root.get("status"), status);
    }
}
