package com.fis.configengine.controller;

import com.fis.configengine.model.response.DocumentFileRes;
import com.fis.configengine.model.request.DocumentLinkReq;
import com.fis.configengine.model.request.DocumentReq;
import com.fis.configengine.model.response.DocumentRes;
import com.fis.configengine.service.DocumentService;

import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import com.fis.file.util.ContentTypeUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * REST Controller cho quản lý Document
 * 
 * @author Auto-generated
 * @since 06/02/2026
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/documents")
@Tag(name = "Document Management", description = "APIs quản lý tài liệu và upload file")
public class DocumentController {

    private final DocumentService documentService;
    private final MessageHelper messageHelper;

    @Operation(summary = "Upload tài liệu với file đính kèm", description = "Tạo document mới và upload file lên MinIO bất đồng bộ. "
            +
            "File sẽ được upload ở background và status sẽ là PENDING cho đến khi hoàn thành.")
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Object> uploadDocument(
            @Parameter(description = "Thông tin document (JSON)") @Valid @RequestPart("document") DocumentReq documentReq,

            @Parameter(description = "Danh sách file đính kèm") @RequestPart(value = "files", required = false) List<MultipartFile> files) {

        log.info("Uploading document: {} with {} files", documentReq.getDocumentName(),
                files != null ? files.size() : 0);

        DocumentRes result = documentService.createDocument(documentReq, files);
        return ResponseBuilder.ok(result);
    }

    @Operation(summary = "Lấy thông tin document theo ID", description = "Trả về chi tiết document bao gồm danh sách file và trạng thái upload")
    @GetMapping("/{id}")
    public ResponseEntity<Object> getDocument(
            @Parameter(description = "Document ID", required = true) @PathVariable Long id) {

        log.info("Getting document: {}", id);
        DocumentRes result = documentService.getDocumentById(id);
        return ResponseBuilder.ok(result);
    }

    @Operation(summary = "Lấy danh sách file của document", description = "Trả về danh sách file đính kèm với trạng thái upload (PENDING/COMPLETED/FAILED)")
    @GetMapping("/{id}/files")
    public ResponseEntity<Object> getDocumentFiles(
            @Parameter(description = "Document ID", required = true) @PathVariable Long id) {

        log.info("Getting files for document: {}", id);
        List<DocumentFileRes> files = documentService.getFilesByDocumentId(id);
        return ResponseBuilder.ok(files);
    }

    @Operation(summary = "Liên kết document với chứng từ", description = "Tạo DOCUMENT_LINK gắn document vào DOC_HEADER đang Dự thảo / Từ chối. "
            + "linkRole chỉ nhận ATTACHMENT / LEGAL_BASIS; các vai trò khác do luồng duyệt ghi.")
    @PostMapping("/{id}/link")
    public ResponseEntity<Object> linkDocument(
            @Parameter(description = "Document ID", required = true) @PathVariable Long id,
            @Valid @RequestBody DocumentLinkReq req) {

        log.info("Linking document {} to {} #{} with role {}", id, req.getObjectType(), req.getObjectId(),
                req.getLinkRole());
        documentService.linkDocumentByUser(id, req.getObjectType(), req.getObjectId(), req.getLinkRole());
        return ResponseBuilder.okMessage(messageHelper.getMessage("document.link.success"));
    }

    @Operation(summary = "Lấy danh sách document theo object nghiệp vụ", description = "Trả về danh sách document (kèm files) đã liên kết với object, có thể lọc theo linkRole")
    @GetMapping("/by-object")
    public ResponseEntity<Object> getDocumentsByObject(
            @Parameter(description = "Loại object nghiệp vụ, VD: PLAN", required = true) @RequestParam String objectType,
            @Parameter(description = "ID object nghiệp vụ", required = true) @RequestParam Long objectId,
            @Parameter(description = "Vai trò liên kết (tùy chọn)") @RequestParam(required = false) String role) {

        log.info("Getting documents for object {} #{}, role: {}", objectType, objectId, role);
        List<DocumentRes> result = documentService.getDocumentsByObject(objectType, objectId, role);
        return ResponseBuilder.ok(result);
    }

    @Operation(summary = "Xóa document và các file liên quan", description = "Xóa document, các file trong database và MinIO storage")
    @DeleteMapping("/{id}")
    public ResponseEntity<Object> deleteDocument(
            @Parameter(description = "Document ID", required = true) @PathVariable Long id) {

        log.info("Deleting document: {}", id);
        documentService.deleteDocument(id);
        return ResponseBuilder.ok();
    }

    @Operation(summary = "Download/xem file theo File ID",
            description = "Trả về nội dung file (DOCUMENT_FILE). Dùng fileId từ submissionFiles/bctdFiles/attachmentFiles. "
                    + "attachment=true (mặc định) ép trình duyệt tải xuống; attachment=false trả inline để FE nhúng preview (iframe/embed).")
    @GetMapping("/files/{fileId}/download")
    public ResponseEntity<byte[]> downloadFile(
            @Parameter(description = "File ID (DOCUMENT_FILE.FILE_ID)", required = true) @PathVariable Long fileId,
            @Parameter(description = "true = tải xuống (mặc định), false = xem inline")
            @RequestParam(required = false, defaultValue = "true") boolean attachment) {

        return documentService.getFileContentForDownload(fileId)
                .map(dto -> fileResponse(dto.getContent(), dto.getFileName(), attachment))
                .orElse(ResponseEntity.notFound().build());
    }

    @Operation(summary = "Download/xem file theo subPath (MinIO key)",
            description = "Chỉ tải được đường dẫn đang lưu trong trường động (DOC_ATTR / DOC_GRID_ATTR) của chứng từ người dùng xem được; "
                    + "ngoài ra trả 404. attachment=true (mặc định) ép tải xuống; attachment=false trả inline để FE nhúng preview.")
    @GetMapping("/download")
    public ResponseEntity<byte[]> downloadByPath(
            @Parameter(description = "subPath/key MinIO, VD business/documents/2026/07/28/abc.pdf", required = true)
            @RequestParam("path") String path,
            @Parameter(description = "true = tải xuống (mặc định), false = xem inline")
            @RequestParam(required = false, defaultValue = "true") boolean attachment) {

        return documentService.getFileContentByPath(path)
                .map(dto -> fileResponse(dto.getContent(), dto.getFileName(), attachment))
                .orElse(ResponseEntity.notFound().build());
    }

    private ResponseEntity<byte[]> fileResponse(byte[] content, String fileName, boolean attachment) {
        String contentType = ContentTypeUtils.detect(content, fileName);
        ContentDisposition cd = (attachment ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(fileName, StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .contentType(MediaType.parseMediaType(contentType))
                .body(content);
    }
}
