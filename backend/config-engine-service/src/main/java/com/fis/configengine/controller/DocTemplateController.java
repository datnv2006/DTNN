package com.fis.configengine.controller;

import com.fis.configengine.model.request.DocTemplateScanRequest;
import com.fis.configengine.service.DocTemplatePlaceholderScanner;
import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import com.fis.file.service.FileStorageManager;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;

/**
 * Hỗ trợ màn Hệ thống › Cấu hình chứng từ, tab Mẫu in.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/doc-templates")
@Tag(name = "DocTemplateController", description = "Tiện ích tệp mẫu in của chứng từ")
public class DocTemplateController {

    private final FileStorageManager fileStorageManager;
    private final DocTemplatePlaceholderScanner scanner;
    private final MessageHelper messageHelper;

    @PostMapping("/placeholders")
    @Operation(summary = "Quét các placeholder ${...} trong tệp mẫu .docx trên MinIO")
    public ResponseEntity<Object> scanPlaceholders(@RequestBody DocTemplateScanRequest request) {
        String path = request == null || request.getTemplatePath() == null ? "" : request.getTemplatePath().trim();
        if (path.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("docTemplate.scan.path.required"));
        }
        if (!path.toLowerCase(Locale.ROOT).endsWith(".docx")) {
            throw new ValidationException(messageHelper.getMessage("docTemplate.scan.notDocx", path));
        }

        byte[] content = fileStorageManager.getDefault().get(null, path);
        if (content == null) {
            throw new ValidationException(messageHelper.getMessage("docTemplate.scan.missing", path));
        }

        List<String> placeholders;
        try {
            placeholders = scanner.scan(content);
        } catch (IllegalArgumentException e) {
            log.warn("Không đọc được mẫu in {}: {}", path, e.getMessage());
            throw new ValidationException(messageHelper.getMessage("docTemplate.scan.unreadable", path));
        }
        return ResponseBuilder.ok(placeholders);
    }
}
