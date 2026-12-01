package com.fis.inventory.controller;

import com.fis.inventory.model.response.DocumentFileRes;
import com.fis.inventory.model.request.DocumentLinkReq;
import com.fis.inventory.model.request.DocumentFilterRequest;
import com.fis.inventory.model.request.DocumentReq;
import com.fis.common.model.request.SearchRequest;
import com.fis.inventory.model.response.DocumentRes;
import com.fis.inventory.service.DocumentService;

import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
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

    @Operation(summary = "Tìm kiếm chứng từ có phân trang (màn Tra cứu chứng từ)")
    @PostMapping("/search")
    public ResponseEntity<Object> searchDocuments(
            @RequestBody SearchRequest<DocumentFilterRequest> request) {
        return ResponseBuilder.ok(documentService.searchDocuments(request));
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

    @Operation(summary = "Liên kết document với một object nghiệp vụ", description = "Tạo bản ghi DOCUMENT_LINK gắn document với object (VD: PLAN, PROJECT_PREP) theo vai trò (linkRole)")
    @PostMapping("/{id}/link")
    public ResponseEntity<Object> linkDocument(
            @Parameter(description = "Document ID", required = true) @PathVariable Long id,
            @Valid @RequestBody DocumentLinkReq req) {

        log.info("Linking document {} to {} #{} with role {}", id, req.getObjectType(), req.getObjectId(),
                req.getLinkRole());
        documentService.linkDocumentToObject(id, req.getObjectType(), req.getObjectId(), req.getLinkRole());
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

    @Operation(summary = "Download file theo File ID", description = "Trả về nội dung file (DOCUMENT_FILE) để tải xuống. Dùng fileId từ submissionFiles/bctdFiles/attachmentFiles.")
    @GetMapping("/files/{fileId}/download")
    public ResponseEntity<byte[]> downloadFile(
            @Parameter(description = "File ID (DOCUMENT_FILE.FILE_ID)", required = true) @PathVariable Long fileId) {

        return documentService.getFileContentForDownload(fileId)
                .map(dto -> {
                    String encodedFileName = URLEncoder.encode(dto.getFileName(), StandardCharsets.UTF_8)
                            .replace("+", "%20");
                    HttpHeaders headers = new HttpHeaders();
                    headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
                    headers.set(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename*=UTF-8''" + encodedFileName);
                    return ResponseEntity.ok()
                            .headers(headers)
                            .body(dto.getContent());
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @Operation(summary = "Download file theo subPath (MinIO key)",
            description = "Truyền subPath/key MinIO (DOCUMENT_FILE.FILE_PATH) để tải trực tiếp, không cần fileId.")
    @GetMapping("/download")
    public ResponseEntity<byte[]> downloadByPath(
            @Parameter(description = "subPath/key MinIO, VD business/documents/2026/07/28/abc.pdf", required = true)
            @RequestParam("path") String path) {

        return documentService.getFileContentByPath(path)
                .map(dto -> {
                    String encodedFileName = URLEncoder.encode(dto.getFileName(), StandardCharsets.UTF_8)
                            .replace("+", "%20");
                    HttpHeaders headers = new HttpHeaders();
                    headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
                    headers.set(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename*=UTF-8''" + encodedFileName);
                    return ResponseEntity.ok().headers(headers).body(dto.getContent());
                })
                .orElse(ResponseEntity.notFound().build());
    }
}
