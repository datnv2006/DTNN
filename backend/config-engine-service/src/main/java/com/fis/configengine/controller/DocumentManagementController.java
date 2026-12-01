package com.fis.configengine.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.configengine.model.request.DocumentManagementFilterRequest;
import com.fis.configengine.service.DocumentManagementService;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API danh sách Quản lý văn bản. URL cuối {@code /config-engine/api/document-management/...}.
 *
 * <p>Chỉ đọc: lập / sửa / xóa / gửi duyệt dùng {@code /business-minutes} (form chứng từ động). Duyệt / Từ chối do QLVB gọi
 * {@code POST /qlvb/callback}. Phân trang 1-based trong {@code pagination.page}.</p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/document-management")
@Tag(name = "DocumentManagementController", description = "Danh sách Quản lý văn bản (QDNH + QDXH)")
public class DocumentManagementController {

    private final DocumentManagementService documentManagementService;

    @PostMapping("/search")
    @Operation(summary = "Danh sách văn bản",
            description = "Tìm nhanh theo Số văn bản / Trích yếu + lọc nâng cao. Gộp quyết định nhập (QDNH) và xuất (QDXH).")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<DocumentManagementFilterRequest> request) {
        return ResponseBuilder.ok(documentManagementService.search(request));
    }

    @GetMapping("/don-vi")
    @Operation(summary = "Đơn vị ban hành đã dùng — gợi ý cho bộ lọc")
    public ResponseEntity<Object> listDonVi() {
        return ResponseBuilder.ok(documentManagementService.listDonViBanHanh());
    }
}
