package com.fis.category.controller;

import com.fis.category.dto.WfDraftDto;
import com.fis.category.model.request.WfDraftDeployRequest;
import com.fis.category.model.request.WfDraftFilterRequest;
import com.fis.category.service.WfDraftDeployService;
import com.fis.category.service.WfDraftService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Thiết kế quy trình BPMN — lưu / đọc / tìm kiếm bản thiết kế.
 *
 * <p>Đồng bộ vào engine đi qua {@code POST /wf-draft/deploy} (đặt {@code PUBLISHED}), KHÔNG gọi thẳng
 * {@code /bpm/deploy} của bpm-client — đường đó nạp được nhưng không ai cập nhật trạng thái bản thiết kế.
 *
 * @author system
 * @since 2026-08-20
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/wf-draft")
@Tag(name = "WfDraftController", description = "Thiết kế quy trình BPMN")
public class WfDraftController {

    private final WfDraftService wfDraftService;
    private final WfDraftDeployService wfDraftDeployService;

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm quy trình (phân trang, không kèm nội dung XML)")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<WfDraftFilterRequest> request) {
        return ResponseBuilder.ok(wfDraftService.searchWfDrafts(request));
    }

    @GetMapping("/all-active")
    @Operation(summary = "Danh sách gọn quy trình còn hiệu lực (không phân trang)")
    public ResponseEntity<Object> getAllActive() {
        return ResponseBuilder.ok(wfDraftService.getAllActive());
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới quy trình (báo lỗi nếu processKey đã tồn tại)")
    public ResponseEntity<Object> create(@RequestBody WfDraftDto dto) {
        return ResponseBuilder.ok(wfDraftService.addNewWfDraft(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Lưu quy trình theo processKey — tạo mới nếu chưa có (upsert). Designer dùng đường này")
    public ResponseEntity<Object> update(@RequestBody WfDraftDto dto) {
        return ResponseBuilder.ok(wfDraftService.upsertWfDraft(dto));
    }

    @PostMapping("/deploy")
    @Operation(summary = "Đồng bộ bản thiết kế ĐÃ LƯU vào engine, đặt trạng thái PUBLISHED")
    public ResponseEntity<Object> deploy(@RequestBody WfDraftDeployRequest request) {
        return ResponseBuilder.ok(wfDraftDeployService.deploy(request));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa quy trình + object XML trên MinIO")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        wfDraftService.deleteWfDraft(id);
        return ResponseBuilder.ok("Xóa thành công");
    }

    @GetMapping("/by-process-key")
    @Operation(summary = "Chi tiết theo processKey, KÈM nội dung BPMN XML")
    public ResponseEntity<Object> getByProcessKey(@RequestParam("processKey") String processKey) {
        return ResponseBuilder.ok(wfDraftService.getWfDraftByProcessKey(processKey));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết theo id, KÈM nội dung BPMN XML")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(wfDraftService.getWfDraftById(id));
    }
}
