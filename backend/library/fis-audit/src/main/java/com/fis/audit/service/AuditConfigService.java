package com.fis.audit.service;

import com.fis.audit.dto.AuditConfigDto;
import com.fis.audit.model.request.AuditConfigFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;

import java.util.List;

/**
 * Service nghiệp vụ (tầng UI Admin) cho cấu hình bật/tắt audit theo bảng - màn S11.
 * Tái dùng hạ tầng audit của module common: entity/repository {@code AuditConfig} (Oracle) và
 * {@code AuditToggleService} (đồng bộ Redis SET {@code audit:enabled}); màn này chỉ bổ sung
 * tìm kiếm phân trang + upsert + bật/tắt phục vụ giao diện quản trị.
 *
 * @author system
 * @since 2026-07-01
 */
public interface AuditConfigService {

    /**
     * Tìm kiếm cấu hình audit có phân trang theo từ khóa (entityName/tableName) và công tắc tổng.
     *
     * @param request điều kiện lọc + phân trang + sắp xếp
     * @return trang kết quả cấu hình
     */
    PageableResponse<AuditConfigDto> searchAuditConfigs(SearchRequest<AuditConfigFilterRequest> request);

    /**
     * Lưu cấu hình audit theo entity (upsert): tồn tại entityName thì cập nhật, chưa có thì tạo mới.
     * Sau khi lưu, nạp lại Redis SET {@code audit:enabled} qua AuditToggleService (Rule 5).
     *
     * @param dto dữ liệu cấu hình cần lưu
     * @return cấu hình đã lưu
     */
    AuditConfigDto saveAuditConfig(AuditConfigDto dto);

    /**
     * Cập nhật một cấu hình đã có theo {@code id} (load-then-copy, không upsert).
     *
     * <p>Khác {@link #saveAuditConfig(AuditConfigDto)}: hàm kia khóa theo {@code entityName} và tự
     * tạo mới khi chưa có; hàm này bắt buộc bản ghi phải tồn tại, không có thì ném
     * {@code NotFoundException}. Dùng cho nút Sửa của màn hình.</p>
     *
     * <p>Cho phép đổi {@code entityName} (sửa gõ nhầm) nhưng vẫn chặn trùng với bản ghi khác.
     * Lưu ý đổi {@code entityName} là đổi khóa so khớp của listener — bảng cũ ngừng ghi vết ngay.</p>
     *
     * @param id  định danh cấu hình cần sửa
     * @param dto dữ liệu mới
     * @return cấu hình sau khi cập nhật
     */
    AuditConfigDto updateAuditConfig(Long id, AuditConfigDto dto);

    /**
     * Xóa hẳn một cấu hình audit (hard delete) + nạp lại Redis.
     *
     * <p>Xóa xong entity đó trở về trạng thái "chưa cấu hình" ⇒ {@code isOn()} trả false ⇒ NGỪNG
     * ghi vết. Dữ liệu đã ghi trong Mongo không bị ảnh hưởng.</p>
     *
     * @param id định danh cấu hình cần xóa
     */
    void deleteAuditConfig(Long id);

    /**
     * Tên mọi bảng trong schema Oracle — đổ vào select box khi thêm cấu hình audit mới.
     *
     * <p>⚠️ Đây là TÊN BẢNG, dùng cho trường {@code tableName} (chỉ để hiển thị). Khóa so khớp của
     * listener là {@code entityName} = TÊN CLASS JPA, phải nhập riêng — điền tên bảng vào đó thì
     * audit sẽ không bao giờ chạy mà cũng không báo lỗi gì.</p>
     *
     * @return tên bảng, sắp tăng dần
     */
    List<String> getDatabaseTables();

    /**
     * Bật/tắt công tắc tổng của một cấu hình theo entityName (đảo 'Y' &lt;-&gt; 'N'),
     * ghi DB + đồng bộ Redis qua AuditToggleService.
     *
     * @param id định danh cấu hình
     * @return cấu hình sau khi đổi trạng thái
     */
    AuditConfigDto toggleEnabled(Long id);

    /**
     * Lấy danh sách cấu hình đang bật audit ('Y'), sắp xếp theo entityName tăng dần.
     *
     * @return danh sách cấu hình đang bật
     */
    List<AuditConfigDto> getEnabledConfigs();

    /**
     * Nạp lại toàn bộ Redis SET {@code audit:enabled} từ dữ liệu Oracle hiện tại (refresh cache).
     */
    void refreshEnabledCache();

    /**
     * Bật/tắt audit cho nhiều bản ghi cùng lúc (batch update).
     * 
     * @param ids mảng ID cần bật/tắt
     * @param enabled true = bật (enabled='Y', logInsert/Update/Delete='Y'), false = tắt (enabled='N')
     * @return danh sách cấu hình sau khi cập nhật
     */
    List<AuditConfigDto> bulkUpdate(List<Long> ids, boolean enabled);
}
