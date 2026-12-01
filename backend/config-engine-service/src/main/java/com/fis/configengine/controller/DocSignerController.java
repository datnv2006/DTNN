package com.fis.configengine.controller;

import com.fis.configengine.service.approval.DocSignerPlanService;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Popup Gửi duyệt "chọn người ký" (hanx 12/10). Tách khỏi {@link DocHeaderController}: FE lưu người ký ở đây rồi mới
 * gọi {@code PUT /business-minutes/{id}/submit} như cũ.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/business-minutes")
@Tag(name = "DocSignerController", description = "Chọn người ký trước khi gửi duyệt chứng từ")
public class DocSignerController {

    private final DocSignerPlanService docSignerPlanService;

    @GetMapping("/{id}/signer-plan")
    @Operation(summary = "Các bước ký + người ký mặc định/đã chọn + danh sách người chọn được",
            description = "Chứng từ Dự thảo/Từ chối; Chờ duyệt chỉ để đọc các chân ký (popup Phê duyệt — Ký số). Danh sách chọn = cán bộ có quyền Tác động ở kho của chứng từ "
                    + "hoặc kho cấp trên tới Cục, không lọc vai.")
    public ResponseEntity<Object> signerPlan(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(docSignerPlanService.plan(id));
    }

    @GetMapping("/{id}/submit-channel")
    @Operation(summary = "Gửi duyệt đi đường nào: extSignEndpoint có giá trị = gửi thẳng sang QLVB ký")
    public ResponseEntity<Object> submitChannel(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(docSignerPlanService.submitChannel(id));
    }

    @PutMapping("/{id}/signers")
    @Operation(summary = "Lưu người ký thay theo bước (stepKey -> username)",
            description = "Bước bỏ trống hoặc chọn trùng người mặc định = bỏ chọn. Trả lại kế hoạch ký sau khi lưu.")
    public ResponseEntity<Object> saveSigners(@PathVariable("id") Long id,
                                              @RequestBody(required = false) Map<String, String> signers) {
        return ResponseBuilder.ok(docSignerPlanService.save(id, signers));
    }
}
