package com.fis.inventory.specification;

import com.fis.inventory.entity.StockMovement;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Bộ lọc động cho danh sách Nhập / Xuất hàng từ các Bộ/Ngành (STOCK_MOVEMENT IMPORT / EXPORT đã duyệt). Mọi giá trị đều
 * là tham số bind, không ghép chuỗi SQL.
 */
public final class MinistryMovementSpecification {

    /** Oracle giới hạn 1000 phần tử mỗi mệnh đề IN. */
    private static final int IN_CHUNK = 900;
    private static final String WAREHOUSE_ID = "warehouseId";

    private MinistryMovementSpecification() {
    }

    /**
     * Biến động đúng loại + trạng thái, nằm trong tập kho thuộc phạm vi Bộ/Ngành, do chính màn Bộ/Ngành tạo: không có
     * VOUCHER_ID / ORDER_ID / DECISION_ID (phiếu từ quy trình chứng từ luôn mang ít nhất một cột) và METHOD thuộc danh mục
     * Loại nhập/xuất của màn.
     */
    public static Specification<StockMovement> inScope(String type, String status, Collection<Long> warehouseIds,
                                                       Collection<String> methods) {
        return (root, query, cb) -> cb.and(cb.equal(root.get("movementType"), type),
                cb.equal(root.get("movementStatus"), status), in(root.get(WAREHOUSE_ID), warehouseIds, cb),
                root.get("voucherId").isNull(), root.get("orderId").isNull(), root.get("decisionId").isNull(),
                methods.isEmpty() ? cb.disjunction() : root.get("method").in(methods));
    }

    public static Specification<StockMovement> hasGoodsIn(Collection<Long> goodsIds) {
        return (root, query, cb) -> goodsIds == null ? cb.conjunction() : in(root.get("goodsId"), goodsIds, cb);
    }

    public static Specification<StockMovement> hasWarehouse(Long warehouseId) {
        return (root, query, cb) -> warehouseId == null ? cb.conjunction()
                : cb.equal(root.get(WAREHOUSE_ID), warehouseId);
    }

    public static Specification<StockMovement> hasMethod(String method) {
        return (root, query, cb) -> method == null || method.isBlank() ? cb.conjunction()
                : cb.equal(root.get("method"), method.trim());
    }

    public static Specification<StockMovement> inDateRange(LocalDate from, LocalDate to) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (from != null) {
                ps.add(cb.greaterThanOrEqualTo(root.get("movementDate"), from.atStartOfDay()));
            }
            if (to != null) {
                ps.add(cb.lessThan(root.get("movementDate"), to.plusDays(1).atStartOfDay()));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }

    /** Khớp tìm nhanh: kho thuộc tập kho khớp, hoặc hàng thuộc tập hàng khớp (rỗng cả hai thì không có kết quả). */
    public static Specification<StockMovement> matchesQuickSearch(Collection<Long> warehouseIds,
                                                                  Collection<Long> goodsIds) {
        return (root, query, cb) -> {
            List<Predicate> ors = new ArrayList<>();
            if (!warehouseIds.isEmpty()) {
                ors.add(in(root.get(WAREHOUSE_ID), warehouseIds, cb));
            }
            if (!goodsIds.isEmpty()) {
                ors.add(in(root.get("goodsId"), goodsIds, cb));
            }
            return ors.isEmpty() ? cb.disjunction() : cb.or(ors.toArray(new Predicate[0]));
        };
    }

    private static <T> Predicate in(Path<T> path, Collection<T> values, CriteriaBuilder cb) {
        if (values.isEmpty()) {
            return cb.disjunction();
        }
        List<T> all = List.copyOf(values);
        List<Predicate> chunks = new ArrayList<>();
        for (int i = 0; i < all.size(); i += IN_CHUNK) {
            chunks.add(path.in(all.subList(i, Math.min(all.size(), i + IN_CHUNK))));
        }
        return cb.or(chunks.toArray(new Predicate[0]));
    }
}
