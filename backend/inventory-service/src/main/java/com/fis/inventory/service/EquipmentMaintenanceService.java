package com.fis.inventory.service;

import com.fis.inventory.dto.EquipmentMaintenanceDto;
import com.fis.inventory.model.request.EquipmentMaintenanceFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;

import java.util.List;

/**
 * Nghiệp vụ Quản lý bảo hành, bảo dưỡng vật tư - thiết bị.
 *
 * <p>Một bảng {@code EQUIPMENT_MAINTENANCE} phục vụ cả hai nghiệp vụ, tách bằng
 * {@code SERVICE_TYPE}; {@code DIRECTION} luôn là {@code NONE} (ép ở tầng service).</p>
 *
 * <p>Luồng trạng thái: Dự thảo -(gửi duyệt)-> Chờ duyệt -(phê duyệt)-> Đã duyệt; Chờ duyệt
 * -(từ chối)-> Từ chối (kết thúc, không sửa/gửi lại); Chờ duyệt -(hủy văn bản)-> Đã hủy.</p>
 */
public interface EquipmentMaintenanceService {

    PageableResponse<EquipmentMaintenanceDto> search(SearchRequest<EquipmentMaintenanceFilterRequest> request);

    EquipmentMaintenanceDto getById(Long id);

    /** Luôn tạo ở Dự thảo; để trống số hồ sơ thì tự sinh. */
    EquipmentMaintenanceDto create(EquipmentMaintenanceDto dto);

    /** Chỉ hồ sơ Dự thảo. */
    EquipmentMaintenanceDto update(EquipmentMaintenanceDto dto);

    /** Chỉ hồ sơ Dự thảo. */
    void delete(Long id);

    /** Dự thảo -> Chờ duyệt; nhận hình thức gửi duyệt trong {@code dto}. */
    EquipmentMaintenanceDto submit(Long id, EquipmentMaintenanceDto dto);

    /** Chờ duyệt -> Đã duyệt. */
    EquipmentMaintenanceDto approve(Long id);

    /** Chờ duyệt -> Từ chối, bắt buộc có lý do. */
    EquipmentMaintenanceDto reject(Long id, String reason);

    /** Chờ duyệt -> Đã hủy (nút "Hủy văn bản"), bắt buộc có lý do. */
    EquipmentMaintenanceDto cancel(Long id, String reason);

    /**
     * Lịch sử bảo hành/sửa chữa của thiết bị trong bản ghi {@code id}.
     *
     * <p>Không có bảng lịch sử riêng: trả về các bản ghi khác CÙNG số serial, mới nhất trước.
     * Bản ghi đang xem cũng nằm trong danh sách vì bản thân nó là một lần bảo hành.</p>
     */
    List<EquipmentMaintenanceDto> getServiceLogs(Long id);

    /**
     * Popup "Nhật ký bảo hành" — các hồ sơ bảo hành cùng loại vật tư thiết bị.
     *
     * <p>Dùng được cả khi đang thêm mới (chưa có id): lọc theo loại người dùng vừa chọn trên form;
     * {@code excludeId} bỏ chính hồ sơ đang mở khỏi danh sách.</p>
     */
    List<EquipmentMaintenanceDto> getWarrantyLogs(Long goodsCategoryId, Long excludeId);

    /**
     * "Xuất danh sách" tab Bảo hành — file .xlsx theo đúng điều kiện lọc, KHÔNG phân trang.
     * Luôn ép {@code serviceType = WARRANTY} vì bộ cột file là của hồ sơ bảo hành.
     */
    byte[] exportWarranty(SearchRequest<EquipmentMaintenanceFilterRequest> request);

    /**
     * "Xuất danh sách" tab Bảo dưỡng — file .xlsx theo đúng điều kiện lọc, KHÔNG phân trang.
     * 7 cột chuẩn theo đặc tả bao-duong-vt-tb.md.
     */
    byte[] exportMaintenance(SearchRequest<EquipmentMaintenanceFilterRequest> request);

    /**
     * "Xuất Excel" tab Tra cứu thông tin bảo hành — file .xlsx theo đúng điều kiện lọc, KHÔNG phân trang.
     * Khuôn 17 cột theo đặc tả tra cứu.
     */
    byte[] exportWarrantyLookup(SearchRequest<EquipmentMaintenanceFilterRequest> request);

    /**
     * Thống kê bảo hành cho tab "Tra cứu thông tin BH" (5 chỉ số thẻ KPI: Tổng, Chưa đến hạn, Đang bảo hành, Sắp hết hạn, Quá hạn).
     * <p>
     * Theo đặc tả nghiệp vụ, 5 chỉ số này thống kê toàn cục trên toàn bộ hồ sơ bảo hành
     * của phân hệ Quản lý chất lượng (không phụ thuộc vào bộ lọc tìm kiếm trên giao diện).
     * </p>
     *
     * @return 5 chỉ số thống kê bảo hành (WarrantyLookupStatisticDto)
     */
    com.fis.inventory.dto.WarrantyLookupStatisticDto getWarrantyStatistics();

    /**
     * Danh sách đơn vị bảo hành / nhà cung cấp distinct theo loại dịch vụ (serviceType)
     * và chiều direction = 'NONE' dùng cho combobox lọc.
     */
    List<String> getDistinctProviders(String serviceType);

    /**
     * Hợp đồng (kèm từng dòng hàng + Bên B) cho ô "Số hợp đồng" màn Bảo hành — tìm gần đúng theo
     * số/tên hợp đồng, tối đa 500 dòng.
     */
    List<com.fis.inventory.dto.WarrantyContractOptionDto> getWarrantyContracts(String keyword);

    /**
     * Thời hạn bảo hành của mặt hàng theo tồn kho chi tiết — tự điền ô Thời hạn BH, Ngày bắt đầu BH tab Bảo hành THEO TÊN
     * HÀNG; {@code warehouseId} (nút sâu nhất đã chọn) và {@code serialNo} chỉ để ưu tiên dòng khớp, được để trống.
     * Không có dữ liệu tồn → {@code null}.
     */
    com.fis.inventory.dto.WarrantyStockInfoDto getStockWarranty(Long warehouseId, Long goodsId, String serialNo);

    /**
     * Đếm số lượng hồ sơ bảo hành theo từng tab trạng thái trên tập dữ liệu đã lọc.
     * 5 tab tương ứng với: Tất cả, Chưa đến hạn, Còn hạn, Sắp hết hạn, Hết hạn.
     *
     * @param request chứa điều kiện lọc
     * @return số lượng hồ sơ theo từng tab
     */
    com.fis.inventory.dto.WarrantyLookupStatisticDto countWarrantyTabs(SearchRequest<EquipmentMaintenanceFilterRequest> request);
}

