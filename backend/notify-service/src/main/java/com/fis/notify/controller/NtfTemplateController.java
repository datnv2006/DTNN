package com.fis.notify.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.notify.dto.NtfTemplateDto;
import com.fis.notify.model.request.NtfTemplateFilterRequest;
import com.fis.notify.model.request.TemplatePreviewRequest;
import com.fis.notify.service.NtfTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Cấu hình template thông báo. URL cuối: {@code /notify/api/notify-template/**}
 * (gateway {@code StripPrefix=1} + {@code context-path=/api}) — KHÔNG lặp prefix {@code /api}.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/notify-template")
@Tag(name = "NtfTemplateController", description = "Cấu hình template thông báo theo đơn vị × phân hệ × kênh × sự kiện")
public class NtfTemplateController {

    private final NtfTemplateService ntfTemplateService;

    @PostMapping("/search")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<NtfTemplateFilterRequest> request) {
        return ResponseBuilder.ok(ntfTemplateService.search(request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(ntfTemplateService.getById(id));
    }

    @PostMapping("/create")
    public ResponseEntity<Object> create(@RequestBody NtfTemplateDto dto) {
        return ResponseBuilder.ok(ntfTemplateService.create(dto));
    }

    @PutMapping("/update/{id}")
    public ResponseEntity<Object> update(@PathVariable Long id, @RequestBody NtfTemplateDto dto) {
        return ResponseBuilder.ok(ntfTemplateService.update(id, dto));
    }

    @DeleteMapping("/delete/{id}")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        ntfTemplateService.softDelete(id);
        return ResponseBuilder.ok();
    }

    @Operation(summary = "Xem trước nội dung template",
            description = "Render title/body bằng FreeMarker. Sai cú pháp KHÔNG trả lỗi HTTP — "
                    + "lỗi nằm ở field `error` của response, vì người dùng đang gõ dở là chuyện thường.")
    @PostMapping("/preview")
    public ResponseEntity<Object> preview(@RequestBody TemplatePreviewRequest request) {
        return ResponseBuilder.ok(ntfTemplateService.preview(request));
    }

    @Operation(summary = "Tra template hiệu lực theo 4 khoá",
            description = "Engine gửi dùng nội bộ; mở ra ngoài để đối soát cấu hình. Trả rỗng nếu chưa cấu hình.")
    @GetMapping("/resolve")
    public ResponseEntity<Object> resolve(@RequestParam String orgUnitCode,
                                          @RequestParam String moduleCode,
                                          @RequestParam String channelCode,
                                          @RequestParam String eventCode) {
        return ResponseBuilder.ok(ntfTemplateService.resolve(orgUnitCode, moduleCode, channelCode, eventCode));
    }
}
