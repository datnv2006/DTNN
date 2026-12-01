package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.file.document.DocumentGenerator;
import com.fis.file.service.FileStorageManager;
import com.fis.inventory.constants.AppConstants;
import com.fis.inventory.model.response.FileDownloadDto;
import com.fis.inventory.dto.PreservationBookDto;
import com.fis.inventory.entity.DocType;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.model.response.DocumentFileRes;
import com.fis.inventory.repository.DocTypeRepository;
import com.fis.inventory.service.DocumentService;
import com.fis.inventory.service.PreservationLogService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Văn bản Sổ theo dõi bảo quản (mẫu M05-HD, {@code DOC_TYPE STD.TEMPLATE_PATH}) — như "Xem văn bản" của nhập/xuất
 * (hanx chốt 17/10/2026):
 * <ul>
 *   <li>Gửi duyệt bên ngoài ⇒ trả FILE SCAN đã tải lên ({@code DOCUMENT_LINK} vai {@code EXTERNAL_APPROVAL});</li>
 *   <li>Đã trình trong hệ thống (Chờ duyệt / Đã duyệt) ⇒ trả {@code CURRENT_FILE_KEY} = bản ký tới cấp mới nhất,
 *       Đã duyệt là file ký cuối cùng;</li>
 *   <li>còn lại (Dự thảo, Từ chối, sổ trình / duyệt ngoài trước 17/10) ⇒ sinh PDF từ mẫu bằng dữ liệu hiện tại.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PreservationBookDocumentService {

    static final String DOC_TYPE_CODE = "STD";
    private static final String DOCUMENT_TYPE = "SO_THEO_DOI_BAO_QUAN_M05HD";
    private static final String MSG_RENDER_FAILED = "preservationBook.render.failed";

    private final DocTypeRepository docTypeRepository;
    private final FileStorageManager fileStorageManager;
    private final DocumentGenerator documentGenerator;
    private final DocumentService documentService;
    private final PreservationLogService logService;
    private final MessageHelper messageHelper;

    /** Tệp trả cho "Xem văn bản" / "Tải xuống". */
    public record RenderedFile(byte[] content, String fileName) {
        @Override
        public boolean equals(Object o) {
            return o instanceof RenderedFile(byte[] otherContent, String otherFileName)
                    && Arrays.equals(content, otherContent) && Objects.equals(fileName, otherFileName);
        }

        @Override
        public int hashCode() {
            return 31 * Arrays.hashCode(content) + Objects.hashCode(fileName);
        }

        @Override
        public String toString() {
            return "RenderedFile[fileName=" + fileName + ", size=" + (content == null ? 0 : content.length) + "]";
        }
    }

    public RenderedFile view(PreservationBook entity, Supplier<PreservationBookDto> book) {
        if (PreservationApprovalAdapter.SUBMIT_EXTERNAL.equals(entity.getSignSubmitMode())) {
            Optional<RenderedFile> scan = latestFile(entity.getBookId(), AppConstants.DocLinkRole.EXTERNAL_APPROVAL);
            if (scan.isPresent()) {
                return scan.get();
            }
            // Sổ duyệt ngoài TRƯỚC 17/10 chưa bắt tải file scan ⇒ không có gì để trả, sinh từ mẫu như trước.
            log.info("Sổ {} duyệt ngoài không có file scan (dữ liệu trước 17/10) — sinh từ mẫu", entity.getBookId());
            return render(book.get());
        }
        String status = entity.getApprovalStatus();
        boolean submitted = PreservationApprovalAdapter.STATUS_PENDING.equals(status)
                || PreservationApprovalAdapter.STATUS_APPROVED.equals(status);
        if (submitted && entity.getCurrentFileKey() != null) {
            return signedOrFrozen(entity);
        }
        return render(book.get());
    }

    /**
     * Bản ký hiện hành; đọc lỗi thì bản đóng băng lúc trình. KHÔNG sinh lại từ mẫu: sổ đã duyệt còn thêm nhật ký,
     * bản sinh lại không có chữ ký và khác nội dung đã ký — trả nó như văn bản đã duyệt là sai.
     */
    private RenderedFile signedOrFrozen(PreservationBook entity) {
        Optional<FileDownloadDto> signed = documentService.getFileContentByPath(entity.getCurrentFileKey());
        if (signed.isPresent()) {
            return new RenderedFile(signed.get().getContent(), fileName(entity.getBookNo(), entity.getBookId()));
        }
        log.warn("Không đọc được bản ký hiện hành của sổ {}: {} — dùng bản đóng băng lúc trình",
                entity.getBookId(), entity.getCurrentFileKey());
        return latestFile(entity.getBookId(), AppConstants.DocLinkRole.GENERATED_DOCUMENT)
                .orElseThrow(() -> new IllegalStateException(messageHelper.getMessage(MSG_RENDER_FAILED)));
    }

    /** Sinh PDF từ mẫu bằng dữ liệu hiện tại, không lưu. */
    public RenderedFile render(PreservationBookDto book) {
        try {
            byte[] pdf = documentGenerator.fillToPdf(loadTemplate(),
                    // Xem trước sổ CHƯA lưu (Thêm mới) thì chưa có ghi chép nào.
                    PreservationBookFillData.of(book, book.getId() == null ? List.of() : logService.getLogs(book.getId())),
                    fileName(book.getBookNo(), book.getId()));
            return new RenderedFile(pdf, fileName(book.getBookNo(), book.getId()));
        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            log.error("Không sinh được văn bản sổ theo dõi bảo quản: id={}", book.getId(), e);
            throw new IllegalStateException(messageHelper.getMessage(MSG_RENDER_FAILED), e);
        }
    }

    /**
     * ĐÓNG BĂNG bản trình lúc Gửi duyệt trong hệ thống: sinh PDF, lưu quản lý văn bản ({@code GENERATED_DOCUMENT}),
     * trả khoá object đầy đủ — đầu vào cho bước ký PDF đầu tiên của {@code ApprovalEngine}.
     */
    public String freeze(PreservationBookDto book) {
        RenderedFile file = render(book);
        documentService.uploadAndLinkDocument(
                List.of(new ByteArrayMultipartFile(file.fileName(), file.content())), file.fileName(), DOCUMENT_TYPE,
                PreservationApprovalAdapter.OWNER_TABLE, book.getId(), AppConstants.DocLinkRole.GENERATED_DOCUMENT);
        String key = latestFileRes(book.getId(), AppConstants.DocLinkRole.GENERATED_DOCUMENT)
                .map(DocumentFileRes::getFilePath)
                .filter(p -> !p.isBlank())
                .orElseThrow(() -> new IllegalStateException(messageHelper.getMessage(MSG_RENDER_FAILED)));
        deleteOnRollback(key);
        return key;
    }

    /**
     * Kho file không nằm trong transaction: Gửi duyệt bị chặn sau bước này (thiếu người ký, bpm lỗi…) thì DB rollback
     * mất dòng trỏ tới tệp vừa tải ⇒ xoá tệp, khỏi để rác (như {@code storeFrozen} của config-engine).
     */
    private void deleteOnRollback(String key) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_ROLLED_BACK) {
                    return;
                }
                try {
                    fileStorageManager.getDefault().delete(null, key, null);
                } catch (RuntimeException e) {
                    log.warn("Không xoá được bản đóng băng sau rollback: {} — {}", key, e.getMessage());
                }
            }
        });
    }

    private Optional<RenderedFile> latestFile(Long bookId, String linkRole) {
        return latestFileRes(bookId, linkRole)
                .map(DocumentFileRes::getFileId)
                .flatMap(documentService::getFileContentForDownload)
                .map(f -> new RenderedFile(f.getContent(), f.getFileName()));
    }

    private Optional<DocumentFileRes> latestFileRes(Long bookId, String linkRole) {
        return documentService.getFilesByObjectAndRole(PreservationApprovalAdapter.OWNER_TABLE, bookId, linkRole)
                .stream()
                .filter(f -> f.getFileId() != null)
                .max(Comparator.comparing(DocumentFileRes::getFileId));
    }

    /** Mẫu .docx theo {@code DOC_TYPE STD.TEMPLATE_PATH} trên kho file mặc định — cùng cách Thẻ kho nạp mẫu S21-H. */
    private byte[] loadTemplate() {
        String path = docTypeRepository.findFirstByDocTypeCode(DOC_TYPE_CODE)
                .map(DocType::getTemplatePath)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(p -> !p.isEmpty())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("preservationBook.render.templateMissing")));
        byte[] bytes = fileStorageManager.getDefault().get(null, path);
        if (bytes == null) {
            log.error("Mẫu in sổ theo dõi bảo quản không tồn tại trên kho lưu trữ: {}", path);
            throw new ValidationException(messageHelper.getMessage("preservationBook.render.templateMissing"));
        }
        return bytes;
    }

    static String fileName(String bookNo, Long bookId) {
        String no = bookNo == null || bookNo.isBlank() ? String.valueOf(bookId) : bookNo.trim();
        return "so-theo-doi-bao-quan-" + no.replaceAll("[^A-Za-z0-9._-]", "-") + ".pdf";
    }
}
