package com.fis.category.service.impl;

import com.fis.category.dto.WarehouseAttachmentDto;
import com.fis.category.entity.Document;
import com.fis.category.entity.DocumentFile;
import com.fis.category.entity.DocumentLink;
import com.fis.category.entity.Warehouse;
import com.fis.category.repository.DocumentFileRepository;
import com.fis.category.repository.DocumentLinkRepository;
import com.fis.category.repository.DocumentRepository;
import com.fis.category.repository.WarehouseRepository;
import com.fis.category.service.WarehouseAttachmentService;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLConnection;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Quản lý file đính kèm của kho bằng mô hình tài liệu dùng chung.
 *
 * <p>Không có bảng riêng cho file kho. Dữ liệu được lưu theo ba lớp:</p>
 * <ul>
 *     <li>{@code DOCUMENT}: nhóm file của một lần upload;</li>
 *     <li>{@code DOCUMENT_FILE}: metadata và đường dẫn file trong object storage;</li>
 *     <li>{@code DOCUMENT_LINK}: liên kết document với kho thông qua
 *     {@code OBJECT_TYPE = WAREHOUSE} và {@code LINK_ROLE = ATTACHMENT}.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class WarehouseAttachmentServiceImpl implements WarehouseAttachmentService {
    private static final ZoneId WAREHOUSE_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String OBJECT_TYPE = "WAREHOUSE";
    private static final String LINK_ROLE = "ATTACHMENT";
    private static final String DOCUMENT_TYPE = "WAREHOUSE_ATTACHMENT";
    /** Vai trò liên kết Sơ đồ kho của Nhà kho, tối đa 1 file (spec 004 D11). */
    private static final String LAYOUT_ROLE = "LAYOUT";
    private static final String LAYOUT_DOCUMENT_TYPE = "WAREHOUSE_LAYOUT";
    private static final long LAYOUT_MAX_BYTES = 20L * 1024 * 1024;
    private static final String LEVEL_BUILDING = "BUILDING";
    /** Đuôi file sơ đồ được nhận và chữ ký đầu file tương ứng (PNG, JPEG, PDF — D18). */
    private static final Map<String, byte[]> LAYOUT_SIGNATURES = Map.of(
            "png", new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47},
            "jpg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF},
            "jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF},
            "pdf", new byte[] {0x25, 0x50, 0x44, 0x46});

    private final WarehouseRepository warehouseRepository;
    private final DocumentRepository documentRepository;
    private final DocumentFileRepository documentFileRepository;
    private final DocumentLinkRepository documentLinkRepository;
    private final FileStorageManager fileStorageManager;
    private final MessageHelper messageHelper;

    /**
     * Upload file lên storage, tạo DOCUMENT_FILE và liên kết document với kho.
     * Nếu một bước thất bại, các object đã upload trong lần gọi này sẽ được dọn khỏi storage
     * và transaction database sẽ rollback.
     */
    @Override
    public List<WarehouseAttachmentDto> upload(Long warehouseId, List<MultipartFile> files) {
        if (!warehouseRepository.existsById(warehouseId)) {
            throw new ValidationException(messageHelper.getMessage("warehouse.notFound"));
        }

        List<MultipartFile> validFiles = files == null ? List.of() : files.stream()
                .filter(file -> file != null && !file.isEmpty())
                .toList();
        if (validFiles.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("warehouse.attachment.file.required"));
        }
        return storeFiles(warehouseId, validFiles, LINK_ROLE, DOCUMENT_TYPE);
    }

    /** Lấy file Sơ đồ kho của Nhà kho; chưa có sơ đồ trả null (spec 004 FR-075). */
    @Override
    @Transactional(readOnly = true)
    public WarehouseAttachmentDto getLayout(Long warehouseId) {
        return linksByRole(warehouseId, LAYOUT_ROLE).stream()
                .flatMap(link -> documentFileRepository.findByDocumentId(link.getDocumentId()).stream())
                .findFirst()
                .map(file -> toDto(file, warehouseId, inferContentType(file.getFileName())))
                .orElse(null);
    }

    /**
     * Thay Sơ đồ kho của Nhà kho (spec 004 FR-072, FR-074, FR-076): chỉ cấp Nhà kho, file PNG/JPG/PDF
     * tối đa 20 MB, đúng chữ ký đầu file. Lưu file mới trước, lưu được mới gỡ sơ đồ cũ để lỗi không làm mất sơ đồ.
     */
    @Override
    public WarehouseAttachmentDto replaceLayout(Long warehouseId, MultipartFile file) {
        Warehouse warehouse = warehouseRepository.findById(warehouseId)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("warehouse.notFound")));
        if (!LEVEL_BUILDING.equals(warehouse.getWhLevel())) {
            throw new ValidationException(messageHelper.getMessage("warehouse.layout.levelNotSupported"));
        }
        if (!isValidLayoutFile(file)) {
            throw new ValidationException(messageHelper.getMessage("warehouse.layout.invalidFile"));
        }
        List<DocumentLink> oldLayoutLinks = linksByRole(warehouseId, LAYOUT_ROLE);
        WarehouseAttachmentDto saved = storeFiles(warehouseId, List.of(file), LAYOUT_ROLE, LAYOUT_DOCUMENT_TYPE).get(0);
        removeLinkedFiles(oldLayoutLinks);
        return saved;
    }

    /** Gỡ Sơ đồ kho của Nhà kho (spec 004 FR-073); File đính kèm giữ nguyên. */
    @Override
    public void deleteLayout(Long warehouseId) {
        removeLinkedFiles(linksByRole(warehouseId, LAYOUT_ROLE));
    }

    /** Đuôi file thuộc danh sách cho phép, không quá 20 MB và chữ ký đầu file khớp đuôi (D18). */
    private boolean isValidLayoutFile(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > LAYOUT_MAX_BYTES) {
            return false;
        }
        byte[] signature = LAYOUT_SIGNATURES.get(extensionOf(file.getOriginalFilename()));
        return signature != null && startsWith(file, signature);
    }

    /** Đuôi file chữ thường, không có dấu chấm; tên không có đuôi trả chuỗi rỗng. */
    private static String extensionOf(String fileName) {
        int dot = fileName == null ? -1 : fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** So các byte đầu file với chữ ký định dạng; đọc lỗi coi như không khớp. */
    private static boolean startsWith(MultipartFile file, byte[] signature) {
        try (InputStream input = file.getInputStream()) {
            return Arrays.equals(input.readNBytes(signature.length), signature);
        } catch (IOException exception) {
            return false;
        }
    }

    /** Gỡ toàn bộ file của các liên kết đã cho (storage, DOCUMENT_FILE, liên kết và document rỗng). */
    private void removeLinkedFiles(List<DocumentLink> links) {
        links.stream()
                .flatMap(link -> documentFileRepository.findByDocumentId(link.getDocumentId()).stream())
                .toList()
                .forEach(this::removeFile);
    }

    /**
     * Upload file lên storage, tạo DOCUMENT, DOCUMENT_LINK theo vai trò liên kết và DOCUMENT_FILE.
     * Lỗi ở bất kỳ bước nào thì dọn các object đã upload trong lần gọi này; transaction database rollback.
     */
    private List<WarehouseAttachmentDto> storeFiles(Long warehouseId, List<MultipartFile> validFiles,
            String linkRole, String documentType) {
        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(WAREHOUSE_ZONE);
        Document document = documentRepository.save(Document.builder()
                .documentName(messageHelper.getMessage("warehouse.attachment.document.name", warehouseId))
                .documentType(documentType)
                .status(1)
                .createdBy(username)
                .createdAt(now)
                .build());

        documentLinkRepository.save(DocumentLink.builder()
                .objectType(OBJECT_TYPE)
                .objectId(warehouseId)
                .documentId(document.getDocumentId())
                .linkRole(linkRole)
                .createdBy(username)
                .createdAt(now)
                .build());

        FileStorageService storage = fileStorageManager.getDefault();
        List<StoredObject> uploadedObjects = new ArrayList<>();
        List<WarehouseAttachmentDto> result = new ArrayList<>();
        try {
            for (MultipartFile file : validFiles) {
                try (InputStream input = file.getInputStream()) {
                    StoredObject stored = storage.putAutoStream(
                            null,
                            null,
                            "documents/warehouses/" + warehouseId,
                            input,
                            file.getSize(),
                            file.getOriginalFilename());
                    uploadedObjects.add(stored);

                    DocumentFile saved = documentFileRepository.save(DocumentFile.builder()
                            .documentId(document.getDocumentId())
                            .fileName(file.getOriginalFilename())
                            .filePath(stored.getFullKey())
                            .fileSize(stored.getSize())
                            .uploadedBy(username)
                            .uploadedAt(LocalDateTime.now(WAREHOUSE_ZONE))
                            .build());
                    result.add(toDto(saved, warehouseId, stored.getContentType()));
                }
            }
            return result;
        } catch (Exception exception) {
            cleanupUploadedObjects(storage, uploadedObjects);
            throw new IllegalStateException(
                    messageHelper.getMessage("warehouse.attachment.upload.error"), exception);
        }
    }

    /** Lấy các DOCUMENT_FILE đã liên kết với một kho và sắp xếp theo thời gian upload. */
    @Override
    @Transactional(readOnly = true)
    public List<WarehouseAttachmentDto> list(Long warehouseId) {
        return warehouseDocumentLinks(warehouseId).stream()
                .flatMap(link -> documentFileRepository.findByDocumentId(link.getDocumentId()).stream())
                .sorted(Comparator.comparing(
                        DocumentFile::getUploadedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(file -> toDto(file, warehouseId, inferContentType(file.getFileName())))
                .toList();
    }

    /** Download theo DOCUMENT_FILE.FILE_ID. */
    @Override
    @Transactional(readOnly = true)
    public DownloadedAttachment download(Long attachmentId) {
        DocumentFile file = findWarehouseFile(attachmentId);
        byte[] content = fileStorageManager.getDefault().get(null, file.getFilePath(), null);
        if (content == null) {
            throw new ValidationException(messageHelper.getMessage("warehouse.attachment.content.notFound"));
        }
        return new DownloadedAttachment(file.getFileName(), inferContentType(file.getFileName()), content);
    }

    /**
     * Xóa object storage và DOCUMENT_FILE. Nếu đây là file cuối cùng của document,
     * liên kết kho và document rỗng cũng được dọn dẹp.
     */
    @Override
    public void delete(Long attachmentId) {
        removeFile(findWarehouseFile(attachmentId));
    }

    /** Xóa một file của kho; file cuối của document thì dọn luôn liên kết kho và document rỗng. */
    private void removeFile(DocumentFile file) {
        List<DocumentFile> documentFiles = documentFileRepository.findByDocumentId(file.getDocumentId());
        fileStorageManager.getDefault().delete(null, file.getFilePath(), null);
        documentFileRepository.delete(file);

        if (documentFiles.size() <= 1) {
            List<DocumentLink> links = documentLinkRepository.findByDocumentId(file.getDocumentId());
            List<DocumentLink> warehouseLinks = links.stream()
                    .filter(this::isWarehouseFileLink)
                    .toList();
            documentLinkRepository.deleteAll(warehouseLinks);
            if (links.size() == warehouseLinks.size()) {
                documentRepository.deleteById(file.getDocumentId());
            }
        }
    }

    private DocumentFile findWarehouseFile(Long fileId) {
        DocumentFile file = documentFileRepository.findById(fileId)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("warehouse.attachment.notFound")));
        boolean linkedToWarehouse = documentLinkRepository.findByDocumentId(file.getDocumentId()).stream()
                .anyMatch(this::isWarehouseFileLink);
        if (!linkedToWarehouse) {
            throw new ValidationException(messageHelper.getMessage("warehouse.attachment.invalidLink"));
        }
        return file;
    }

    /** Liên kết File đính kèm của kho; danh sách File đính kèm không gồm Sơ đồ kho (spec 004 FR-077). */
    private List<DocumentLink> warehouseDocumentLinks(Long warehouseId) {
        return linksByRole(warehouseId, LINK_ROLE);
    }

    /** Liên kết của kho theo vai trò ({@code ATTACHMENT} hoặc {@code LAYOUT}). */
    private List<DocumentLink> linksByRole(Long warehouseId, String linkRole) {
        return documentLinkRepository.findByObjectTypeAndObjectId(OBJECT_TYPE, warehouseId).stream()
                .filter(link -> OBJECT_TYPE.equals(link.getObjectType()) && linkRole.equals(link.getLinkRole()))
                .toList();
    }

    /** Liên kết file của kho: File đính kèm hoặc Sơ đồ kho — dùng khi tải về và khi xóa. */
    private boolean isWarehouseFileLink(DocumentLink link) {
        return OBJECT_TYPE.equals(link.getObjectType())
                && (LINK_ROLE.equals(link.getLinkRole()) || LAYOUT_ROLE.equals(link.getLinkRole()));
    }

    private WarehouseAttachmentDto toDto(DocumentFile file, Long warehouseId, String contentType) {
        return WarehouseAttachmentDto.builder()
                .id(file.getFileId())
                .warehouseId(warehouseId)
                .fileName(file.getFileName())
                .contentType(contentType)
                .fileSize(file.getFileSize())
                .createdBy(file.getUploadedBy())
                .createdAt(file.getUploadedAt())
                .build();
    }

    private String inferContentType(String fileName) {
        String contentType = fileName == null ? null : URLConnection.guessContentTypeFromName(fileName);
        return contentType == null ? "application/octet-stream" : contentType;
    }

    private void cleanupUploadedObjects(FileStorageService storage, List<StoredObject> uploadedObjects) {
        for (StoredObject stored : uploadedObjects) {
            try {
                storage.delete(stored.getBucket(), stored.getFullKey(), stored.getVersionId());
            } catch (Exception cleanupException) {
                // Giữ exception upload ban đầu nhưng không để lỗi dọn storage bị im lặng.
                log.warn("Không thể dọn file kho sau khi upload thất bại: bucket={}, key={}",
                        stored.getBucket(), stored.getFullKey(), cleanupException);
            }
        }
    }
}
