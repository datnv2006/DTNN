package com.fis.inventory.service;

import com.fis.inventory.model.response.DocumentFileRes;
import com.fis.inventory.model.request.DocumentFilterRequest;
import com.fis.inventory.model.request.DocumentReq;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.inventory.model.response.DocumentRes;
import com.fis.inventory.model.response.FileDownloadDto;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Optional;

/**
 * Service interface cho quản lý Document
 * 
 * @author Auto-generated
 * @since 06/02/2026
 */
public interface DocumentService {

    /**
     * Tạo document mới với file đính kèm
     * 
     * @param req   Request DTO
     * @param files Danh sách file đính kèm
     * @return Document đã tạo
     */
    DocumentRes createDocument(DocumentReq req, List<MultipartFile> files);

    /**
     * Upload file lên MinIO bất đồng bộ và cập nhật DocumentFile
     * 
     * @param fileId ID của DocumentFile
     * @param file   File cần upload
     */
    void uploadFileAsync(Long fileId, MultipartFile file);

    /**
     * Lấy document theo ID
     * 
     * @param id Document ID
     * @return Document response
     */
    DocumentRes getDocumentById(Long id);

    /**
     * Update the description associated with a document.
     *
     * @param documentId Document ID
     * @param description description content, or null to clear it
     */
    void updateDocumentDescription(Long documentId, String description);

    /**
     * Tìm kiếm chứng từ có phân trang — nguồn cho màn "Tra cứu chứng từ".
     *
     * @param request bộ lọc + phân trang + sắp xếp
     * @return trang kết quả, mỗi dòng kèm danh sách tệp đính kèm
     */
    PageableResponse<DocumentRes> searchDocuments(SearchRequest<DocumentFilterRequest> request);

    /**
     * Xóa document và các file liên quan
     * 
     * @param id Document ID
     */
    void deleteDocument(Long id);

    /**
     * Xóa file riêng lẻ theo file ID
     * 
     * @param fileId File ID (DocumentFile)
     */
    void deleteFile(Long fileId);

    /**
     * Lấy danh sách file theo document ID
     * 
     * @param documentId Document ID
     * @return Danh sách file
     */
    List<DocumentFileRes> getFilesByDocumentId(Long documentId);

    /**
     * Liên kết document với object (VD: ProcurementPlan)
     * 
     * @param documentId Document ID
     * @param objectType Loại object (VD: "PROCUREMENT_PLAN")
     * @param objectId   ID của object
     * @param linkRole   Vai trò của link (VD: "ATTACHMENT", "APPROVAL_FILE")
     */
    void linkDocumentToObject(Long documentId, String objectType, Long objectId, String linkRole);

    /**
     * Upload document và liên kết với object (helper method tiện dụng)
     * 
     * @param files        Danh sách file cần upload
     * @param documentName Tên document
     * @param documentType Loại document
     * @param objectType   Loại object
     * @param objectId     Object ID
     * @param linkRole     Link role
     * @return Document đã tạo, hoặc null nếu files rỗng
     */
    DocumentRes uploadAndLinkDocument(List<MultipartFile> files, String documentName,
            String documentType, String objectType,
            Long objectId, String linkRole);

    /**
     * Copy document và các file liên quan (Tạo bản ghi mới trỏ đến file vật lý cũ
     * hoặc copy file)
     *
     * @param sourceDocumentId ID document gốc
     * @return Document đã copy
     */
    DocumentRes copyDocument(Long sourceDocumentId, List<Long> fileIdsToDelete);

    /**
     * Lấy nội dung file để download theo file ID (DocumentFile.fileId).
     * Dùng cho endpoint GET /documents/files/{fileId}/download.
     *
     * @param fileId FILE_ID trong bảng DOCUMENT_FILE
     * @return Optional chứa content + fileName nếu tìm thấy và file đã upload lên storage
     */
    Optional<FileDownloadDto> getFileContentForDownload(Long fileId);

    /**
     * Lấy nội dung file để tải xuống theo subPath (MinIO key) — không cần tra DB.
     * @param path subPath/key trong MinIO (VD business/documents/2026/07/28/abc.pdf)
     * @return Optional chứa content + fileName (suy từ đoạn cuối path) nếu đọc được
     */
    Optional<FileDownloadDto> getFileContentByPath(String path);

    /**
     * Xóa nhiều file theo danh sách fileId (MinIO + DB)
     *
     * @param fileIds Danh sách FILE_ID trong bảng DOCUMENT_FILE
     */
    void deleteFiles(List<Long> fileIds);

    /**
     * Lấy danh sách file theo object (DocumentLink) và role.
     *
     * @param objectType Loại object (VD: "PROJECT_PREP")
     * @param objectId   ID object
     * @param linkRole   Vai trò link (VD: "APPROVAL_DECISION_FILE", "ATTACHMENT_FILE")
     * @return Danh sách file
     */
    List<DocumentFileRes> getFilesByObjectAndRole(String objectType, Long objectId, String linkRole);

    /**
     * Lấy danh sách document (kèm files) đã liên kết với một object nghiệp vụ.
     *
     * @param objectType Loại object (VD: "PLAN")
     * @param objectId   ID object
     * @param linkRole   Vai trò link, có thể null để lấy tất cả role
     * @return Danh sách document đã liên kết
     */
    List<DocumentRes> getDocumentsByObject(String objectType, Long objectId, String linkRole);
}
