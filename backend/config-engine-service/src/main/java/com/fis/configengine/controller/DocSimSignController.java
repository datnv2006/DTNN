package com.fis.configengine.controller;

import com.fis.approval.sim.SimSignCreateRequest;
import com.fis.approval.sim.SimSignSaveRequest;
import com.fis.approval.sim.SimSignService;
import com.fis.approval.sim.SimSignTransactions;
import com.fis.configengine.service.approval.DocSimSignFlow;
import com.fis.core.http.ResponseBuilder;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Ký số SIM của chứng từ động — hợp đồng BE đối tác theo ĐT VGCA §8.1 / §8.2. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/business-minutes")
@Tag(name = "DocSimSignController", description = "Ký số SIM chứng từ động (ĐT §8)")
public class DocSimSignController {

    private final SimSignService simSignService;
    private final SimSignTransactions simSignTransactions;
    private final DocSimSignFlow flow;

    @GetMapping("/{id}/sim-sign/document")
    @Operation(summary = "Cấp tài liệu cần ký SIM (ĐT §8.1)",
            description = "PDF base64 + khung chữ ký đề xuất + sourceRef. 403 sai người ký, 409 chứng từ không ở trạng thái ký được.")
    public ResponseEntity<Object> document(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(simSignService.document(flow, id));
    }

    @PostMapping("/{id}/sim-sign/save")
    @Operation(summary = "Lưu bản đã ký SIM và hoàn thành bước ký (ĐT §8.2)",
            description = "Body {\"maGiaoDich\": \"<transactionId>\"}; BE tự lấy PDF đã ký từ sign-service, không nhận PDF từ trình duyệt.")
    public ResponseEntity<Object> save(@PathVariable("id") Long id, @Valid @RequestBody SimSignSaveRequest request) {
        return ResponseBuilder.ok(simSignService.save(flow, id, request.maGiaoDich()));
    }

    @PostMapping("/{id}/sim-sign/transactions")
    @Operation(summary = "Tạo giao dịch ký SIM (ĐT §7.4) — BE gửi PDF của hồ sơ",
            description = "Body {page, rect[4], templateId} + header Idempotency-Key (bắt buộc), X-Sim-Pin (khi PIN nhập trên web). "
                    + "BE tự lấy PDF từ hồ sơ; trả nguyên status + body của sign-service.")
    public ResponseEntity<byte[]> createTransaction(@PathVariable("id") Long id, @RequestBody SimSignCreateRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-Sim-Pin", required = false) String pin) {
        return simSignTransactions.create(flow, id, request, idempotencyKey, pin).toResponse();
    }
}
