package com.fis.inventory.specification;

import com.fis.inventory.entity.MinistryQualityCheck;
import com.fis.inventory.entity.GoodsCategoryMinistry;
import com.fis.inventory.entity.Goods;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;

/** Bộ lọc động cho kết quả kiểm tra chất lượng hàng DTQG của bộ, ngành. */
public final class MinistryQualityCheckSpecification {

    private MinistryQualityCheckSpecification() {
    }

    public static Specification<MinistryQualityCheck> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.isBlank()) {
                return cb.conjunction();
            }
            String pattern = "%" + keyword.trim().toUpperCase() + "%";
            return cb.or(
                    ministryCodeMatches(root, query, cb, pattern),
                    cb.like(cb.upper(root.get("inspectorName")), pattern),
                    cb.like(cb.upper(root.get("minutesNo")), pattern),
                    cb.like(cb.upper(root.get("statusDesc")), pattern),
                    cb.like(cb.upper(root.get("note")), pattern));
        };
    }

    public static Specification<MinistryQualityCheck> hasMinistryCode(String ministryCode) {
        return (root, query, cb) -> {
            if (ministryCode == null || ministryCode.isBlank()) {
                return cb.conjunction();
            }
            String pattern = "%" + ministryCode.trim().toUpperCase() + "%";
            return ministryCodeMatches(root, query, cb, pattern);
        };
    }

    public static Specification<MinistryQualityCheck> hasGoodsCategoryId(Long goodsCategoryId) {
        return (root, query, cb) -> {
            if (goodsCategoryId == null) {
                return cb.conjunction();
            }
            Subquery<Long> goodsIds = query.subquery(Long.class);
            Root<Goods> goods = goodsIds.from(Goods.class);
            goodsIds.select(goods.get("goodsId"))
                    .where(cb.equal(goods.get("goodsCategoryId"), goodsCategoryId));
            return root.get("goodsId").in(goodsIds);
        };
    }

    public static Specification<MinistryQualityCheck> hasGoodsId(Long goodsId) {
        return (root, query, cb) -> goodsId == null
                ? cb.conjunction()
                : cb.equal(root.get("goodsId"), goodsId);
    }

    public static Specification<MinistryQualityCheck> hasWarehouseId(Long warehouseId) {
        return (root, query, cb) -> warehouseId == null
                ? cb.conjunction()
                : cb.equal(root.get("warehouseId"), warehouseId);
    }

    public static Specification<MinistryQualityCheck> hasInspectionKind(String inspectionKind) {
        return (root, query, cb) -> inspectionKind == null || inspectionKind.isBlank()
                ? cb.conjunction()
                : cb.equal(root.get("inspectionKind"), inspectionKind);
    }

    public static Specification<MinistryQualityCheck> inCheckDateRange(LocalDate fromDate, LocalDate toDate) {
        return (root, query, cb) -> {
            if (fromDate == null && toDate == null) {
                return cb.conjunction();
            }
            if (fromDate == null) {
                return cb.lessThanOrEqualTo(root.get("checkDate"), toDate);
            }
            if (toDate == null) {
                return cb.greaterThanOrEqualTo(root.get("checkDate"), fromDate);
            }
            return cb.between(root.get("checkDate"), fromDate, toDate);
        };
    }

    public static Specification<MinistryQualityCheck> hasInspectorName(String inspectorName) {
        return containsIgnoreCase("inspectorName", inspectorName);
    }

    public static Specification<MinistryQualityCheck> hasMinutesNo(String minutesNo) {
        return containsIgnoreCase("minutesNo", minutesNo);
    }

    public static Specification<MinistryQualityCheck> hasCheckResult(String checkResult) {
        return (root, query, cb) -> checkResult == null || checkResult.isBlank()
                ? cb.conjunction()
                : cb.equal(root.get("checkResult"), checkResult);
    }

    private static Specification<MinistryQualityCheck> containsIgnoreCase(String field, String value) {
        return (root, query, cb) -> value == null || value.isBlank()
                ? cb.conjunction()
                : cb.like(cb.upper(root.get(field)), "%" + value.trim().toUpperCase() + "%");
    }

    private static Predicate ministryCodeMatches(
            Root<MinistryQualityCheck> check,
            jakarta.persistence.criteria.CriteriaQuery<?> query,
            jakarta.persistence.criteria.CriteriaBuilder cb,
            String pattern) {
        Subquery<Integer> subquery = query.subquery(Integer.class);
        Root<GoodsCategoryMinistry> categoryMinistry = subquery.from(GoodsCategoryMinistry.class);
        Root<Goods> goods = subquery.from(Goods.class);
        subquery.select(cb.literal(1))
                .where(
                        cb.equal(goods.get("goodsId"), check.get("goodsId")),
                        cb.equal(categoryMinistry.get("goodsCategoryId"), goods.get("goodsCategoryId")),
                        cb.like(cb.upper(categoryMinistry.get("ministryCode")), pattern));
        return cb.exists(subquery);
    }
}
