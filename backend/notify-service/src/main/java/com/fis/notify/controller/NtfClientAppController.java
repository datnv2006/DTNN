package com.fis.notify.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.notify.dto.NtfClientAppDto;
import com.fis.notify.model.request.NtfClientAppFilterRequest;
import com.fis.notify.service.NtfClientAppService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Khai báo ứng dụng nhận thông báo (web / app di động). URL cuối: {@code /notify/api/notify-client-app/**}
 * (gateway {@code StripPrefix=1} + {@code context-path=/api}) — KHÔNG lặp prefix {@code /api}.
 *
 * @since 2026-10-13
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/notify-client-app")
@Tag(name = "NtfClientAppController", description = "Ứng dụng nhận thông báo: kênh, base URL, phân hệ, credential Firebase")
public class NtfClientAppController {

    private final NtfClientAppService service;

    @PostMapping("/search")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<NtfClientAppFilterRequest> request) {
        return ResponseBuilder.ok(service.search(request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(service.getById(id));
    }

    @Operation(summary = "Thêm app",
            description = "credentialJson = NỘI DUNG file service account Firebase (chỉ kênh MOBILE), chỉ ghi: "
                    + "response không bao giờ trả lại, chỉ có fcmProjectId + hasCredential.")
    @PostMapping("/create")
    public ResponseEntity<Object> create(@RequestBody NtfClientAppDto dto) {
        return ResponseBuilder.ok(service.create(dto));
    }

    @Operation(summary = "Sửa app",
            description = "appCode bất biến. credentialJson null = giữ credential cũ; clearCredential=true = xoá.")
    @PutMapping("/update/{id}")
    public ResponseEntity<Object> update(@PathVariable Long id, @RequestBody NtfClientAppDto dto) {
        return ResponseBuilder.ok(service.update(id, dto));
    }

    @Operation(summary = "Ngừng sử dụng app (xoá mềm, STATUS=0)")
    @DeleteMapping("/delete/{id}")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        service.softDelete(id);
        return ResponseBuilder.ok();
    }
}
