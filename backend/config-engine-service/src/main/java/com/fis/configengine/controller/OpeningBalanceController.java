package com.fis.configengine.controller;

import com.fis.configengine.model.request.OpeningBalanceSaveRequest;
import com.fis.configengine.service.OpeningBalanceService;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

/** Hệ thống › Số dư khởi tạo — tồn đầu tại ngày bắt đầu dùng phần mềm, nhập một lần rồi chốt. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/opening-balance")
@Tag(name = "OpeningBalanceController", description = "Số dư khởi tạo (so-du-khoi-tao.md)")
public class OpeningBalanceController {

    private final OpeningBalanceService service;

    @GetMapping
    @Operation(summary = "Mốc khởi tạo, trạng thái chốt và các dòng số dư")
    public ResponseEntity<Object> get() {
        return ResponseBuilder.ok(service.get());
    }

    @GetMapping("/options")
    @Operation(summary = "Vị trí kho (Điểm kho → Nhà kho → Ngăn → Lô) và mặt hàng DTQG")
    public ResponseEntity<Object> options() {
        return ResponseBuilder.ok(service.options());
    }

    @PutMapping
    @Operation(summary = "Lưu cả màn (thay toàn bộ dòng) — chỉ khi chưa chốt",
            description = "Dòng đã lưu mà không gửi lên là xóa. Sai một dòng là chặn cả lần lưu; lỗi từng dòng trong message.")
    public ResponseEntity<Object> save(@RequestBody OpeningBalanceSaveRequest request) {
        return ResponseBuilder.ok(service.save(request));
    }

    @PostMapping("/lock")
    @Operation(summary = "Chốt số dư khởi tạo — một chiều, sau đó không sửa, không nhập thêm")
    public ResponseEntity<Object> lock() {
        return ResponseBuilder.ok(service.lock());
    }

    @GetMapping("/template")
    @Operation(summary = "Tải file mẫu nhập số dư (mau-so-du-khoi-tao.xlsx)")
    public ResponseEntity<byte[]> template() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("mau-so-du-khoi-tao.xlsx", StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(service.template());
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Đọc file Excel số dư (chưa ghi)",
            description = "Thay toàn bộ dòng trên lưới; kiểm như khi Lưu (gồm chặn vượt tích lượng m²). Bấm Lưu mới ghi.")
    public ResponseEntity<Object> importFile(@RequestPart("file") MultipartFile file) {
        return ResponseBuilder.ok(service.importFile(file));
    }
}
