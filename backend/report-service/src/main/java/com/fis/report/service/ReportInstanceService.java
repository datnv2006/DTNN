package com.fis.report.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import com.fis.report.dto.ReportInstanceDto;
import com.fis.report.entity.ReportInstance;
import com.fis.report.model.ExportFormat;
import com.fis.report.service.execution.ReportExecutionService;
import com.fis.report.model.request.ReportInstanceFilterRequest;

import java.util.List;
import java.util.Map;

/** Nghiệp vụ "bản báo cáo đã lập" — lập, xem, gửi duyệt, ký, từ chối, tải file. */
public interface ReportInstanceService extends BaseService<ReportInstance, Long> {

    PageableResponse<ReportInstanceDto> search(SearchRequest<ReportInstanceFilterRequest> request);

    ReportInstanceDto getDetail(Long id);

    /** Lập bản nháp: chạy báo cáo với tham số đã chọn, xuất PDF v0, lưu lại. */
    ReportInstanceDto create(Long reportConfigId, Long orgId, String orgName, Map<String, Object> params);

    /** Sinh lại file bản nháp. Ném lỗi nếu bản đã rời trạng thái nháp. */
    ReportInstanceDto regenerate(Long id);

    void delete(Long id);

    ReportInstanceDto submit(Long id);

    ReportInstanceDto approve(Long id, String pin);

    ReportInstanceDto reject(Long id, String reason);

    /** Hủy bản Đã duyệt (báo cáo bật {@code reportView.cancel}): người có vai ký ở đơn vị cha trực tiếp, lý do bắt buộc. */
    ReportInstanceDto cancel(Long id, String reason);

    void claim(Long id);

    /** Nội dung file: {@code variant} = {@code unsigned} hoặc {@code current}. */
    byte[] file(Long id, String variant);

    /** Xuất lại từ snapshot của bản đã lập; không kiểm trùng hoặc sinh số mới. */
    ReportExecutionService.ExportResult exportSnapshot(Long id, ExportFormat format);

    /**
     * Đơn vị {@code orgId} phải là đơn vị của người gọi (claim {@code warehouseId}) hoặc nằm trong cây con của nó; ngoài
     * phạm vi thì E-06. Người gọi tự quyết định báo cáo có bật {@code reportView.scopeCheck} hay không.
     */
    void requireOrgInScope(Long orgId);

    /** Định nghĩa cột động của lưới, suy từ tham số có {@code LIST_COL_ORDER}. */
    List<Map<String, Object>> listColumns(Long reportConfigId);
}
