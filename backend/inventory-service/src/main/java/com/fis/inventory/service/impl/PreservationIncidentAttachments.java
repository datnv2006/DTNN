package com.fis.inventory.service.impl;

import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.inventory.dto.PreservationIncidentFileDto;
import com.fis.inventory.entity.Document;
import com.fis.inventory.entity.DocumentFile;
import com.fis.inventory.entity.DocumentLink;
import com.fis.inventory.model.response.DocumentRes;
import com.fis.inventory.repository.DocumentFileRepository;
import com.fis.inventory.repository.DocumentLinkRepository;
import com.fis.inventory.repository.DocumentRepository;
import com.fis.inventory.service.DocumentService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * File tài liệu đính kèm của popup "Nhập kết quả xử lý sự cố" (So-bao-quan.md 21/10) — {@code DOCUMENT} gắn vào dòng
 * nhật ký bằng {@code DOCUMENT_LINK} ({@code OBJECT_TYPE='PRESERVATION_LOG'}, {@code LINK_ROLE='INCIDENT'}).
 *
 * <p>Cùng cách làm với tệp đính kèm Quản lý chứng thư: FE upload từng file qua {@code POST /documents/upload} rồi gửi
 * danh sách id; ở đây kiểm id hợp lệ, gắn id mới và gỡ (xóa hẳn) id không còn trong danh sách.</p>
 */
@Component
@RequiredArgsConstructor
class PreservationIncidentAttachments {

    static final String OBJECT_TYPE = "PRESERVATION_LOG";
    static final String LINK_ROLE = "INCIDENT";
    private static final String MSG_INVALID = "preservationBook.validation.log.incident.filesInvalid";

    private final DocumentService documentService;
    private final DocumentRepository documentRepository;
    private final DocumentFileRepository documentFileRepository;
    private final DocumentLinkRepository documentLinkRepository;
    private final MessageHelper messageHelper;

    /**
     * Mỗi id phải là document có thật, đã có file upload xong, và hoặc đã gắn CHÍNH dòng nhật ký này, hoặc chưa gắn đâu
     * cả VÀ do chính người đăng nhập upload — chặn lấy document của màn khác bằng cách đoán id (DOCUMENT_ID tăng tuần tự).
     */
    void validate(Set<Long> ids, Long logId) {
        if (ids.isEmpty()) {
            return;
        }
        String user = CoreUtils.getUsername();
        unscoped(() -> {
            List<Document> documents = documentRepository.findAllById(ids);
            if (documents.size() != ids.size()) {
                throw invalid();
            }
            Set<Long> withFile = documentFileRepository.findByDocumentIdIn(ids).stream()
                    .filter(file -> !ValidationUtils.isNullOrBlank(file.getFilePath()))
                    .map(DocumentFile::getDocumentId)
                    .collect(Collectors.toSet());
            if (!withFile.containsAll(ids)) {
                throw invalid();
            }
            Map<Long, List<DocumentLink>> linksByDocument = documentLinkRepository.findByDocumentIdIn(ids).stream()
                    .collect(Collectors.groupingBy(DocumentLink::getDocumentId));
            for (Document document : documents) {
                List<DocumentLink> links = linksByDocument.getOrDefault(document.getDocumentId(), List.of());
                boolean ownedByLog = !links.isEmpty() && links.stream().allMatch(link ->
                        OBJECT_TYPE.equals(link.getObjectType()) && Objects.equals(link.getObjectId(), logId));
                boolean freshUpload = links.isEmpty() && !ValidationUtils.isNullOrBlank(user)
                        && user.equalsIgnoreCase(document.getCreatedBy());
                if (!ownedByLog && !freshUpload) {
                    throw invalid();
                }
            }
            return null;
        });
    }

    /**
     * Đưa file đính kèm của dòng nhật ký về ĐÚNG danh sách {@code wanted}: gắn id mới, rồi gỡ (xóa hẳn document + file) id
     * không còn trong danh sách. DB được {@code flush} trước khi xóa tệp ở kho lưu trữ để lỗi DB nổ khi tệp còn nguyên.
     */
    void sync(Long logId, Set<Long> wanted) {
        Set<Long> current = currentIds(logId);
        for (Long documentId : wanted) {
            if (!current.contains(documentId)) {
                documentService.linkDocumentToObject(documentId, OBJECT_TYPE, logId, LINK_ROLE);
            }
        }
        documentLinkRepository.flush();
        for (Long documentId : current) {
            if (!wanted.contains(documentId)) {
                documentService.deleteDocument(documentId);
            }
        }
    }

    /** File đính kèm theo ĐÚNG thứ tự gắn (LinkId tăng dần) — thứ tự hàng người dùng thấy trong bảng. */
    List<PreservationIncidentFileDto> load(Long logId) {
        List<Long> order = new ArrayList<>(currentIds(logId));
        if (order.isEmpty()) {
            return new ArrayList<>();
        }
        List<DocumentRes> documents = new ArrayList<>(unscoped(() ->
                documentService.getDocumentsByObject(OBJECT_TYPE, logId, LINK_ROLE)));
        documents.sort(Comparator.comparingInt(document -> {
            int position = order.indexOf(document.getDocumentId());
            return position < 0 ? Integer.MAX_VALUE : position;
        }));
        List<PreservationIncidentFileDto> result = new ArrayList<>();
        for (DocumentRes document : documents) {
            var file = document.getFiles() == null || document.getFiles().isEmpty() ? null : document.getFiles().get(0);
            result.add(PreservationIncidentFileDto.builder()
                    .documentId(document.getDocumentId())
                    .fileId(file == null ? null : file.getFileId())
                    .fileName(file == null ? document.getDocumentName() : file.getFileName())
                    .fileSize(file == null ? null : file.getFileSize())
                    .build());
        }
        return result;
    }

    private Set<Long> currentIds(Long logId) {
        return unscoped(() -> documentLinkRepository
                .findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdAsc(OBJECT_TYPE, logId, LINK_ROLE)
                .stream().map(DocumentLink::getDocumentId).collect(Collectors.toCollection(LinkedHashSet::new)));
    }

    private ValidationException invalid() {
        return new ValidationException(messageHelper.getMessage(MSG_INVALID));
    }

    /** Truy vấn kiểm toàn vẹn / đọc file của chính dòng nhật ký — bỏ enforce phân quyền dữ liệu như màn chứng thư. */
    private static <T> T unscoped(Supplier<T> action) {
        return DataScopeContext.runUnscoped(action);
    }
}
