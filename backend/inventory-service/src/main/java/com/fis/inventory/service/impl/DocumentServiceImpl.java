package com.fis.inventory.service.impl;

import com.fis.inventory.model.response.DocumentFileRes;
import com.fis.inventory.model.request.DocumentReq;
import com.fis.inventory.model.response.DocumentRes;
import com.fis.inventory.model.response.FileDownloadDto;
import com.fis.inventory.entity.Document;
import com.fis.inventory.entity.DocumentFile;
import com.fis.inventory.entity.DocumentLink;
import com.fis.inventory.repository.DocumentFileRepository;
import com.fis.inventory.repository.DocumentLinkRepository;
import com.fis.inventory.repository.DocumentRepository;
import com.fis.inventory.service.DocumentService;
import com.fis.common.util.ValidationUtils;
import com.fis.core.exception.NotFoundException;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import com.fis.inventory.model.request.DocumentFilterRequest;
import com.fis.inventory.specification.DocumentSpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.util.JpaOrderUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.CollectionUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Implementation của DocumentService
 * 
 * @author Auto-generated
 * @since 06/02/2026
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class DocumentServiceImpl extends BaseServiceImpl<Document, Long, DocumentRepository>
        implements DocumentService {
    private final DocumentFileRepository documentFileRepository;
    private final DocumentLinkRepository documentLinkRepository;
    private final FileStorageManager fileStorageManager;

    @Override
    public DocumentRes createDocument(DocumentReq req, List<MultipartFile> files) {
        log.info("Creating document: {}", req.getDocumentName());

        // 1. Tạo Document entity
        Document document = Document.builder()
                .documentNo(req.getDocumentNo())
                .documentName(req.getDocumentName())
                .documentType(req.getDocumentType())
                .issueBy(req.getIssueBy())
                .issueDate(req.getIssueDate())
                .effectiveFrom(req.getEffectiveFrom())
                .effectiveTo(req.getEffectiveTo())
                .status(req.getStatus())
                .description(req.getDescription())
                .createdBy(CoreUtils.getUsername())
                .createdAt(LocalDateTime.now(ZoneId.systemDefault()))
                .build();

        document = repo.save(document);
        log.info("Document created with ID: {}", document.getDocumentId());

        // 2. Tạo DocumentFile records với filePath rỗng
        List<DocumentFileRes> fileResList = new ArrayList<>();
        if (files != null && !files.isEmpty()) {
            for (MultipartFile file : files) {
                if (file == null || file.isEmpty()) {
                    continue;
                }

                DocumentFile documentFile = DocumentFile.builder()
                        .documentId(document.getDocumentId())
                        .fileName("") // Sẽ được cập nhật sau khi upload
                        .filePath("") // Rỗng ban đầu, sẽ được cập nhật bất đồng bộ
                        .fileSize(file.getSize())
                        .uploadedBy(CoreUtils.getUsername())
                        .uploadedAt(LocalDateTime.now(ZoneId.systemDefault()))
                        .build();

                documentFile = documentFileRepository.save(documentFile);
                log.info("DocumentFile created with ID: {}, status: PENDING", documentFile.getFileId());

                // 3. Trigger async upload
                doUploadFile(documentFile.getFileId(), file);

                // Add to response with PENDING status
                fileResList.add(DocumentFileRes.builder()
                        .fileId(documentFile.getFileId())
                        .documentId(documentFile.getDocumentId())
                        .fileName(file.getOriginalFilename())
                        .filePath("")
                        .fileSize(documentFile.getFileSize())
                        .uploadStatus("PENDING")
                        .uploadedBy(documentFile.getUploadedBy())
                        .uploadedAt(documentFile.getUploadedAt())
                        .build());
            }
        }

        // 4. Build response
        return DocumentRes.builder()
                .documentId(document.getDocumentId())
                .documentNo(document.getDocumentNo())
                .documentName(document.getDocumentName())
                .documentType(document.getDocumentType())
                .issueBy(document.getIssueBy())
                .issueDate(document.getIssueDate())
                .effectiveFrom(document.getEffectiveFrom())
                .effectiveTo(document.getEffectiveTo())
                .status(document.getStatus())
                .description(document.getDescription())
                .createdBy(document.getCreatedBy())
                .createdAt(document.getCreatedAt())
                .files(fileResList)
                .build();
    }

    @Override
    @Async("appTaskExecutor")
    public void uploadFileAsync(Long fileId, MultipartFile file) {
        doUploadFile(fileId, file);
    }

    /** Thân upload dùng chung; createDocument gọi trực tiếp (đồng bộ, trong transaction) như trước. */
    private void doUploadFile(Long fileId, MultipartFile file) {
        log.info("Starting async upload for fileId: {}", fileId);

        try {
            // Lấy FileStorageService (default MinIO)
            FileStorageService storageService = fileStorageManager.getDefault();

            // Upload file lên MinIO
            try (InputStream is = file.getInputStream()) {
                com.fis.file.model.StoredObject stored = storageService.putAutoStream(
                        null, // bucket (sử dụng default)
                        null, // basePath (sử dụng default)
                        "documents", // group path
                        is,
                        file.getSize(),
                        file.getOriginalFilename());

                log.info("File uploaded successfully to MinIO: {}", stored.getFullKey());

                // Cập nhật DocumentFile với filePath và fileName
                DocumentFile documentFile = documentFileRepository.findById(fileId)
                        .orElseThrow(() -> new RuntimeException("DocumentFile not found: " + fileId));

                documentFile.setFilePath(stored.getFullKey());
                documentFile.setFileName(stored.getOriginalFilename());
                documentFileRepository.save(documentFile);

                log.info("DocumentFile updated with filePath: {}", stored.getFullKey());
            }

        } catch (Exception ex) {
            log.error("Failed to upload file for fileId: {}", fileId, ex);

            // Có thể thêm logic đánh dấu trạng thái FAILED
            // hoặc retry mechanism ở đây nếu cần
        }
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentRes getDocumentById(Long id) {
        return loadDocumentById(id);
    }

    @Override
    public void updateDocumentDescription(Long documentId, String description) {
        Document document = repo.findById(documentId)
                .orElseThrow(() -> new NotFoundException("Document", "documentId", documentId));
        document.setDescription(description);
        repo.save(document);
    }

    private DocumentRes loadDocumentById(Long id) {
        log.info("Getting document by ID: {}", id);

        Document document = repo.findById(id)
                .orElseThrow(() -> new RuntimeException("Document not found: " + id));

        List<DocumentFileRes> files = loadFilesByDocumentId(id);

        return DocumentRes.builder()
                .documentId(document.getDocumentId())
                .documentNo(document.getDocumentNo())
                .documentName(document.getDocumentName())
                .documentType(document.getDocumentType())
                .issueBy(document.getIssueBy())
                .issueDate(document.getIssueDate())
                .effectiveFrom(document.getEffectiveFrom())
                .effectiveTo(document.getEffectiveTo())
                .status(document.getStatus())
                .description(document.getDescription())
                .createdBy(document.getCreatedBy())
                .createdAt(document.getCreatedAt())
                .files(files)
                .build();
    }

    @Override
    public void deleteDocument(Long id) {
        log.info("Deleting document: {}", id);

        // Xóa các file trong MinIO
        List<DocumentFile> files = documentFileRepository.findByDocumentId(id);
        FileStorageService storageService = fileStorageManager.getDefault();

        for (DocumentFile file : files) {
            if (file.getFilePath() != null && !file.getFilePath().isEmpty()) {
                try {
                    storageService.delete(null, file.getFilePath(), null);
                    log.info("Deleted file from MinIO: {}", file.getFilePath());
                } catch (Exception ex) {
                    log.warn("Failed to delete file from MinIO: {}", file.getFilePath(), ex);
                }
            }
        }

        // Xóa DocumentFile records
        documentFileRepository.deleteAll(files);

        // Xóa DocumentLink records — link sót lại làm getDocumentsByObject ném "Document not found"
        documentLinkRepository.deleteByDocumentId(id);

        // Xóa Document
        repo.deleteById(id);
        log.info("Document deleted: {}", id);
    }

    @Override
    public void deleteFile(Long fileId) {
        log.info("Deleting file ID: {}", fileId);

        DocumentFile file = documentFileRepository.findById(fileId)
                .orElseThrow(() -> new RuntimeException("File not found: " + fileId));

        // Xóa file từ MinIO nếu đã upload
        if (file.getFilePath() != null && !file.getFilePath().isEmpty()) {
            FileStorageService storageService = fileStorageManager.getDefault();
            try {
                storageService.delete(null, file.getFilePath(), null);
                log.info("Deleted file from MinIO: {}", file.getFilePath());
            } catch (Exception ex) {
                log.warn("Failed to delete file from MinIO: {}", file.getFilePath(), ex);
            }
        }

        // Xóa DocumentFile record
        documentFileRepository.deleteById(fileId);
        log.info("DocumentFile deleted: {}", fileId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DocumentFileRes> getFilesByDocumentId(Long documentId) {
        return loadFilesByDocumentId(documentId);
    }

    private List<DocumentFileRes> loadFilesByDocumentId(Long documentId) {
        List<DocumentFile> files = documentFileRepository.findByDocumentId(documentId);

        return files.stream().map(file -> {
            String uploadStatus = "COMPLETED";
            if (file.getFilePath() == null || file.getFilePath().isEmpty()) {
                uploadStatus = "PENDING";
            }

            return DocumentFileRes.builder()
                    .fileId(file.getFileId())
                    .documentId(file.getDocumentId())
                    .fileName(file.getFileName())
                    .filePath(file.getFilePath())
                    .fileSize(file.getFileSize())
                    .uploadStatus(uploadStatus)
                    .uploadedBy(file.getUploadedBy())
                    .uploadedAt(file.getUploadedAt())
                    .build();
        }).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<DocumentFileRes> getFilesByObjectAndRole(String objectType, Long objectId, String linkRole) {
        List<DocumentLink> links = documentLinkRepository.findByObjectTypeAndObjectId(objectType, objectId);
        if (links == null || links.isEmpty()) {
            return List.of();
        }

        List<Long> documentIds = links.stream()
                .filter(link -> linkRole == null || linkRole.equals(link.getLinkRole()))
                .map(DocumentLink::getDocumentId)
                .toList();

        if (documentIds.isEmpty()) {
            return List.of();
        }

        List<DocumentFileRes> result = new ArrayList<>();
        for (Long documentId : documentIds) {
            result.addAll(loadFilesByDocumentId(documentId));
        }
        return result;
    }

    @Override
    public void linkDocumentToObject(Long documentId, String objectType, Long objectId, String linkRole) {
        log.info("Linking document {} to {} with ID {}, role: {}", documentId, objectType, objectId, linkRole);

        DocumentLink link = DocumentLink.builder()
                .documentId(documentId)
                .objectType(objectType)
                .objectId(objectId)
                .linkRole(linkRole)
                .createdBy(CoreUtils.getUsername())
                .createdAt(LocalDateTime.now(ZoneId.systemDefault()))
                .build();

        documentLinkRepository.save(link);
        log.info("DocumentLink created successfully");
    }

    @Override
    public DocumentRes uploadAndLinkDocument(List<MultipartFile> files, String documentName,
            String documentType, String objectType,
            Long objectId, String linkRole) {
        if (files == null || files.isEmpty()) {
            log.debug("No files to upload for {}", documentName);
            return null;
        }

        // Tạo document request
        DocumentReq docReq = DocumentReq.builder()
                .documentName(documentName)
                .documentType(documentType)
                .build();

        // Tạo document và upload files
        DocumentRes doc = createDocument(docReq, files);

        // Link document với object
        linkDocumentToObject(doc.getDocumentId(), objectType, objectId, linkRole);

        log.info("Uploaded and linked {} document: {} (ID: {})", linkRole, documentName, doc.getDocumentId());

        return doc;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<FileDownloadDto> getFileContentForDownload(Long fileId) {
        if (fileId == null) {
            return Optional.empty();
        }
        return documentFileRepository.findById(fileId)
                .filter(f -> f.getFilePath() != null && !f.getFilePath().isBlank())
                .map(file -> {
                    try {
                        FileStorageService storage = fileStorageManager.getDefault();
                        byte[] data = storage.get(null, file.getFilePath(), null);
                        if (data == null) {
                            return null;
                        }
                        String fileName = file.getFileName() != null && !file.getFileName().isBlank() ? file.getFileName() : "download";
                        return FileDownloadDto.builder()
                                .content(data)
                                .fileName(fileName)
                                .build();
                    } catch (Exception e) {
                        log.warn("Failed to get file content for fileId={}", fileId, e);
                        return null;
                    }
                })
                .filter(Objects::nonNull);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<FileDownloadDto> getFileContentByPath(String path) {
        // Tải trực tiếp theo subPath (MinIO key) — không tra DB
        if (path == null || path.isBlank()) {
            return Optional.empty();
        }
        try {
            FileStorageService storage = fileStorageManager.getDefault();
            byte[] data = storage.get(null, path, null);
            if (data == null) {
                return Optional.empty();
            }
            int slash = path.lastIndexOf('/');
            String fileName = slash >= 0 ? path.substring(slash + 1) : path;
            return Optional.of(FileDownloadDto.builder().content(data).fileName(fileName).build());
        } catch (Exception e) {
            log.warn("Failed to get file content by path={}", path, e);
            return Optional.empty();
        }
    }

    @Override
    public DocumentRes copyDocument(Long sourceDocumentId, List<Long> fileIdsToDelete) {
        log.info("Copying document ID: {}", sourceDocumentId);

        Document sourceDoc = repo.findById(sourceDocumentId)
                .orElseThrow(() -> new RuntimeException("Source document not found: " + sourceDocumentId));

        // 1. Copy Document record
        Document newDoc = Document.builder()
                .documentNo(sourceDoc.getDocumentNo())
                .documentName(sourceDoc.getDocumentName())
                .documentType(sourceDoc.getDocumentType())
                .issueBy(sourceDoc.getIssueBy())
                .issueDate(sourceDoc.getIssueDate())
                .effectiveFrom(sourceDoc.getEffectiveFrom())
                .effectiveTo(sourceDoc.getEffectiveTo())
                .status(sourceDoc.getStatus())
                .description(sourceDoc.getDescription())
                .createdBy(CoreUtils.getUsername())
                .createdAt(LocalDateTime.now(ZoneId.systemDefault()))
                .build();

        newDoc = repo.save(newDoc);
        log.info("Copied document created with ID: {}", newDoc.getDocumentId());

        // 2. Copy DocumentFile records
        List<DocumentFile> sourceFiles = documentFileRepository.findByDocumentId(sourceDocumentId);
        List<DocumentFileRes> fileResList = new ArrayList<>();

        for (DocumentFile sourceFile : sourceFiles) {
            if(!ValidationUtils.isNullOrEmpty(fileIdsToDelete) && fileIdsToDelete.contains(sourceFile.getFileId())) {
                log.info("Skipping file ID {} as it is marked for deletion", sourceFile.getFileId());
                continue;
            }
            DocumentFile newFile = DocumentFile.builder()
                    .documentId(newDoc.getDocumentId())
                    .fileName(sourceFile.getFileName())
                    .filePath(sourceFile.getFilePath()) // Point to the same physical file
                    .fileSize(sourceFile.getFileSize())
                    .uploadedBy(CoreUtils.getUsername())
                    .uploadedAt(LocalDateTime.now(ZoneId.systemDefault()))
                    .build();

            newFile = documentFileRepository.save(newFile);

            fileResList.add(DocumentFileRes.builder()
                    .fileId(newFile.getFileId())
                    .documentId(newFile.getDocumentId())
                    .fileName(newFile.getFileName())
                    .filePath(newFile.getFilePath())
                    .fileSize(newFile.getFileSize())
                    .uploadStatus("COMPLETED")
                    .uploadedBy(newFile.getUploadedBy())
                    .uploadedAt(newFile.getUploadedAt())
                    .build());
        }
        if(ValidationUtils.isNullOrEmpty(fileResList)) {
            repo.deleteById(newDoc.getDocumentId());
        }
        return DocumentRes.builder()
                .documentId(newDoc.getDocumentId())
                .documentNo(newDoc.getDocumentNo())
                .documentName(newDoc.getDocumentName())
                .documentType(newDoc.getDocumentType())
                .issueBy(newDoc.getIssueBy())
                .issueDate(newDoc.getIssueDate())
                .effectiveFrom(newDoc.getEffectiveFrom())
                .effectiveTo(newDoc.getEffectiveTo())
                .status(newDoc.getStatus())
                .description(newDoc.getDescription())
                .createdBy(newDoc.getCreatedBy())
                .createdAt(newDoc.getCreatedAt())
                .files(fileResList)
                .build();
    }

    @Override
    public void deleteFiles(List<Long> fileIds) {
        if (fileIds == null || fileIds.isEmpty()) return;
        log.info("Deleting {} file(s): {}", fileIds.size(), fileIds);
        fileIds.forEach(this::deleteFile);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DocumentRes> getDocumentsByObject(String objectType, Long objectId, String linkRole) {
        List<DocumentLink> links = documentLinkRepository.findByObjectTypeAndObjectId(objectType, objectId);
        if (links == null || links.isEmpty()) {
            return List.of();
        }

        List<Long> documentIds = links.stream()
                .filter(link -> linkRole == null || linkRole.equals(link.getLinkRole()))
                .map(DocumentLink::getDocumentId)
                .toList();

        if (documentIds.isEmpty()) {
            return List.of();
        }

        List<DocumentRes> result = new ArrayList<>();
        for (Long documentId : documentIds) {
            result.add(loadDocumentById(documentId));
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<DocumentRes> searchDocuments(SearchRequest<DocumentFilterRequest> request) {
        DocumentFilterRequest filter = request.getFilter() != null
                ? request.getFilter()
                : new DocumentFilterRequest();
        log.info("Tìm kiếm chứng từ với filter: {}", filter);

        Specification<Document> specification = DocumentSpecification.hasKeyword(filter.getKeyword())
                .and(DocumentSpecification.hasDocumentNo(filter.getDocumentNo()))
                .and(DocumentSpecification.hasDocumentName(filter.getDocumentName()))
                .and(DocumentSpecification.hasDocumentType(filter.getDocumentType()))
                .and(DocumentSpecification.hasIssueBy(filter.getIssueBy()))
                .and(DocumentSpecification.hasStatus(filter.getStatus()))
                .and(DocumentSpecification.inIssueDateRange(filter.getFromDate(), filter.getToDate()));

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            // BẪY: FE gửi page 1-based, Pageable 0-based (backend/CLAUDE.md §13).
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = request.getPagination().getSize();
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "documentId"));
        if (!CollectionUtils.isEmpty(request.getSorts())) {
            // Nối khóa chính làm sort phá hòa: hai bản ghi cùng giá trị cột sắp xếp mà không có
            // tiêu chí phụ thì thứ tự giữa các trang không ổn định, dòng nhảy qua lại khi lật trang.
            // FE KHÔNG gửi kèm được vì mỗi bảng một tên khóa (gửi `id` -> Spring Data ném
            // "No property 'id' found for type ...").
            Sort sort = JpaOrderUtils.buildSort(request.getSorts())
                    .and(Sort.by(Sort.Direction.DESC, "documentId"));
            pageable = PageRequest.of(page, size, sort);
        }

        Page<Document> documents = repo.findAll(specification, pageable);
        // Mỗi dòng kèm danh sách tệp: màn tra cứu hiện link tải ngay trên bảng.
        List<DocumentRes> content = documents.getContent().stream()
                .map(doc -> loadDocumentById(doc.getDocumentId()))
                .toList();

        log.info("Tìm kiếm chứng từ thành công - tổng: {}", documents.getTotalElements());
        return PageableResponse.<DocumentRes>builder()
                .content(content)
                .pageNumber(documents.getNumber())
                .pageSize(documents.getSize())
                .totalPages(documents.getTotalPages())
                .totalElements(documents.getTotalElements())
                .numberOfElements(documents.getNumberOfElements())
                .build();
    }
}
