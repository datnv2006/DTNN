package com.fis.inventory.specification;

import com.fis.inventory.constants.EquipmentServiceCodes;
import com.fis.inventory.entity.EquipmentMaintenance;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.model.WarrantyState;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.List;

/** Filter động cho Hồ sơ bảo hành / phiếu bảo dưỡng (EQUIPMENT_MAINTENANCE). */
public final class EquipmentMaintenanceSpecification {

    /** Phân hệ chất lượng không thuộc chiều nhập/xuất. */
    public static final String DIRECTION_NONE = "NONE";

    private static final String GOODS_ID = "goodsId";

    private EquipmentMaintenanceSpecification() {
    }

    /** Luôn ghép: chỉ lấy chứng từ của phân hệ chất lượng, không lẫn bản ghi luồng nhập/xuất. */
    public static Specification<EquipmentMaintenance> ofQualityModule() {
        return (root, query, cb) -> cb.equal(root.get("direction"), DIRECTION_NONE);
    }

    /**
     * Tìm nhanh: OR số hồ sơ / mã thiết bị / số serial / tên hàng.
     *
     * <p>Bảng không có cột tên hàng (chỉ GOODS_ID) nên tên hàng khớp qua subquery sang GOODS —
     * gọi thẳng {@code root.get("goodsName")} sẽ nổ lỗi thuộc tính không tồn tại lúc chạy.</p>
     */
    public static Specification<EquipmentMaintenance> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.isBlank()) {
                return cb.conjunction();
            }
            String pattern = "%" + keyword.trim().toUpperCase() + "%";
            Subquery<Long> matchedGoods = query.subquery(Long.class);
            Root<Goods> goods = matchedGoods.from(Goods.class);
            matchedGoods.select(goods.get(GOODS_ID))
                    .where(cb.like(cb.upper(goods.get("goodsName")), pattern));
            return cb.or(
                    cb.like(cb.upper(root.get("docNo")), pattern),
                    cb.like(cb.upper(root.get("equipmentCode")), pattern),
                    cb.like(cb.upper(root.get("serialNo")), pattern),
                    root.get(GOODS_ID).in(matchedGoods));
        };
    }

    public static Specification<EquipmentMaintenance> hasServiceType(String serviceType) {
        return (root, query, cb) -> (serviceType == null || serviceType.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("serviceType"), serviceType);
    }

    public static Specification<EquipmentMaintenance> hasWarehouseId(Long warehouseId) {
        return (root, query, cb) -> warehouseId == null
                ? cb.conjunction()
                : cb.equal(root.get("warehouseId"), warehouseId);
    }

    /**
     * Hồ sơ ghi vào một trong các nút kho cho trước (điểm kho + toàn bộ nút con, service tự dựng).
     * {@code null} = không lọc; danh sách rỗng = không nút nào khớp.
     */
    public static Specification<EquipmentMaintenance> inWarehouses(List<Long> warehouseIds) {
        return (root, query, cb) -> {
            if (warehouseIds == null) {
                return cb.conjunction();
            }
            return warehouseIds.isEmpty() ? cb.disjunction() : root.get("warehouseId").in(warehouseIds);
        };
    }

    public static Specification<EquipmentMaintenance> hasGoodsCategoryId(Long goodsCategoryId) {
        return (root, query, cb) -> goodsCategoryId == null
                ? cb.conjunction()
                : cb.equal(root.get("goodsCategoryId"), goodsCategoryId);
    }

    /**
     * Lọc trạng thái bảo hành theo NGÀY HÔM NAY, không theo cột WARRANTY_STATE đã lưu: cột đó là ảnh
     * chụp lúc ghi, hồ sơ "Đang bảo hành" từ tháng trước có thể đã quá hạn.
     */
    public static Specification<EquipmentMaintenance> hasWarrantyState(String warrantyState, LocalDate today) {
        return (root, query, cb) -> {
            if (warrantyState == null || warrantyState.isBlank()) {
                return cb.conjunction();
            }
            Path<LocalDate> start = root.get("warrantyStartDate");
            Path<LocalDate> end = root.get("warrantyEndDate");
            LocalDate nearExpiryLimit = today.plusDays(WarrantyState.NEAR_EXPIRY_DAYS);
            Predicate started = cb.or(cb.isNull(start), cb.lessThanOrEqualTo(start, today));
            return switch (warrantyState) {
                case WarrantyState.NOT_STARTED -> cb.greaterThan(start, today);
                case WarrantyState.EXPIRED -> cb.and(started, cb.lessThan(end, today));
                case WarrantyState.NEAR_EXPIRY -> cb.and(started, cb.between(end, today, nearExpiryLimit));
                case WarrantyState.ACTIVE -> cb.and(started, cb.greaterThan(end, nearExpiryLimit));
                default -> cb.disjunction();
            };
        };
    }

    public static Specification<EquipmentMaintenance> hasApprovalStatus(String approvalStatus) {
        return (root, query, cb) -> (approvalStatus == null || approvalStatus.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("approvalStatus"), approvalStatus);
    }

    /**
     * Khoảng ngày áp vào trường tương ứng với tab đang mở:
     * bảo dưỡng lọc theo "ngày bảo dưỡng gần nhất", bảo hành lọc theo "ngày bắt đầu bảo hành".
     * Dùng chung một cặp from/to cho mọi tab nên phải chọn trường ở đây, không để FE tự đoán.
     */
    public static Specification<EquipmentMaintenance> inDateRange(
            String serviceType, LocalDate fromDate, LocalDate toDate) {
        String field = "MAINTENANCE".equals(serviceType) ? "lastMaintenanceDate" : "warrantyStartDate";
        return dateBetween(field, fromDate, toDate);
    }

    public static Specification<EquipmentMaintenance> hasEquipmentCode(String equipmentCode) {
        return (root, query, cb) -> (equipmentCode == null || equipmentCode.isBlank())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("equipmentCode")), "%" + equipmentCode.trim().toUpperCase() + "%");
    }

    public static Specification<EquipmentMaintenance> hasEquipmentName(String equipmentName) {
        return (root, query, cb) -> {
            if (equipmentName == null || equipmentName.isBlank()) {
                return cb.conjunction();
            }
            String pattern = "%" + equipmentName.trim().toUpperCase() + "%";
            Subquery<Long> matchedGoods = query.subquery(Long.class);
            Root<Goods> goods = matchedGoods.from(Goods.class);
            matchedGoods.select(goods.get(GOODS_ID))
                    .where(cb.like(cb.upper(goods.get("goodsName")), pattern));
            return root.get(GOODS_ID).in(matchedGoods);
        };
    }

    public static Specification<EquipmentMaintenance> hasSerialNo(String serialNo) {
        return (root, query, cb) -> (serialNo == null || serialNo.isBlank())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("serialNo")), "%" + serialNo.trim().toUpperCase() + "%");
    }

    public static Specification<EquipmentMaintenance> hasPartnerOrg(String partnerOrg) {
        return (root, query, cb) -> (partnerOrg == null || partnerOrg.isBlank())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("partnerOrg")), "%" + partnerOrg.trim().toUpperCase() + "%");
    }

    /**
     * Lọc Loại bảo hành / Loại bảo dưỡng theo CẢ mã cũ (PERIODIC…) lẫn mã mới (0..4) — bảng quy mã khác nhau theo
     * {@code serviceType} (tab Bảo hành vs Bảo dưỡng), dữ liệu chuyển mã sau deploy.
     */
    public static Specification<EquipmentMaintenance> hasWarrantyType(String serviceType, String warrantyType) {
        return (root, query, cb) -> (warrantyType == null || warrantyType.isBlank())
                ? cb.conjunction()
                : root.get("warrantyType").in(EquipmentServiceCodes.codesOf(serviceType, warrantyType));
    }

    public static Specification<EquipmentMaintenance> hasEquipmentTypeId(Long equipmentTypeId) {
        return (root, query, cb) -> equipmentTypeId == null
                ? cb.conjunction()
                : cb.equal(root.get("equipmentTypeId"), equipmentTypeId);
    }

    public static Specification<EquipmentMaintenance> dateBetween(String field, LocalDate fromDate, LocalDate toDate) {
        return (root, query, cb) -> {
            if (fromDate == null && toDate == null) {
                return cb.conjunction();
            }
            if (fromDate == null) {
                return cb.lessThanOrEqualTo(root.get(field), toDate);
            }
            if (toDate == null) {
                return cb.greaterThanOrEqualTo(root.get(field), fromDate);
            }
            return cb.between(root.get(field), fromDate, toDate);
        };
    }
}
