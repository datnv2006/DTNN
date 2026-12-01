package com.fis.category.controller;

import com.fis.category.dto.WfColumnSetDto;
import com.fis.category.service.WfColumnSetService;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Bộ cột danh sách của bước quy trình — thay {@code BY_STEP} viết cứng ở FE
 * ({@code components/workflow/list-columns.ts}).
 *
 * <p>BPMN giữ MÃ bộ cột ({@code flowable:property columnSet}); runner gọi endpoint này để lấy tập
 * cột thật. Đổi cột hiển thị = sửa dữ liệu, KHÔNG build lại FE.
 *
 * @author system
 * @since 2026-08-21
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/wf-column-set")
@Tag(name = "WfColumnSetController", description = "Bộ cột danh sách của bước quy trình")
public class WfColumnSetController {

    private final WfColumnSetService wfColumnSetService;

    @GetMapping("/all-active")
    @Operation(summary = "Toàn bộ bộ cột còn hiệu lực, kèm cột — runner nạp một lượt rồi cache")
    public ResponseEntity<Object> getAllActive() {
        return ResponseBuilder.ok(wfColumnSetService.getAllActive());
    }

    @GetMapping("/{setCode}")
    @Operation(summary = "Chi tiết theo mã bộ cột, kèm danh sách cột đã sắp thứ tự")
    public ResponseEntity<Object> getBySetCode(@PathVariable("setCode") String setCode) {
        return ResponseBuilder.ok(wfColumnSetService.getBySetCode(setCode));
    }

    @PostMapping("/upsert")
    @Operation(summary = "Thêm mới hoặc ghi đè theo setCode — ghi đè thay TOÀN BỘ danh sách cột")
    public ResponseEntity<Object> upsert(@RequestBody WfColumnSetDto dto) {
        return ResponseBuilder.ok(wfColumnSetService.upsert(dto));
    }

    @DeleteMapping("/delete/{setCode}")
    @Operation(summary = "Xóa bộ cột + toàn bộ cột con")
    public ResponseEntity<Object> delete(@PathVariable("setCode") String setCode) {
        wfColumnSetService.deleteBySetCode(setCode);
        return ResponseBuilder.ok(null);
    }
}
