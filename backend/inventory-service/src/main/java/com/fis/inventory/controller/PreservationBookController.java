package com.fis.inventory.controller;

import com.fis.inventory.dto.PreservationBookDto;
import com.fis.inventory.dto.PreservationLogDto;
import com.fis.inventory.model.request.DocReasonRequest;
import com.fis.inventory.model.request.PinRequest;
import com.fis.inventory.service.impl.PreservationBookDocumentService;
import com.fis.inventory.model.request.PreservationBookRejectRequest;
import com.fis.inventory.model.request.PreservationIncidentRequest;
import com.fis.inventory.model.request.PreservationLogSignRequest;
import com.fis.inventory.model.request.PreservationBookFilterRequest;
import com.fis.inventory.service.PreservationBookService;
import com.fis.inventory.service.PreservationLogService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.Map;


/** API màn "Sổ theo dõi bảo quản" (Mẫu M05-HD) của phân hệ Quản lý chất lượng hàng. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/preservation-book")
@Tag(name = "PreservationBookController", description = "Sổ theo dõi bảo quản (M05-HD)")
public class PreservationBookController {

    private final PreservationBookService preservationBookService;
    private final PreservationLogService preservationLogService;

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm sổ theo dõi bảo quản có phân trang")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<PreservationBookFilterRequest> request) {
        return ResponseBuilder.ok(preservationBookService.search(request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết sổ theo dõi bảo quản")
    public ResponseEntity<Object> getById(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(preservationBookService.getById(id));
    }

    @PostMapping("/create")
    @Operation(summary = "Lập sổ theo dõi bảo quản")
    public ResponseEntity<Object> create(@RequestBody PreservationBookDto dto) {
        return ResponseBuilder.ok(preservationBookService.create(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật sổ theo dõi bảo quản")
    public ResponseEntity<Object> update(@RequestBody PreservationBookDto dto) {
        return ResponseBuilder.ok(preservationBookService.update(dto));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa sổ theo dõi bảo quản (chỉ Dự thảo chưa có ghi chép)")
    public ResponseEntity<Object> delete(@PathVariable("id") Long id) {
        preservationBookService.delete(id);
        return ResponseBuilder.ok();
    }

    @GetMapping("/{id}/logs")
    @Operation(summary = "Nhật ký bảo quản của một sổ (kèm kết quả từng chỉ tiêu)")
    public ResponseEntity<Object> getLogs(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(preservationLogService.getLogs(id));
    }

    @PostMapping("/{id}/logs")
    @Operation(summary = "Thêm một lần ghi chép bảo quản (bìa Dự thảo, hoặc sổ Đã duyệt + Đã mở)")
    public ResponseEntity<Object> addLog(@PathVariable("id") Long id, @RequestBody PreservationLogDto dto) {
        return ResponseBuilder.ok(preservationLogService.addLog(id, dto));
    }

    @PutMapping("/{id}/logs/{logId}")
    @Operation(summary = "Sửa một lần ghi chép bảo quản (chỉ khi bìa Dự thảo)")
    public ResponseEntity<Object> updateLog(@PathVariable("id") Long id, @PathVariable("logId") Long logId,
            @RequestBody PreservationLogDto dto) {
        return ResponseBuilder.ok(preservationLogService.updateLog(id, logId, dto));
    }

    @DeleteMapping("/{id}/logs/{logId}")
    @Operation(summary = "Xóa một lần ghi chép bảo quản (chỉ khi bìa Dự thảo)")
    public ResponseEntity<Object> deleteLog(@PathVariable("id") Long id, @PathVariable("logId") Long logId) {
        preservationLogService.deleteLog(id, logId);
        return ResponseBuilder.ok();
    }

    @PutMapping("/{id}/logs/{logId}/sign")
    @Operation(summary = "Ký số một dòng nhật ký bảo quản (Ký số ngay) — lưu DOC_SIGNATURE, không lưu PIN")
    public ResponseEntity<Object> signLog(@PathVariable("id") Long id, @PathVariable("logId") Long logId,
                                          @RequestBody PreservationLogSignRequest request) {
        return ResponseBuilder.ok(preservationLogService.signLog(id, logId, request == null ? null : request.getPin()));
    }

    @PutMapping("/{id}/logs/{logId}/cancel")
    @Operation(summary = "Hủy ghi chép đã ký (bắt buộc lý do ≤ 1000 ký tự) — dòng chuyển Đã hủy, chỉ còn Xem")
    public ResponseEntity<Object> cancelLog(@PathVariable("id") Long id, @PathVariable("logId") Long logId,
                                            @RequestBody DocReasonRequest request) {
        return ResponseBuilder.ok(preservationLogService.cancelLog(id, logId, request == null ? null : request.getReason()));
    }

    @PutMapping("/{id}/logs/{logId}/incident")
    @Operation(summary = "Nhập kết quả xử lý sự cố của dòng nhật ký có sự cố, chưa hủy — dòng chuyển Đã xử lý",
            description = "Body: incidentScope IN_AUTHORITY/OUT_AUTHORITY · incidentSubmitForm TO_TRINH/CONG_VAN (khi "
                    + "OUT_AUTHORITY) · incidentHandling ≤ 1000 ký tự · documentIds = toàn bộ file đính kèm (đã upload "
                    + "qua /documents/upload); id không còn trong danh sách bị gỡ.")
    public ResponseEntity<Object> saveIncident(@PathVariable("id") Long id, @PathVariable("logId") Long logId,
                                               @RequestBody PreservationIncidentRequest request) {
        return ResponseBuilder.ok(preservationLogService.saveIncident(id, logId, request));
    }

    @GetMapping("/decisions")
    @Operation(summary = "Ô Số quyết định nhập của trang bìa — QĐ nhập + từng dòng hàng (tự điền Loại hàng, Tên hàng)")
    public ResponseEntity<Object> getDecisions() {
        return ResponseBuilder.ok(preservationBookService.getDecisionGoods());
    }

    @GetMapping("/contracts")
    @Operation(summary = "Ô Số hợp đồng của trang bìa — hợp đồng + từng dòng hàng (tự điền Loại hàng, Tên hàng, Mùa vụ, Năm SX, Xuất xứ)")
    public ResponseEntity<Object> getContracts() {
        return ResponseBuilder.ok(preservationBookService.getContractGoods());
    }

    @GetMapping("/criteria")
    @Operation(summary = "Chỉ tiêu nạp vào modal Ghi chép theo Loại hàng + Tên hàng + Loại kiểm tra")
    public ResponseEntity<Object> getCriteria(
            @RequestParam(value = "goodsCategoryId", required = false) Long goodsCategoryId,
            @RequestParam(value = "goodsId", required = false) Long goodsId,
            @RequestParam(value = "checkType", required = false) String checkType) {
        return ResponseBuilder.ok(preservationLogService.getCriteria(goodsCategoryId, goodsId, checkType));
    }

    @PutMapping("/{id}/close")
    @Operation(summary = "Đóng sổ (Đã mở -> Đã đóng)")
    public ResponseEntity<Object> close(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(preservationBookService.close(id));
    }

    @PutMapping("/{id}/reopen")
    @Operation(summary = "Mở lại sổ (Đã đóng -> Đã mở); chặn nếu đã có sổ khác đang mở cùng vị trí + mặt hàng")
    public ResponseEntity<Object> reopen(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(preservationBookService.reopen(id));
    }

    @PutMapping("/{id}/submit")
    @Operation(summary = "Gửi duyệt sổ (DuThao/TuChoi -> ChoDuyet; gửi bên ngoài -> DaDuyet)")
    public ResponseEntity<Object> submit(
            @PathVariable("id") Long id,
            @RequestBody(required = false) PreservationBookDto dto) {
        return ResponseBuilder.ok(preservationBookService.submit(id, dto));
    }

    @PutMapping("/{id}/approve")
    @Operation(summary = "Phê duyệt = ký số bước đang giao cho mình (bắt buộc mã PIN); đủ 4 chân ký -> DaDuyet",
            description = "Body {\"pin\": \"...\"} — chỉ kiểm không rỗng, như nhập/xuất. Sổ trình trước 17/10/2026 "
                    + "(không có bước ký) duyệt thẳng như cũ.")
    public ResponseEntity<Object> approve(@PathVariable("id") Long id,
                                          @RequestBody(required = false) PinRequest request) {
        return ResponseBuilder.ok(preservationBookService.approve(id, request == null ? null : request.getPin()));
    }

    @GetMapping("/{id}/render")
    @Operation(summary = "Xem văn bản sổ (mẫu M05-HD, PDF)",
            description = "Ký trong hệ thống: bản ký tới cấp mới nhất (Đã duyệt = file ký cuối cùng). Gửi duyệt bên "
                    + "ngoài: file scan đã tải lên. Dự thảo / Từ chối: sinh từ mẫu bằng dữ liệu hiện tại. "
                    + "attachment=true để tải xuống.")
    public ResponseEntity<byte[]> render(@PathVariable("id") Long id,
                                         @RequestParam(value = "attachment", defaultValue = "false") boolean attachment) {
        PreservationBookDocumentService.RenderedFile file = preservationBookService.render(id);
        String fileName = file.fileName() == null ? "so-theo-doi-bao-quan.pdf" : file.fileName();
        ContentDisposition disposition = (attachment ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(fileName, StandardCharsets.UTF_8).build();
        MediaType type = fileName.toLowerCase().endsWith(".pdf")
                ? MediaType.APPLICATION_PDF : MediaType.APPLICATION_OCTET_STREAM;
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(type)
                .body(file.content());
    }

    @PostMapping("/preview")
    @Operation(summary = "Xem văn bản theo dữ liệu đang nhập trên form (PDF)",
            description = "Thêm mới / Chỉnh sửa: sinh từ mẫu M05-HD bằng dữ liệu form gửi lên — không validate, không lưu; "
                    + "ô trống in \"……\" (So-bao-quan.md dòng 129).")
    public ResponseEntity<byte[]> preview(@RequestBody(required = false) PreservationBookDto dto) {
        PreservationBookDocumentService.RenderedFile file = preservationBookService.preview(dto);
        String fileName = file.fileName() == null ? "so-theo-doi-bao-quan.pdf" : file.fileName();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(fileName, StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.APPLICATION_PDF)
                .body(file.content());
    }

    @GetMapping("/{id}/signer-plan")
    @Operation(summary = "4 bước ký + người mặc định (người giữ vai ở kho của sổ) + người chọn được",
            description = "Chỉ sổ Dự thảo. Bước Thủ kho mặc định là thủ kho của điểm kho.")
    public ResponseEntity<Object> signerPlan(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(preservationBookService.signerPlan(id));
    }

    @PutMapping("/{id}/signers")
    @Operation(summary = "Lưu người ký thay theo bước (stepKey -> username)",
            description = "Bước bỏ trống hoặc chọn trùng người mặc định = bỏ chọn. Trả lại kế hoạch ký sau khi lưu.")
    public ResponseEntity<Object> saveSigners(@PathVariable("id") Long id,
                                              @RequestBody(required = false) Map<String, String> choices) {
        return ResponseBuilder.ok(preservationBookService.saveSigners(id, choices == null ? Map.of() : choices));
    }

    @PutMapping("/{id}/reject")
    @Operation(summary = "Từ chối sổ (ChoDuyet -> TuChoi), bắt buộc có lý do")
    public ResponseEntity<Object> reject(
            @PathVariable("id") Long id,
            @RequestBody PreservationBookRejectRequest request) {
        return ResponseBuilder.ok(preservationBookService.reject(id, request == null ? null : request.getReason()));
    }

    @GetMapping("/stock-info")
    @Operation(summary = "Dữ liệu tự điền trang bìa sổ theo nút kho Lô/Ngăn đã chọn")
    public ResponseEntity<Object> getStockInfo(@RequestParam("warehouseId") Long warehouseId) {
        return ResponseBuilder.ok(preservationBookService.getStockInfo(warehouseId));
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất danh sách sổ theo dõi bảo quản ra Excel (theo điều kiện lọc, không phân trang)")
    public ResponseEntity<byte[]> exportList(
            @RequestBody SearchRequest<PreservationBookFilterRequest> request) {
        byte[] content = preservationBookService.exportList(request);
        return ResponseEntity.ok()
                // Thiếu Content-Disposition thì file tải về mang tên endpoint và không có đuôi .xlsx.
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"DANH-SACH-SO-THEO-DOI-BAO-QUAN.xlsx\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(content);
    }

    @PostMapping("/diary-export")
    @Operation(summary = "Xuất Excel nhật ký bảo quản dữ liệu 2 cấp ghép phẳng")
    public ResponseEntity<byte[]> exportDiary(
            @RequestBody SearchRequest<PreservationBookFilterRequest> request) {
        byte[] content = preservationBookService.exportDiary(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"nhat-ky-bao-quan.xlsx\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(content);
    }

    @PostMapping("/diary-export-pdf")
    @Operation(summary = "Xuất PDF nhật ký bảo quản dữ liệu 2 cấp ghép phẳng")
    public ResponseEntity<byte[]> exportDiaryPdf(
            @RequestBody SearchRequest<PreservationBookFilterRequest> request) {
        byte[] content = preservationBookService.exportDiaryPdf(request);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"nhat-ky-bao-quan.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(content);
    }

    @GetMapping("/{id}/doc-history")
    @Operation(summary = "Lịch sử biên bản/phiếu của một lô hàng (Bảng cấp 2 màn Tra cứu nhật ký bảo quản)")
    public ResponseEntity<Object> getDocHistory(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(preservationBookService.getDocHistory(id));
    }
}
