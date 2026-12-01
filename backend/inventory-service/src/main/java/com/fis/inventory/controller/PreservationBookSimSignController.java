package com.fis.inventory.controller;

import com.fis.approval.sim.SimSignCreateRequest;
import com.fis.approval.sim.SimSignSaveRequest;
import com.fis.approval.sim.SimSignService;
import com.fis.approval.sim.SimSignTransactions;
import com.fis.core.http.ResponseBuilder;
import com.fis.inventory.service.impl.PreservationBookSimSignFlow;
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

/** Ký số SIM của Sổ theo dõi bảo quản — hợp đồng BE đối tác theo ĐT VGCA §8.1 / §8.2. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/preservation-book")
@Tag(name = "PreservationBookSimSignController", description = "Ký số SIM sổ theo dõi bảo quản (ĐT §8)")
public class PreservationBookSimSignController {

    private final SimSignService simSignService;
    private final SimSignTransactions simSignTransactions;
    private final PreservationBookSimSignFlow flow;

    @GetMapping("/{id}/sim-sign/document")
    @Operation(summary = "Cấp tài liệu cần ký SIM (ĐT §8.1)")
    public ResponseEntity<Object> document(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(simSignService.document(flow, id));
    }

    @PostMapping("/{id}/sim-sign/save")
    @Operation(summary = "Lưu sổ đã ký SIM, hoàn thành bước ký (ĐT §8.2)")
    public ResponseEntity<Object> save(@PathVariable("id") Long id, @Valid @RequestBody SimSignSaveRequest request) {
        return ResponseBuilder.ok(simSignService.save(flow, id, request.maGiaoDich()));
    }

    @PostMapping("/{id}/sim-sign/transactions")
    @Operation(summary = "Tạo giao dịch ký SIM (ĐT §7.4) — BE gửi PDF của sổ",
            description = "Body {page, rect[4], templateId} + header Idempotency-Key (bắt buộc), X-Sim-Pin (khi PIN nhập trên web). "
                    + "BE tự lấy PDF từ hồ sơ; trả nguyên status + body của sign-service.")
    public ResponseEntity<byte[]> createTransaction(@PathVariable("id") Long id, @RequestBody SimSignCreateRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-Sim-Pin", required = false) String pin) {
        return simSignTransactions.create(flow, id, request, idempotencyKey, pin).toResponse();
    }
}
