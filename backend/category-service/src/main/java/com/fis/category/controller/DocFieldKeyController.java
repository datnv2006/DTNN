package com.fis.category.controller;

import com.fis.category.dto.DocFieldKeyDto;
import com.fis.category.model.request.DocFieldKeyFilterRequest;
import com.fis.category.service.DocFieldKeyService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Từ điển trường toàn hệ thống ({@code DOC_FIELD_KEY}) — màn "Danh mục → Từ điển trường".
 *
 * @author system
 * @since 2026-09-22
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/doc-field-key")
@Tag(name = "DocFieldKeyController", description = "Quản lý Từ điển trường toàn hệ thống")
public class DocFieldKeyController {

    private final DocFieldKeyService docFieldKeyService;
    private final MessageHelper messageHelper;

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết theo ID")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(docFieldKeyService.getDocFieldKeyById(id));
    }

    @GetMapping("/by-key/{fieldKey}")
    @Operation(summary = "Lấy chi tiết theo mã khoá (FIELD_KEY)")
    public ResponseEntity<Object> getByKey(@PathVariable String fieldKey) {
        return ResponseBuilder.ok(docFieldKeyService.getDocFieldKeyByKey(fieldKey));
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm (phân trang) — khoá/nhãn, kiểu dữ liệu và trạng thái")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<DocFieldKeyFilterRequest> request) {
        return ResponseBuilder.ok(docFieldKeyService.searchDocFieldKeys(request));
    }

    @GetMapping("/summary")
    @Operation(summary = "Số liệu chân bảng: tổng số khoá")
    public ResponseEntity<Object> summary() {
        return ResponseBuilder.ok(docFieldKeyService.getSummary());
    }

    @GetMapping("/{id}/used-by")
    @Operation(summary = "Danh sách loại chứng từ đang dùng khoá này (popup \"Dùng ở\")")
    public ResponseEntity<Object> usedBy(@PathVariable Long id) {
        return ResponseBuilder.ok(docFieldKeyService.getUsedBy(id));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm khoá mới")
    public ResponseEntity<Object> create(@RequestBody DocFieldKeyDto dto) {
        return ResponseBuilder.ok(docFieldKeyService.addNewDocFieldKey(dto),
                messageHelper.getMessage("docFieldKey.create.success"));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật khoá trường")
    public ResponseEntity<Object> update(@RequestBody DocFieldKeyDto dto) {
        return ResponseBuilder.ok(docFieldKeyService.updateDocFieldKey(dto),
                messageHelper.getMessage("docFieldKey.update.success"));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Ngừng hiệu lực khoá chưa được chứng từ sử dụng")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        docFieldKeyService.deleteDocFieldKey(id);
        return ResponseBuilder.okMessage(messageHelper.getMessage("docFieldKey.delete.success"));
    }
}
