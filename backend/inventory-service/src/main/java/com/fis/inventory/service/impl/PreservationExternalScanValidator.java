package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.entity.Document;
import com.fis.inventory.repository.DocumentFileRepository;
import com.fis.inventory.repository.DocumentLinkRepository;
import com.fis.inventory.repository.DocumentRepository;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/**
 * File scan gửi kèm "Gửi duyệt bên ngoài" phải dùng được — cùng luật {@code requireUsableForExternalApproval} của
 * config-engine: tồn tại + do CHÍNH người gửi tải lên + có tệp + chưa gắn hồ sơ khác. Không kiểm thì id tài liệu bất kỳ
 * (của phân hệ khác) gắn được vào sổ rồi tải qua {@code GET /preservation-book/{id}/render}.
 */
@Component
@RequiredArgsConstructor
public class PreservationExternalScanValidator {

    private final DocumentRepository documentRepository;
    private final DocumentFileRepository documentFileRepository;
    private final DocumentLinkRepository documentLinkRepository;
    private final MessageHelper messageHelper;

    public void requireUsable(Long bookId, List<Long> documentIds) {
        String username = CoreUtils.getUsername();
        for (Long documentId : documentIds) {
            Document document = documentId == null ? null : documentRepository.findById(documentId).orElse(null);
            // Không có, hoặc của người khác: báo như không có để không lộ tài liệu người khác tồn tại.
            if (document == null || username == null || !username.equals(document.getCreatedBy())) {
                throw invalid();
            }
            boolean hasFile = documentFileRepository.findByDocumentId(documentId).stream()
                    .anyMatch(f -> f.getFilePath() != null && !f.getFilePath().isBlank());
            boolean linkedElsewhere = documentLinkRepository.findByDocumentIdIn(List.of(documentId)).stream()
                    .anyMatch(link -> !(PreservationApprovalAdapter.OWNER_TABLE.equals(link.getObjectType())
                            && Objects.equals(link.getObjectId(), bookId)));
            if (!hasFile || linkedElsewhere) {
                throw invalid();
            }
        }
    }

    private ValidationException invalid() {
        return new ValidationException(messageHelper.getMessage("preservationBook.validation.submit.externalFileInvalid"));
    }
}
