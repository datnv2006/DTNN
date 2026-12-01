package com.fis.configengine.controller;

import com.fis.configengine.service.approval.DocExtSignCallbackService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Điểm QLVB gọi lại trả kết quả ký (hanx 12/10). KHÔNG đi qua Keycloak — mở ở {@code backend.security.whitelist}; xác
 * thực bằng HMAC header {@value DocExtSignCallbackService#SIGNATURE_HEADER} (xem {@link DocExtSignCallbackService}).
 * Nhận thân request thô (String) để tính HMAC đúng từng byte bên kia đã ký.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/qlvb")
@Tag(name = "DocExtSignCallbackController", description = "QLVB gọi lại trả kết quả ký chứng từ")
public class DocExtSignCallbackController {

    private final DocExtSignCallbackService callbackService;

    @PostMapping(value = "/callback", consumes = "application/json")
    @Operation(summary = "QLVB trả kết quả ký (APPROVED kèm file đã ký / REJECTED kèm lý do)")
    public ResponseEntity<Object> callback(@RequestBody String body,
                                           @RequestHeader(value = DocExtSignCallbackService.SIGNATURE_HEADER,
                                                   required = false) String signature) {
        return ResponseEntity.ok(Map.of("approvalStatus", callbackService.handle(body, signature)));
    }
}
