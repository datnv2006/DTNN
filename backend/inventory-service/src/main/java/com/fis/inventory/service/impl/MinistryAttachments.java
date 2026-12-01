package com.fis.inventory.service.impl;

import com.fis.common.model.response.FieldErrorDetail;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.dto.MinistryFileDto;
import com.fis.inventory.entity.Document;
import com.fis.inventory.entity.DocumentFile;
import com.fis.inventory.entity.DocumentLink;
import com.fis.inventory.model.request.MinistryFileRequest;
import com.fis.inventory.model.response.MinistryValidationException;
import com.fis.inventory.repository.DocumentFileRepository;
import com.fis.inventory.repository.DocumentLinkRepository;
import com.fis.inventory.repository.DocumentRepository;
import com.fis.inventory.service.DocumentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * File đính kèm của bản ghi Nhập/Xuất Bộ/Ngành: DOCUMENT gắn bằng DOCUMENT_LINK (OBJECT_TYPE theo chiều, LINK_ROLE
 * ATTACHMENT). Cột Nội dung của bảng File đính kèm lưu ở DOCUMENT.DESCRIPTION.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class MinistryAttachments {

    static final String LINK_ROLE = "ATTACHMENT";
    static final String FIELD = "files";
    private static final String INVALID_KEY = "ministry.attachment.invalid";
    /** DOCUMENT.DESCRIPTION dài tối đa 500 ký tự. */
    static final int CONTENT_MAX = 500;
    /** Dung lượng tối đa mỗi tệp (quy-tac-chung.md); /documents/upload cho tới 100MB nên phải chặn ở đây. */
    static final long MAX_BYTES = 20L * 1024 * 1024;
    private static final Set<String> ALLOWED_EXT = Set.of("pdf", "doc", "docx", "xls", "xlsx", "png", "jpg", "jpeg");

    private final DocumentService documentService;
    private final DocumentRepository documentRepository;
    private final DocumentFileRepository documentFileRepository;
    private final DocumentLinkRepository documentLinkRepository;
    private final MessageHelper messageHelper;
    private final PlatformTransactionManager transactionManager;

    /**
     * Kiểm tra tập file của request và trả documentId → Nội dung theo đúng thứ tự gửi. Mỗi document phải có file đúng loại,
     * không quá 20MB, và hoặc đã gắn chính bản ghi này ({@code ownerId}), hoặc chưa gắn và do người dùng hiện tại upload.
     */
    Map<Long, String> validate(List<MinistryFileRequest> files, MinistryDirection direction, Long ownerId) {
        Map<Long, String> wanted = new LinkedHashMap<>();
        if (files == null || files.isEmpty()) {
            return wanted;
        }
        for (MinistryFileRequest f : files) {
            if (f == null || f.getDocumentId() == null) {
                throw invalid(INVALID_KEY);
            }
            String content = f.getContent() == null || f.getContent().isBlank() ? null : f.getContent().trim();
            if (content != null && content.length() > CONTENT_MAX) {
                throw invalid("ministry.attachment.content.tooLong", String.valueOf(CONTENT_MAX));
            }
            wanted.putIfAbsent(f.getDocumentId(), content);
        }
        Set<Long> ids = wanted.keySet();
        List<Document> documents = documentRepository.findAllById(ids);
        if (documents.size() != ids.size()) {
            throw invalid(INVALID_KEY);
        }
        List<DocumentFile> stored = documentFileRepository.findByDocumentIdIn(ids);
        Set<Long> withFile = stored.stream().filter(f -> !ValidationUtils.isNullOrBlank(f.getFilePath()))
                .map(DocumentFile::getDocumentId).collect(Collectors.toSet());
        if (!withFile.containsAll(ids)) {
            throw invalid(INVALID_KEY);
        }
        stored.forEach(this::checkFile);
        checkOwnership(documents, direction, ownerId);
        return wanted;
    }

    /** Đưa tập file của bản ghi về đúng {@code wanted} (kèm Nội dung); file bị gỡ bị xóa hẳn. */
    void sync(MinistryDirection direction, Long ownerId, Map<Long, String> wanted) {
        Set<Long> current = currentIds(direction, ownerId);
        wanted.keySet().stream().filter(id -> !current.contains(id))
                .forEach(id -> documentService.linkDocumentToObject(id, direction.attachmentType, ownerId, LINK_ROLE));
        documentLinkRepository.flush();
        updateContent(wanted);
        scheduleDelete(direction, ownerId, current.stream().filter(id -> !wanted.containsKey(id)).toList());
    }

    /** Xóa cứng mọi file của bản ghi (kèm link, tệp trên kho lưu trữ) — gọi khi xóa bản ghi. */
    void deleteAll(MinistryDirection direction, Long ownerId) {
        scheduleDelete(direction, ownerId, currentIds(direction, ownerId));
    }

    /**
     * Gỡ link của ĐÚNG bản ghi này ngay trong giao dịch, còn xóa hẳn document + tệp MinIO chỉ chạy SAU KHI COMMIT (giao dịch mới): xóa tệp
     * trước commit thì rollback sẽ mất tệp mà bản ghi vẫn trỏ tới. Lỗi dọn dẹp chỉ log (document mồ côi, không link).
     */
    private void scheduleDelete(MinistryDirection direction, Long ownerId, Collection<Long> documentIds) {
        if (documentIds.isEmpty()) {
            return;
        }
        List<Long> ids = List.copyOf(documentIds);
        ids.forEach(id -> documentLinkRepository.deleteByDocumentIdAndObjectTypeAndObjectId(id, direction.attachmentType, ownerId));
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            purge(ids);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                purge(ids);
            }
        });
    }

    private void purge(List<Long> ids) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        for (Long id : ids) {
            try {
                template.executeWithoutResult(status -> {
                    // Document còn link của bản ghi khác thì giữ nguyên.
                    if (documentLinkRepository.findByDocumentIdIn(List.of(id)).isEmpty()) {
                        documentService.deleteDocument(id);
                    }
                });
            } catch (RuntimeException e) {
                log.error("Không dọn được tài liệu {} sau khi bản ghi đã đổi", id, e);
            }
        }
    }

    /** Các dòng File đính kèm của bản ghi theo thứ tự thêm, kèm Nội dung. */
    List<MinistryFileDto> load(MinistryDirection direction, Long ownerId) {
        Set<Long> ids = currentIds(direction, ownerId);
        if (ids.isEmpty()) {
            return new ArrayList<>();
        }
        Map<Long, Document> documents = documentRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Document::getDocumentId, Function.identity()));
        Map<Long, DocumentFile> firstFile = new LinkedHashMap<>();
        documentFileRepository.findByDocumentIdIn(ids).forEach(f -> firstFile.putIfAbsent(f.getDocumentId(), f));
        List<MinistryFileDto> out = new ArrayList<>();
        for (Long id : ids) {
            Document doc = documents.get(id);
            DocumentFile file = firstFile.get(id);
            if (doc == null) {
                continue;
            }
            out.add(MinistryFileDto.builder().documentId(id).content(doc.getDescription())
                    .fileId(file == null ? null : file.getFileId())
                    .fileName(file == null ? doc.getDocumentName() : file.getFileName())
                    .fileSize(file == null ? null : file.getFileSize()).build());
        }
        return out;
    }

    private Set<Long> currentIds(MinistryDirection direction, Long ownerId) {
        return documentLinkRepository
                .findByObjectTypeAndObjectIdAndLinkRoleOrderByLinkIdAsc(direction.attachmentType, ownerId, LINK_ROLE)
                .stream().map(DocumentLink::getDocumentId).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private void updateContent(Map<Long, String> wanted) {
        if (wanted.isEmpty()) {
            return;
        }
        for (Document doc : documentRepository.findAllById(wanted.keySet())) {
            String content = wanted.get(doc.getDocumentId());
            if (!Objects.equals(content, doc.getDescription())) {
                doc.setDescription(content);
                documentRepository.save(doc);
            }
        }
    }

    private void checkOwnership(List<Document> documents, MinistryDirection direction, Long ownerId) {
        Set<Long> ids = documents.stream().map(Document::getDocumentId).collect(Collectors.toSet());
        Map<Long, List<DocumentLink>> links = documentLinkRepository.findByDocumentIdIn(ids).stream()
                .collect(Collectors.groupingBy(DocumentLink::getDocumentId));
        String user = CoreUtils.getUsername();
        for (Document d : documents) {
            List<DocumentLink> own = links.getOrDefault(d.getDocumentId(), List.of());
            boolean owned = !own.isEmpty() && own.stream().allMatch(l ->
                    direction.attachmentType.equals(l.getObjectType()) && Objects.equals(l.getObjectId(), ownerId));
            boolean fresh = own.isEmpty() && !ValidationUtils.isNullOrBlank(user)
                    && user.equalsIgnoreCase(d.getCreatedBy());
            if (!owned && !fresh) {
                throw invalid(INVALID_KEY);
            }
        }
    }

    private void checkFile(DocumentFile file) {
        String name = file.getFileName() == null ? "" : file.getFileName().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        if (dot < 0 || !ALLOWED_EXT.contains(name.substring(dot + 1))) {
            throw invalid("ministry.attachment.extension");
        }
        if (file.getFileSize() != null && file.getFileSize() > MAX_BYTES) {
            throw invalid("ministry.attachment.tooLarge", file.getFileName(), String.valueOf(MAX_BYTES / (1024 * 1024)));
        }
    }

    private MinistryValidationException invalid(String messageKey, Object... params) {
        return new MinistryValidationException(List.of(FieldErrorDetail.builder().field(FIELD).code("INVALID")
                .message(messageHelper.getMessage(messageKey, params)).build()));
    }
}
