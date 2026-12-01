package com.business.common.controller;

import com.business.common.dto.ApDomainDto;
import com.business.common.model.request.ApDomainFilterRequest;
import com.business.common.service.ApDomainService;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.ZoneId;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;

/**
 * CRUD danh mục dùng chung {@code AP_DOMAIN}.
 *
 * <p>Đặt trong {@code common} vì AP_DOMAIN là bảng dùng chung — trước đây entity + repository bị
 * nhân bản ở 4 service, nay gộp về một bản duy nhất.</p>
 *
 * <p><b>Chỉ bật ở ĐÚNG MỘT service</b> qua {@code ap-domain.api.enabled=true} (hiện là
 * category-service, đúng quyền sở hữu ghi trong CLAUDE.md §1b). Mọi service đều component-scan
 * {@code com.business.common} nên không gate thì 4 service cùng lộ {@code /ap-domain/*} — 4 cửa vào
 * một bảng, khó phân quyền. Ngoài ra chỉ category-service có message key {@code apDomain.*}, service
 * khác bật sẽ trả về tên key thô thay vì câu thông báo.</p>
 *
 * @author system
 * @since 2025-01-30
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/ap-domain")
@ConditionalOnProperty(prefix = "ap-domain.api", name = "enabled", havingValue = "true")
@Tag(name = "ApDomainController", description = "Quản lý danh mục ApDomain")
public class ApDomainController {

    private final ApDomainService apDomainService;

    @PostMapping("/create")
    @Operation(summary = "Thêm mới")
    public ResponseEntity<Object> createApDomain(@RequestBody ApDomainDto apDomainDto) {
        return ResponseBuilder.ok(apDomainService.addNewApDomain(apDomainDto));
    }

    @GetMapping("/all")
    @Operation(summary = "Lấy tất cả")
    public ResponseEntity<Object> getAllApDomains(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseBuilder.ok(apDomainService.getAllApDomains(page, size));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa")
    public ResponseEntity<Object> deleteApDomain(@PathVariable Long id) {
        apDomainService.deleteApDomain(id);
        return ResponseBuilder.ok("Xóa thành công");
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật")
    public ResponseEntity<Object> updateApDomain(@RequestBody ApDomainDto apDomainDto) {
        return ResponseBuilder.ok(apDomainService.updateApDomain(apDomainDto));
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm")
    public ResponseEntity<Object> searchApDomains(@RequestBody SearchRequest<ApDomainFilterRequest> request) {
        return ResponseBuilder.ok(apDomainService.searchApDomains(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết")
    public ResponseEntity<Object> getApDomainById(@PathVariable Long id) {
        return ResponseBuilder.ok(apDomainService.getApDomainById(id));
    }

    @GetMapping("/by-type")
    @Operation(summary = "Lấy danh sách theo type và status")
    public ResponseEntity<Object> getApDomainsByTypeAndStatus(
            @RequestParam String type,
            @RequestParam(defaultValue = "1") Integer status) {
        return ResponseBuilder.ok(apDomainService.getApDomainsByTypeAndStatus(type, status));
    }

    @GetMapping("/by-type-active")
    @Operation(summary = "Lấy danh sách hoạt động theo type")
    public ResponseEntity<Object> getActiveApDomainsByType(@RequestParam String type) {
        return ResponseBuilder.ok(apDomainService.getActiveApDomainsByType(type));
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất dữ liệu ra Excel")
    public ResponseEntity<byte[]> exportExcel(@RequestBody SearchRequest<ApDomainFilterRequest> request) {
        PageableResponse<ApDomainDto> allData = apDomainService.searchApDomains(request);
        byte[] excelData = apDomainService.exportApDomainToExcel(allData.getContent());
        HttpHeaders headers = new HttpHeaders();
        DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        String today = LocalDate.now(ZoneId.systemDefault()).format(dateFormatter);
        String filename = "ap-domain-" + today + ".xlsx";

        headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename);
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentLength(excelData.length);

        return new ResponseEntity<>(excelData, headers, HttpStatus.OK);
    }

    @DeleteMapping("/delete-many")
    @Operation(summary = "Xóa nhiều")
    public ResponseEntity<Object> deleteMany(@RequestBody Long[] ids) {
        apDomainService.deleteMany(Arrays.asList(ids));
        return ResponseBuilder.ok("Xóa nhiều thành công");
    }
}
