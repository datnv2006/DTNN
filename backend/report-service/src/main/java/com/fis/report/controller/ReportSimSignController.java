package com.fis.report.controller;

import com.fis.approval.sim.SimSignCreateRequest;
import com.fis.approval.sim.SimSignSaveRequest;
import com.fis.approval.sim.SimSignService;
import com.fis.approval.sim.SimSignTransactions;
import com.fis.core.http.ResponseBuilder;
import com.fis.report.service.approval.QualityReportSimSignFlow;
import com.fis.report.service.approval.ReportInstanceSimSignFlow;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ký số SIM của bản báo cáo — hợp đồng BE đối tác theo ĐT VGCA §8.1 / §8.2, cho 2 màn: báo cáo thường
 * ({@code /report-instance}) và báo cáo chất lượng ({@code /quality-report}).
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "ReportSimSignController", description = "Ký số SIM bản báo cáo (ĐT §8)")
public class ReportSimSignController {

    private final SimSignService simSignService;
    private final SimSignTransactions simSignTransactions;
    private final ReportInstanceSimSignFlow instanceFlow;
    private final QualityReportSimSignFlow qualityFlow;

    @GetMapping("/report-instance/{id}/sim-sign/document")
    @Operation(summary = "Cấp tài liệu cần ký SIM — báo cáo (ĐT §8.1)")
    public ResponseEntity<Object> instanceDocument(@PathVariable Long id) {
        return ResponseBuilder.ok(simSignService.document(instanceFlow, id));
    }

    @PostMapping("/report-instance/{id}/sim-sign/save")
    @Operation(summary = "Lưu bản báo cáo đã ký SIM, hoàn thành bước ký (ĐT §8.2)")
    public ResponseEntity<Object> instanceSave(@PathVariable Long id, @Valid @RequestBody SimSignSaveRequest request) {
        return ResponseBuilder.ok(simSignService.save(instanceFlow, id, request.maGiaoDich()));
    }

    @GetMapping("/quality-report/{id}/sim-sign/document")
    @Operation(summary = "Cấp tài liệu cần ký SIM — báo cáo chất lượng (ĐT §8.1)")
    public ResponseEntity<Object> qualityDocument(@PathVariable Long id) {
        return ResponseBuilder.ok(simSignService.document(qualityFlow, id));
    }

    @PostMapping("/quality-report/{id}/sim-sign/save")
    @Operation(summary = "Lưu báo cáo chất lượng đã ký SIM, hoàn thành bước ký (ĐT §8.2)")
    public ResponseEntity<Object> qualitySave(@PathVariable Long id, @Valid @RequestBody SimSignSaveRequest request) {
        return ResponseBuilder.ok(simSignService.save(qualityFlow, id, request.maGiaoDich()));
    }

    @PostMapping("/report-instance/{id}/sim-sign/transactions")
    @Operation(summary = "Tạo giao dịch ký SIM — báo cáo (ĐT §7.4)",
            description = "Body {page, rect[4], templateId} + header Idempotency-Key (bắt buộc), X-Sim-Pin (khi PIN nhập trên web). "
                    + "BE tự lấy PDF từ hồ sơ; trả nguyên status + body của sign-service.")
    public ResponseEntity<byte[]> instanceCreateTransaction(@PathVariable("id") Long id, @RequestBody SimSignCreateRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-Sim-Pin", required = false) String pin) {
        return simSignTransactions.create(instanceFlow, id, request, idempotencyKey, pin).toResponse();
    }

    @PostMapping("/quality-report/{id}/sim-sign/transactions")
    @Operation(summary = "Tạo giao dịch ký SIM — báo cáo chất lượng (ĐT §7.4)",
            description = "Body {page, rect[4], templateId} + header Idempotency-Key (bắt buộc), X-Sim-Pin (khi PIN nhập trên web). "
                    + "BE tự lấy PDF từ hồ sơ; trả nguyên status + body của sign-service.")
    public ResponseEntity<byte[]> qualityCreateTransaction(@PathVariable("id") Long id, @RequestBody SimSignCreateRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-Sim-Pin", required = false) String pin) {
        return simSignTransactions.create(qualityFlow, id, request, idempotencyKey, pin).toResponse();
    }
}
