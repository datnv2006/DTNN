package com.fis.inventory.repository;

import com.fis.inventory.entity.EquipmentMaintenance;
import com.fis.data.repository.BaseRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Repository Hồ sơ bảo hành / phiếu bảo dưỡng (EQUIPMENT_MAINTENANCE). */
@Repository
public interface EquipmentMaintenanceRepository extends BaseRepository<EquipmentMaintenance, Long> {

    /**
     * Check trùng số hồ sơ khi THÊM MỚI (UK_EQUIPMENT_MAINTENANCE_1 = DIRECTION +
     * DOC_NO).
     */
    boolean existsByDirectionAndDocNo(String direction, String docNo);

    /** Check trùng khi CẬP NHẬT — bỏ qua chính bản ghi đang sửa. */
    boolean existsByDirectionAndDocNoAndEquipmentMaintenanceIdNot(
            String direction, String docNo, Long equipmentMaintenanceId);

    /** Số hồ sơ lớn nhất cùng tiền tố (vd "BH-2026-") — để sinh số kế tiếp. */
    Optional<EquipmentMaintenance> findTopByDirectionAndDocNoStartingWithOrderByDocNoDesc(
            String direction, String docNoPrefix);

    /**
     * Lịch sử bảo hành/sửa chữa của MỘT thiết bị.
     *
     * <p>
     * Không có bảng lịch sử riêng: mỗi lần bảo hành là một bản ghi
     * {@code EQUIPMENT_MAINTENANCE}, nối với nhau qua số serial của thiết bị.
     * </p>
     */
    List<EquipmentMaintenance> findBySerialNoOrderByServiceFromDateDescEquipmentMaintenanceIdDesc(String serialNo);

    /**
     * Popup "Nhật ký bảo hành": các hồ sơ bảo hành cùng loại vật tư thiết bị, mới
     * nhất trước.
     */
    List<EquipmentMaintenance> findByDirectionAndServiceTypeAndGoodsCategoryIdOrderByServiceFromDateDescEquipmentMaintenanceIdDesc(
            String direction, String serviceType, Long goodsCategoryId);

    /** Đếm số lần đã bảo hành của một thiết bị — cột "Số lần BH" trên danh sách. */
    long countBySerialNo(String serialNo);

    /**
     * Số hiệu kế hoạch / số lệnh cho file "Xuất danh sách" — trả về cặp [DOC_HEADER_ID, DOC_NO].
     *
     * <p>{@code PLAN_ID}/{@code ORDER_ID} trỏ thẳng {@code DOC_HEADER} (chứng từ động 22/09) — bảng họ
     * {@code DOC_PLAN}/{@code DOC_ORDER} đã xoá, không JOIN nữa. {@code DOC_HEADER} thuộc
     * config-engine-service (backend/CLAUDE.md §1b): chỉ ĐỌC đúng cột số hiệu bằng native query, không
     * nhân bản entity. Oracle giới hạn 1000 phần tử IN — service tự chia lô.</p>
     */
    @Query(value = "SELECT h.DOC_HEADER_ID, h.DOC_NO FROM DOC_HEADER h"
        + " WHERE h.DOC_HEADER_ID IN (:ids)", nativeQuery = true)
    List<Object[]> findDocNos(@Param("ids") Collection<Long> ids);

    /**
     * Hợp đồng đang hiệu lực + từng dòng hàng + Bên B, cho ô "Số hợp đồng" màn Bảo hành. Mỗi dòng
     * hàng một bản ghi (hợp đồng chưa khai hàng vẫn ra 1 dòng với cột hàng NULL). {@code keyword}
     * là mẫu LIKE đã viết hoa, NULL = không lọc.
     *
     * <p>Cột: CONTRACT_NO, CONTRACT_SIGN_DATE, CONTRACT_NAME, SUPPLIER_NAME, SUPPLIER_ADDRESS,
     * GOODS_CATEGORY_ID, GOODS_ID, GOODS_NAME, MANUFACTURE_YEAR, ORIGIN, CROP_SEASON (tên). Sổ bảo quản dùng
     * chung danh sách này cho ô Số hợp đồng (anh Hà 05/10).</p>
     */
    @Query(value = "SELECT c.CONTRACT_NO, c.CONTRACT_SIGN_DATE, c.CONTRACT_NAME,"
        + " NVL(s.SUPPLIER_NAME, c.SUPPLIER_NAME), s.ADDRESS,"
        // Dữ liệu đồng bộ có dòng hàng chỉ mang GOODS_ID, để trống GOODS_NAME → lấy tên từ danh mục.
        + " g.GOODS_CATEGORY_ID, g.GOODS_ID, NVL(g.GOODS_NAME, gd.GOODS_NAME), g.MANUFACTURE_YEAR, g.ORIGIN,"
        + " NVL((SELECT MAX(d.NAME) FROM AP_DOMAIN d WHERE d.TYPE IN ('CROP_SEASON', 'CROPSEASON')"
        + " AND d.CODE = g.CROP_SEASON), g.CROP_SEASON)"
        + " FROM SYNC_CONTRACT c"
        + " LEFT JOIN SYNC_SUPPLIER s ON s.SUPPLIER_ID = c.SUPPLIER_ID"
        + " LEFT JOIN SYNC_CONTRACT_GOODS g ON g.CONTRACT_ID = c.CONTRACT_ID"
        + " LEFT JOIN GOODS gd ON gd.GOODS_ID = g.GOODS_ID"
        + " WHERE NVL(c.STATUS, 1) = 1"
        + " AND (:keyword IS NULL OR UPPER(c.CONTRACT_NO) LIKE :keyword OR UPPER(c.CONTRACT_NAME) LIKE :keyword)"
        + " ORDER BY c.CONTRACT_SIGN_DATE DESC NULLS LAST, c.CONTRACT_ID DESC, g.SEQ_NO"
        + " FETCH FIRST 500 ROWS ONLY", nativeQuery = true)
    List<Object[]> findWarrantyContracts(@Param("keyword") String keyword);

    /**
     * Ngày bảo hành của mặt hàng trong tồn kho (tab Bảo hành, anh Hà 23/10: lấy từ STOCK_INVENTORY_DETAIL) — THEO TÊN HÀNG
     * (bao-hanh-vt-tb.md 23/10: chọn Số hợp đồng là tự điền 4 trường bảo hành theo Tên hàng, bug tester 26/10), không bắt
     * phải chọn vị trí. Ưu tiên dòng trùng Số serial người dùng nhập, rồi dòng ở đúng vị trí đã chọn, rồi ngày bắt đầu mới
     * nhất. {@code serialNo} truyền '-' khi trống, {@code warehouseId} truyền -1 khi chưa chọn (native query không nhận
     * tham số NULL ổn định).
     */
    @Query(value = "SELECT d.WARRANTY_START_DATE, d.WARRANTY_END_DATE, d.SERIAL_NO"
        + " FROM STOCK_INVENTORY s JOIN STOCK_INVENTORY_DETAIL d ON d.STOCK_INVENTORY_ID = s.STOCK_INVENTORY_ID"
        + " WHERE s.GOODS_ID = :goodsId AND d.WARRANTY_START_DATE IS NOT NULL"
        + " ORDER BY CASE WHEN UPPER(TRIM(d.SERIAL_NO)) = UPPER(TRIM(:serialNo)) THEN 0 ELSE 1 END,"
        + " CASE WHEN s.WAREHOUSE_ID = :warehouseId THEN 0 ELSE 1 END,"
        + " d.WARRANTY_START_DATE DESC, d.STOCK_INVENTORY_DETAIL_ID DESC"
        + " FETCH FIRST 1 ROWS ONLY", nativeQuery = true)
    List<Object[]> findStockWarranty(@Param("warehouseId") Long warehouseId, @Param("goodsId") Long goodsId,
                                     @Param("serialNo") String serialNo);

    @Query("SELECT DISTINCT e.partnerOrg FROM EquipmentMaintenance e " +
            "WHERE e.direction = 'NONE' AND e.serviceType = :serviceType " +
            "AND e.partnerOrg IS NOT NULL AND TRIM(e.partnerOrg) != ''")
    List<String> findDistinctPartnerOrgs(@Param("serviceType") String serviceType);
}
