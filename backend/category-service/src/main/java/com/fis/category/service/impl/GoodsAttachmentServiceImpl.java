package com.fis.category.service.impl;

import com.fis.category.entity.Document;
import com.fis.category.entity.DocumentFile;
import com.fis.category.entity.DocumentLink;
import com.fis.category.model.response.GoodsWithAttrResponse;
import com.fis.category.repository.*;
import com.fis.category.service.GoodsAttachmentService;
import com.fis.common.constants.ZoneIdConstants;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.file.model.StoredObject;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.net.URLConnection;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class GoodsAttachmentServiceImpl implements GoodsAttachmentService {

    private static final String OBJECT_TYPE = "GOODS";
    private static final String LINK_ROLE = "ATTACHMENT";
    private static final String DOCUMENT_TYPE = "GOODS_ATTACHMENT";

    private final GoodsRepository goodsRepository;
    private final DocumentRepository documentRepository;
    private final DocumentFileRepository documentFileRepository;
    private final DocumentLinkRepository documentLinkRepository;
    private final FileStorageManager fileStorageManager;
    private final MessageHelper messageHelper;

    @Override
    public List<GoodsWithAttrResponse.GoodsAttachmentRes> uploadAttachments(Long goodsId, String content, List<MultipartFile> files) {
        if (!goodsRepository.existsById(goodsId)) {
            throw new ValidationException(messageHelper.getMessage("goods.message.notFound"));
        }

        List<MultipartFile> validFiles = files == null ? List.of() : files.stream()
                .filter(f -> f != null && !f.isEmpty())
                .toList();

        if (validFiles.isEmpty()) {
            throw new ValidationException(
                    messageHelper.getMessage("goods.message.validation.attachmentFileRequired"));
        }

        String username = CoreUtils.getUsername() != null ? CoreUtils.getUsername() : "system";
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        FileStorageService storage = fileStorageManager.getDefault();
        List<GoodsWithAttrResponse.GoodsAttachmentRes> result = new ArrayList<>();

        for (MultipartFile file : validFiles) {
            // 1. Lưu thông tin vào bảng DOCUMENT (lưu description = Nội dung/Trích yếu)
            Document document = documentRepository.save(Document.builder()
                    .documentName(file.getOriginalFilename())
                    .documentType(DOCUMENT_TYPE)
                    .description(content) // LƯU NỘI DUNG TÀI LIỆU
                    .status(1)
                    .createdBy(username)
                    .createdAt(now)
                    .build());

            // 2. Tạo liên kết DOCUMENT_LINK với Hàng hóa (OBJECT_TYPE = GOODS)
            DocumentLink link = documentLinkRepository.save(DocumentLink.builder()
                    .objectType(OBJECT_TYPE)
                    .objectId(goodsId)
                    .documentId(document.getDocumentId())
                    .linkRole(LINK_ROLE)
                    .createdBy(username)
                    .createdAt(now)
                    .build());

            // 3. Upload file lên MinIO / Storage Service dùng chung
            try (InputStream is = file.getInputStream()) {
                StoredObject stored = storage.putAutoStream(
                        null,
                        null,
                        "documents/goods/" + goodsId,
                        is,
                        file.getSize(),
                        file.getContentType()
                );

                // 4. Lưu metadata đường dẫn file vào DOCUMENT_FILE
                documentFileRepository.save(DocumentFile.builder()
                        .documentId(document.getDocumentId())
                        .fileName(file.getOriginalFilename())
                        .filePath(stored.getFullKey())
                        .fileSize(stored.getSize())
                        .uploadedBy(username)
                        .uploadedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH))
                        .build());

                result.add(GoodsWithAttrResponse.GoodsAttachmentRes.builder()
                        .linkId(link.getLinkId())
                        .documentId(document.getDocumentId())
                        .content(content)
                        .fileName(file.getOriginalFilename())
                        .fileUrl("/api/category/api/goods/attachments/" + document.getDocumentId() + "/download")
                        .build());

            } catch (Exception e) {
                throw new RuntimeException(
                        messageHelper.getMessage("goods.message.validation.attachmentUploadError"), e);
            }
        }

        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<GoodsWithAttrResponse.GoodsAttachmentRes> getAttachments(Long goodsId) {
        var links = documentLinkRepository.findAttachmentsByObjectTypeAndObjectIds(OBJECT_TYPE, List.of(goodsId));
        if (links == null) return List.of();

        return links.stream().map(att -> GoodsWithAttrResponse.GoodsAttachmentRes.builder()
                .linkId(att.getLinkId())
                .documentId(att.getDocumentId())
                .content(att.getContent())
                .fileName(att.getFileName())
                .fileUrl("/api/category/api/goods/attachments/" + att.getDocumentId() + "/download")
                .build()).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DownloadedAttachment download(Long documentId) {
        boolean linkedToGoods = documentLinkRepository.findByDocumentId(documentId).stream()
                .anyMatch(link -> OBJECT_TYPE.equals(link.getObjectType())
                        && LINK_ROLE.equals(link.getLinkRole()));
        if (!linkedToGoods) {
            throw new ValidationException(
                    messageHelper.getMessage("goods.message.validation.attachmentInvalidLink"));
        }

        DocumentFile file = documentFileRepository.findByDocumentId(documentId).stream()
                .findFirst()
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("goods.message.validation.attachmentNotFound")));
        byte[] content = fileStorageManager.getDefault().get(null, file.getFilePath(), null);
        if (content == null) {
            throw new ValidationException(
                    messageHelper.getMessage("goods.message.validation.attachmentContentNotFound"));
        }

        return new DownloadedAttachment(
                file.getFileName(),
                URLConnection.guessContentTypeFromName(file.getFileName()),
                content
        );
    }

    @Override
    public void deleteAttachment(Long attachmentId) {
        documentLinkRepository.deleteById(attachmentId);
    }
}
