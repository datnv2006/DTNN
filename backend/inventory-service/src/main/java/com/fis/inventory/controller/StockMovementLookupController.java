package com.fis.inventory.controller;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.inventory.model.request.StockMovementFilterRequest;
import com.fis.inventory.service.StockMovementLookupService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/stock-movement-lookup")
@Tag(name = "StockMovementLookup", description = "Tra cứu lịch sử biến động hàng — chỉ đọc")
public class StockMovementLookupController {
    private final StockMovementLookupService service;
    @PostMapping("/search")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<StockMovementFilterRequest> request) {
        return ResponseBuilder.ok(service.search(request));
    }
    @GetMapping("/{id}/documents")
    public ResponseEntity<Object> documents(@PathVariable Long id) { return ResponseBuilder.ok(service.documents(id)); }
    @PostMapping("/export")
    public ResponseEntity<byte[]> export(@RequestBody SearchRequest<StockMovementFilterRequest> request) {
        return file(service.export(request), "tra_cuu_lich_su_bien_dong_hang.xlsx");
    }
    @GetMapping("/{id}/documents/export")
    public ResponseEntity<byte[]> exportDocuments(@PathVariable Long id) {
        return file(service.exportDocuments(id), "bo-chung-tu-" + id + ".xlsx");
    }
    private ResponseEntity<byte[]> file(byte[] content, String filename) {
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(content);
    }
}
