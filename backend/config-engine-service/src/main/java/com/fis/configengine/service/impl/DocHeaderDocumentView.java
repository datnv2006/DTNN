package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocRenderedFileDto;
import com.fis.configengine.dto.DocViewDocumentDto;
import com.fis.configengine.service.DocTemplateRenderService;
import com.fis.core.helper.MessageHelper;
import com.fis.file.util.ContentTypeUtils;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Base64;

/** Văn bản xem (PDF dựng từ mẫu in) gắn vào chi tiết biên bản — tách khỏi {@link DocHeaderServiceImpl}. */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocHeaderDocumentView {

    private final DocTemplateRenderService docTemplateRenderService;
    private final MessageHelper messageHelper;

    /**
     * Gán văn bản đã sinh từ mẫu in vào chi tiết, luôn là PDF để popup "Xem văn bản" nhúng được trên
     * mọi trình duyệt. Văn bản chỉ là phần phụ của màn chi tiết: loại chứng từ chưa cấu hình mẫu hay
     * dịch vụ chuyển PDF lỗi thì người dùng vẫn phải xem/sửa được biên bản, nên lỗi ở đây ghi vào
     * {@code documentError} thay vì làm hỏng cả response.
     */
    void attach(DocHeaderDto dto) {
        try {
            DocRenderedFileDto file = docTemplateRenderService.generateForView(dto.getDocHeaderId());
            dto.setDocument(DocViewDocumentDto.builder()
                    .fileName(file.getFileName())
                    .contentType(ContentTypeUtils.detect(file.getContent(), file.getFileName()))
                    .base64Content(Base64.getEncoder().encodeToString(file.getContent()))
                    .build());
        } catch (ValidationException e) {
            log.warn("Không sinh được văn bản xem: docHeaderId={}, lý do={}", dto.getDocHeaderId(), e.getMessage());
            dto.setDocumentError(e.getMessage());
        } catch (RuntimeException e) {
            log.error("Lỗi sinh văn bản xem: docHeaderId={}", dto.getDocHeaderId(), e);
            dto.setDocumentError(messageHelper.getMessage("docRender.render.failed"));
        }
    }
}
