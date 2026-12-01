package com.fis.report.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.report.dto.ReportInstanceDto;
import com.fis.report.model.request.ReportInstanceFilterRequest;
import com.fis.report.service.ReportInstanceService;
import com.fis.report.service.FunctionPermissionService;
import com.fis.report.model.ExportFormat;
import jakarta.validation.ValidationException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.ContentDisposition;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Bản báo cáo đã lập: lưới danh sách, lập mới, gửi duyệt, ký, từ chối, xem file.
 *
 * <p>Một controller phục vụ <b>mọi</b> loại báo cáo — cột động của lưới lấy từ
 * {@code GET /list-columns/{reportConfigId}}, không viết riêng cho từng biểu mẫu.</p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/report-instance")
@Tag(name = "ReportInstanceController", description = "Bản báo cáo đã lập + luồng duyệt/ký số")
public class ReportInstanceController {

    private final ReportInstanceService service;
    private final FunctionPermissionService permissionService;

    @PostMapping("/search")
    @Operation(summary = "Danh sách bản báo cáo đã lập của một định nghĩa báo cáo")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<ReportInstanceFilterRequest> request) {
        return ResponseBuilder.ok(service.search(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết bản báo cáo, kèm chuỗi bước ký")
    public ResponseEntity<Object> detail(@PathVariable Long id) {
        return ResponseBuilder.ok(service.getDetail(id));
    }

    @GetMapping("/list-columns/{reportConfigId}")
    @Operation(summary = "Cột động của lưới, suy từ tham số có LIST_COL_ORDER")
    public ResponseEntity<Object> listColumns(@PathVariable Long reportConfigId) {
        return ResponseBuilder.ok(service.listColumns(reportConfigId));
    }

    /** Body: {@code {reportConfigId, orgId, orgName, params:{...}}}. */
    @PostMapping("/create")
    @Operation(summary = "Lập bản báo cáo (nháp) + xuất PDF chưa ký")
    @SuppressWarnings("unchecked")
    public ResponseEntity<Object> create(@RequestBody Map<String, Object> body) {
        Long configId = toLong(body.get("reportConfigId"));
        Long orgId = toLong(body.get("orgId"));
        String orgName = body.get("orgName") == null ? null : String.valueOf(body.get("orgName"));
        Map<String, Object> params = (Map<String, Object>) body.getOrDefault("params", Map.of());
        return ResponseBuilder.ok(service.create(configId, orgId, orgName, params));
    }

    @PostMapping("/{id}/regenerate")
    @Operation(summary = "Sinh lại file bản nháp (cấm sau khi đã ký)")
    public ResponseEntity<Object> regenerate(@PathVariable Long id) {
        return ResponseBuilder.ok(service.regenerate(id));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa bản nháp")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseBuilder.ok();
    }

    @PostMapping("/{id}/submit")
    @Operation(summary = "Gửi duyệt — sinh mã, đóng băng file, khởi tạo chuỗi ký")
    public ResponseEntity<Object> submit(@PathVariable Long id) {
        return ResponseBuilder.ok(service.submit(id));
    }

    @PostMapping("/{id}/claim")
    @Operation(summary = "Nhận việc (khi bước giao cho một nhóm ứng viên)")
    public ResponseEntity<Object> claim(@PathVariable Long id) {
        service.claim(id);
        return ResponseBuilder.ok();
    }

    /** Body tuỳ chọn: {@code {pin}} — chỉ dùng khi cài đặt ký số thật cần mã PIN. */
    @PostMapping("/{id}/approve")
    @Operation(summary = "Ký + duyệt bước hiện tại")
    public ResponseEntity<Object> approve(@PathVariable Long id,
                                          @RequestBody(required = false) Map<String, Object> body) {
        Object pin = body == null ? null : body.get("pin");
        return ResponseBuilder.ok(service.approve(id, pin == null ? null : String.valueOf(pin)));
    }

    /** Body: {@code {reason}} — bắt buộc. */
    @PostMapping("/{id}/reject")
    @Operation(summary = "Từ chối bước hiện tại")
    public ResponseEntity<Object> reject(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Object reason = body == null ? null : body.get("reason");
        return ResponseBuilder.ok(service.reject(id, reason == null ? null : String.valueOf(reason)));
    }

    /** Body: {@code {reason}} — bắt buộc, tối đa 500 ký tự. */
    @PostMapping("/{id}/cancel")
    @Operation(summary = "Hủy bản Đã duyệt (cấp trên trực tiếp có vai ký)")
    public ResponseEntity<Object> cancel(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        Object reason = body == null ? null : body.get("reason");
        return ResponseBuilder.ok(service.cancel(id, reason == null ? null : String.valueOf(reason)));
    }

    @GetMapping("/{id}/file")
    @Operation(summary = "Xem file: variant=unsigned (chưa ký) hoặc current (hiện hành)")
    public ResponseEntity<byte[]> file(@PathVariable Long id,
                                       @RequestParam(defaultValue = "current") String variant) {
        ReportInstanceDto dto = service.getDetail(id);
        byte[] content = service.file(id, variant);
        String name = (dto.getReportCode() == null ? "bao-cao-" + id : dto.getReportCode()) + ".pdf";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + name + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(content);
    }

    private static Long toLong(Object v) {
        return v == null ? null : Long.valueOf(String.valueOf(v));
    }

    @GetMapping("/{id}/export/{format}")
    @Operation(summary = "Xuất bản đã lập từ dữ liệu snapshot, giữ nguyên số báo cáo")
    public ResponseEntity<byte[]> exportSnapshot(@PathVariable Long id,@PathVariable String format) {
        ReportInstanceDto dto=service.getDetail(id);
        permissionService.require(dto.getReportConfigCode());
        ExportFormat resolved=ExportFormat.fromString(format);
        if(resolved==null)throw new ValidationException("Định dạng xuất không hợp lệ.");
        var result=service.exportSnapshot(id,resolved);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(result.mimeType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(result.fileName(),StandardCharsets.UTF_8).build().toString())
                .body(result.content());
    }
}
