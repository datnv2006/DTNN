package com.fis.configengine.controller;

import com.fis.configengine.dto.DocCrossRefDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.file.util.ContentTypeUtils;
import com.fis.configengine.dto.DocRenderedFileDto;
import com.fis.configengine.model.request.DocFieldOptionBatchRequest;
import com.fis.configengine.model.request.DocFinishRequest;
import com.fis.configengine.model.request.DocReasonRequest;
import com.fis.configengine.model.request.DocHeaderFilterRequest;
import com.fis.configengine.model.request.DocSaveAndSubmitRequest;
import com.fis.configengine.model.request.DocStartBranchRequest;
import com.fis.configengine.model.request.DocSubmitRequestDto;
import com.fis.configengine.model.request.DocRefLinkRequest;
import com.fis.configengine.model.request.PinRequest;
import com.fis.configengine.service.DocHeaderService;
import com.fis.configengine.service.DocTemplateRenderService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * API Biên bản nhập/xuất hàng (bước "Lập biên bản").
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/business-minutes")
@Tag(name = "BusinessMinutesController", description = "Quản lý biên bản nhập/xuất hàng")
public class DocHeaderController {

    private static final String XLSX_MEDIA_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final DocHeaderService docHeaderService;
    /** Người được giao bước ký đang mở xem/ký được chứng từ ngoài phạm vi dữ liệu kho (BBGN ĐCNB ký 2 điểm kho). */
    private final com.fis.configengine.service.approval.DocAssignedSignerAccess signerAccess;
    private final com.fis.configengine.service.approval.DocApprovalMethodService approvalMethods;

    @GetMapping("/approval-methods")
    @Operation(summary = "Hình thức gửi duyệt / ký số được phép của loại chứng từ",
            description = "Luật ACTION_POLICY.approvalMethods ∩ hình thức đang khả dụng. Có id thì đánh giá applyWhen theo "
                    + "chứng từ đó (docTypeCode lấy từ chứng từ). QLVB (EXT_SIGN_ENDPOINT) ⇒ submitModes=[EXT_SYSTEM, EXTERNAL] (EXTERNAL = dự phòng luôn có).")
    public ResponseEntity<Object> approvalMethods(@RequestParam(value = "docTypeCode", required = false) String docTypeCode,
                                                  @RequestParam(value = "id", required = false) Long id) {
        return ResponseBuilder.ok(signerAccess.read(id, () -> approvalMethods.resolve(docTypeCode, id)));
    }
    private final com.fis.configengine.service.quality.QualityNumberReservation qualityNumbers;

    @PostMapping("/reserve-number")
    public ResponseEntity<Object> reserveQualityNumber(@RequestBody com.fis.configengine.service.quality.QualityNumberReservation.Request request) {
        return ResponseBuilder.ok(qualityNumbers.reserve(request));
    }
    private final com.fis.configengine.service.DocPreviewContentService previewContent;

    @GetMapping("/{id}/preview-content")
    public ResponseEntity<Object> previewContent(@PathVariable Long id) {
        return ResponseBuilder.ok(signerAccess.read(id, () -> previewContent.get(id)));
    }

    @PutMapping("/{id}/preview-content")
    public ResponseEntity<Object> savePreviewContent(@PathVariable Long id,
            @RequestBody com.fis.configengine.model.request.DocPreviewContentRequest request) {
        return ResponseBuilder.ok(previewContent.save(id, request));
    }
    private final DocTemplateRenderService docTemplateRenderService;
    private final com.fis.configengine.service.DocFormRenderService docFormRenderService;
    private final com.fis.configengine.service.DocFieldOptionService docFieldOptionService;
    private final com.fis.configengine.service.DocLookupService docLookupService;
    private final com.fis.configengine.service.DocGridRowSourceService docGridRowSourceService;
    private final com.fis.configengine.service.DocHandoverDossierService docHandoverDossierService;
    private final com.fis.configengine.service.DocGridImportService docGridImportService;
    private final com.fis.configengine.service.DocGridSerialService docGridSerialService;
    private final com.fis.configengine.service.DocTypePolicyService docTypePolicyService;
    private final com.fis.configengine.service.DocRefLinkService docRefLinkService;

    @GetMapping("/render")
    @Operation(summary = "Lấy khung form và dữ liệu chứng từ (kèm giá trị nếu có id hoặc key)",
            description = "Khi không có id: chỉ trả về khung cấu hình trường của DocType để vẽ form trắng. "
                    + "Khi có id hoặc key: tìm bản ghi DocHeader tương ứng để điền sẵn giá trị vào các trường.")
    public ResponseEntity<Object> getFormRender(
            @RequestParam("code") String code,
            @RequestParam(value = "id", required = false) Long id,
            @RequestParam(value = "key", required = false) String key,
            @Parameter(description = "Hình thức của luồng đang mở (METHOD) — để trả nhãn ô theo hình thức khi form chưa có bản ghi")
            @RequestParam(value = "method", required = false) String method,
            @Parameter(description = "Chiều IMPORT/EXPORT của luồng đang mở")
            @RequestParam(value = "direction", required = false) String direction) {
        Map<String, String> context = new java.util.HashMap<>();
        if (method != null && !method.isBlank()) {
            context.put("METHOD", method.trim());
        }
        if (direction != null && !direction.isBlank()) {
            context.put("DIRECTION", direction.trim().toUpperCase(java.util.Locale.ROOT));
        }
        return ResponseBuilder.ok(signerAccess.read(id, () -> docFormRenderService.renderForm(code, id, key, context)));
    }

    @PostMapping("/lookup")
    @Operation(summary = "Lấy dữ liệu ngoài để điền form (DOC_TYPE_LOOKUP)",
            description = "Nhập/đổi trường kích hoạt ⇒ gọi điểm kết nối cấu hình ở DOC_TYPE_LOOKUP.ENDPOINT_CODE rồi trả "
                    + "FIELD_KEY → giá trị theo DOC_TYPE_LOOKUP_MAP. Không nhận URL/mã điểm kết nối từ client; "
                    + "fillMode trả kèm để FE quyết định ghi đè hay chỉ điền ô trống.")
    public ResponseEntity<Object> lookup(@RequestBody com.fis.configengine.model.request.DocLookupRequest request) {
        return ResponseBuilder.ok(docLookupService.execute(request));
    }

    @GetMapping("/field-options")
    @Operation(summary = "Lấy danh sách lựa chọn cho ô chọn có nguồn SQL hoặc API",
            description = "SQL: câu SELECT lấy từ cấu hình trường; API: gọi điểm kết nối (ITG_ENDPOINT) theo SOURCE_REF. Không nhận SQL/URL từ client. "
                    + "Tham số truyền bằng query param p.ten=giá trị (SQL: bind :ten; API: thành query string). "
                    + "gridKey để trống = trường vùng đầu form; có gridKey = cột của lưới đó.")
    public ResponseEntity<Object> getFieldOptions(
            @RequestParam("code") String code,
            @RequestParam("fieldKey") String fieldKey,
            @RequestParam(value = "gridKey", required = false) String gridKey,
            @RequestParam java.util.Map<String, String> allParams) {
        java.util.Map<String, String> sqlParams = new java.util.HashMap<>();
        allParams.forEach((k, v) -> {
            if (k != null && k.startsWith("p.") && k.length() > 2) {
                sqlParams.put(k.substring(2), v);
            }
        });
        return ResponseBuilder.ok(docFieldOptionService.getOptions(code, fieldKey, gridKey, sqlParams));
    }

    @PostMapping("/field-options/batch")
    @Operation(summary = "Lấy danh sách lựa chọn cho nhiều ô chọn (SQL/API) trong một lần gọi",
            description = "Cùng luật với GET /field-options. Trả mảng cùng thứ tự với items; ô lỗi có options=[] và error, "
                    + "các ô khác vẫn có dữ liệu. Tối đa 100 item mỗi lần.")
    public ResponseEntity<Object> getFieldOptionsBatch(@RequestBody DocFieldOptionBatchRequest request) {
        return ResponseBuilder.ok(docFieldOptionService.getOptionsBatch(request));
    }

    @PostMapping("/grid-rows")
    @Operation(summary = "Sinh sẵn các dòng của lưới có nguồn (SOURCE_KIND = SQL)",
            description = "Chạy câu SELECT cấu hình ở DOC_TYPE_GRID.SOURCE_REF, không nhận SQL từ client. "
                    + "params: giá trị ô cha theo FIELD_KEY, bind vào :FIELD_KEY. Trả danh sách dòng FIELD_KEY -> giá trị, "
                    + "chỉ gồm cột của lưới (bí danh cột SQL = FIELD_KEY). Lưới không có nguồn SQL báo lỗi.")
    public ResponseEntity<Object> getGridRows(@RequestBody com.fis.configengine.model.request.DocGridRowRequest request) {
        return ResponseBuilder.ok(docGridRowSourceService.loadRows(
                request == null ? null : request.getCode(),
                request == null ? null : request.getGridKey(),
                request == null ? null : request.getParams()));
    }

    @PostMapping("/handover-dossier-rows")
    @Operation(summary = "Chứng từ của một Biên bản bàn giao hồ sơ Đã duyệt (Phiếu kiểm tra chất lượng: Theo biên bản bàn giao hồ sơ số)",
            description = "Trả các dòng lưới ATTACH_DOC của Biên bản bàn giao hồ sơ có Số chứng từ = docNo, khoá cột đã đổi sang lưới HỒ SƠ KÈM THEO "
                    + "(INSPECTION_ORG -> ATTACH_DOC_ISSUER). Không có biên bản Đã duyệt thì trả mảng rỗng. Chỉ đọc.")
    public ResponseEntity<Object> getHandoverDossierRows(
            @RequestBody com.fis.configengine.model.request.DocHandoverDossierRequest request) {
        return ResponseBuilder.ok(docHandoverDossierService.loadRows(request == null ? null : request.getDocNo()));
    }

    @PostMapping("/stock-serials")
    @Operation(summary = "Danh sách serial còn trong kho của phiếu (Xuất hàng theo serial)",
            description = "Serial có trong STOCK_INVENTORY_DETAIL, không đang đi bảo hành/sửa chữa (GOODS_CONDITION), không bị phiếu "
                    + "khác giữ (STOCK_MOVEMENT HOLD), thuộc vị trí kho (lấy cả các cấp con) và mặt hàng của phiếu. "
                    + "Serial đã lưu ở chứng từ khác cùng loại kèm usedBy = số chứng từ đó. Chỉ đọc.")
    public ResponseEntity<Object> listStockSerials(@RequestBody com.fis.configengine.model.request.DocSerialRequest request) {
        return ResponseBuilder.ok(docGridSerialService.listSerials(request));
    }

    @PostMapping(value = "/serial-import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Kiểm tra file Excel nhập serial (chỉ đọc, chưa ghi)",
            description = "Sai một dòng là chặn cả file: lỗi từng dòng trả trong message, mỗi dòng một lỗi. Hợp lệ thì trả các dòng để FE nạp vào danh sách chọn.")
    public ResponseEntity<Object> importSerials(@RequestParam("code") String code,
                                                @RequestParam("gridKey") String gridKey,
                                                @RequestParam(value = "warehouseId", required = false) Long warehouseId,
                                                @RequestParam(value = "goodsId", required = false) Long goodsId,
                                                @RequestParam(value = "required", required = false) Integer required,
                                                @RequestParam(value = "voucherNo", required = false) String voucherNo,
                                                @RequestParam(value = "excludeDocHeaderId", required = false) Long excludeDocHeaderId,
                                                @RequestPart("file") MultipartFile file) {
        com.fis.configengine.model.request.DocSerialRequest request = new com.fis.configengine.model.request.DocSerialRequest();
        request.setCode(code);
        request.setGridKey(gridKey);
        request.setWarehouseId(warehouseId);
        request.setGoodsId(goodsId);
        request.setRequired(required);
        request.setVoucherNo(voucherNo);
        request.setExcludeDocHeaderId(excludeDocHeaderId);
        return ResponseBuilder.ok(docGridSerialService.importSerials(request, file));
    }

    @GetMapping("/serial-import/template")
    @Operation(summary = "Tải file mẫu nhập serial (mau-nhap-serial.xlsx, 1 dòng tiêu đề 4 cột)")
    public ResponseEntity<byte[]> serialImportTemplate() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("mau-nhap-serial.xlsx", StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(XLSX_MEDIA_TYPE))
                .body(docGridSerialService.template());
    }

    @GetMapping("/{id}/serial-export")
    @Operation(summary = "Tải serial đã lưu của phiếu Xuất hàng theo serial (serial-{số phiếu serial}.xlsx)",
            description = "Chỉ loại khai ACTION_POLICY serialDownload (Xuất hàng theo serial). 4 cột: Số serial · Mã hàng hóa · Mã ngăn kho · Mã lô kho. "
                    + "Quyền xem theo quyền đọc chứng từ.")
    public ResponseEntity<byte[]> exportSerials(@PathVariable("id") Long id) {
        DocHeaderDto doc = docHeaderService.getMinutesById(id);
        if (!docTypePolicyService.serialDownload(doc.getDocTypeCode(),
                com.fis.configengine.service.DocConfiguredAccessService.context(doc, doc.getAttrs()))) {
            throw new jakarta.validation.ValidationException("Chỉ chứng từ Xuất hàng theo serial mới tải được file serial.");
        }
        // Số phiếu có dấu "/" (vd 01/2026/XTT-CCDTST) không dùng được trong tên file
        String name = "serial-" + (doc.getDocNo() == null ? id : doc.getDocNo().replaceAll("[\\\\/:*?\"<>|]", "-")) + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(name, StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(XLSX_MEDIA_TYPE))
                .body(docGridSerialService.exportFile(docGridSerialService.savedSerials(id)));
    }

    @PostMapping(value = "/grid-import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Đọc tệp Excel để nhập dòng cho lưới (chỉ đọc, chưa ghi)",
            description = "Lưới phải bật ALLOW_IMPORT_XLS. Dòng tiêu đề khớp cột lưới theo FIELD_KEY hoặc tên hiển thị. "
                    + "Trả các dòng FIELD_KEY -> giá trị chữ; FE đổi tên ô chọn thành mã và đưa vào lưới, chỉ lưu khi người dùng bấm Lưu.")
    public ResponseEntity<Object> importGridRows(@RequestParam("code") String code,
                                                 @RequestParam("gridKey") String gridKey,
                                                 @RequestPart("file") MultipartFile file) {
        return ResponseBuilder.ok(docGridImportService.parse(code, gridKey, file));
    }

    @PostMapping("/grid-template")
    @Operation(summary = "Tải tệp mẫu nhập Excel của lưới (chỉ lưới bật ALLOW_IMPORT_XLS)",
            description = "FE gửi tiêu đề cột nhập được + sheet tra cứu (vd bộ phận theo mặt hàng); trả .xlsx, không ghi CSDL.")
    public ResponseEntity<byte[]> gridTemplate(@RequestBody com.fis.configengine.dto.DocGridTemplateRequestDto request) {
        String key = request.getGridKey() == null ? "luoi" : request.getGridKey().toLowerCase(java.util.Locale.ROOT);
        String name = "mau-nhap-" + key.replaceAll("[^a-z0-9_-]", "") + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(name, StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(XLSX_MEDIA_TYPE))
                .body(docGridImportService.template(request));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới biên bản")
    public ResponseEntity<Object> createMinutes(@RequestBody DocHeaderDto dto) {
        return ResponseBuilder.ok(docHeaderService.createMinutes(dto));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật biên bản")
    public ResponseEntity<Object> updateMinutes(@RequestBody DocHeaderDto dto) {
        return ResponseBuilder.ok(docHeaderService.updateMinutes(dto));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết biên bản",
            description = "includeDocument=true (khi bấm \"Xem văn bản\") thì kèm field document: văn bản đã gán dữ liệu "
                    + "biên bản vào mẫu in cấu hình ở config-field (PDF, base64). Tải theo định dạng xuất đã chọn "
                    + "(PDF/Word) dùng /{id}/render. "
                    + "Sinh văn bản lỗi vẫn trả chi tiết, lý do ở documentError.")
    public ResponseEntity<Object> getMinutesById(@PathVariable("id") Long id,
                                                 @RequestParam(value = "includeDocument", defaultValue = "false") boolean includeDocument) {
        return ResponseBuilder.ok(signerAccess.read(id, () -> docHeaderService.getMinutesById(id, includeDocument)));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xóa biên bản")
    public ResponseEntity<Object> deleteMinutes(@PathVariable("id") Long id) {
        docHeaderService.deleteMinutes(id);
        return ResponseBuilder.okMessage("Xóa biên bản thành công");
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm biên bản")
    public ResponseEntity<Object> searchMinutes(@RequestBody SearchRequest<DocHeaderFilterRequest> request) {
        return ResponseBuilder.ok(docHeaderService.searchMinutes(request));
    }

    @PostMapping("/count-by-status")
    @Operation(summary = "Số bản ghi theo trạng thái duyệt (tab trạng thái của danh sách)",
            description = "Cùng body với /search (chỉ đọc filter), bỏ ô trạng thái. Trả {ALL, DuThao, ChoDuyet, DaDuyet, TuChoi}; "
                    + "bản Đã hủy chỉ nằm trong ALL.")
    public ResponseEntity<Object> countByStatus(@RequestBody SearchRequest<DocHeaderFilterRequest> request) {
        return ResponseBuilder.ok(docHeaderService.countByApprovalStatus(request.getFilter()));
    }

    @PostMapping("/export")
    @Operation(summary = "Xuất danh sách biên bản ra Excel",
            description = "Cùng điều kiện lọc với /search nhưng KHÔNG phân trang: xuất toàn bộ danh sách đang lọc, "
                    + "mới nhất trước (sorts của client bị bỏ qua). Chỉ chặn khi vượt giới hạn một trang tính Excel "
                    + "(1.048.575 dòng), lúc đó báo người dùng lọc thêm.")
    public ResponseEntity<byte[]> exportMinutes(@RequestBody SearchRequest<DocHeaderFilterRequest> request) {
        byte[] content = docHeaderService.exportMinutes(request);
        return ResponseEntity.ok()
                // Thiếu Content-Disposition thì file tải về mang tên endpoint và không có đuôi .xlsx.
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"DANH-SACH-CHUNG-TU.xlsx\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(content.length)
                .body(content);
    }

    @PostMapping("/save-and-submit")
    @Operation(summary = "Lưu và gửi duyệt",
            description = "Chưa có docHeaderId thì tạo mới, có thì cập nhật; sau đó gửi duyệt. "
                    + "Cùng một transaction: gửi duyệt không qua thì phần lưu cũng không được ghi.")
    public ResponseEntity<Object> saveAndSubmit(@RequestBody DocSaveAndSubmitRequest request) {
        return ResponseBuilder.ok(docHeaderService.saveAndSubmit(request));
    }

    @PutMapping("/{id}/submit")
    @Operation(summary = "Gửi duyệt biên bản (Dự thảo/Từ chối -> Chờ duyệt), 2 hình thức ký INTERNAL/EXTERNAL")
    public ResponseEntity<Object> submit(@PathVariable("id") Long id,
                                         @RequestBody DocSubmitRequestDto request) {
        return ResponseBuilder.ok(docHeaderService.submit(id, request));
    }

    @PutMapping("/{id}/approve")
    @Operation(summary = "Phê duyệt biên bản (Chờ duyệt -> Đã duyệt), bắt buộc mã PIN ký số ở mỗi cấp")
    public ResponseEntity<Object> approve(@PathVariable("id") Long id,
                                          @RequestBody(required = false) PinRequest request) {
        return ResponseBuilder.ok(signerAccess.run(id, () -> docHeaderService.approve(id,
                request == null ? null : request.getPin(), request == null ? null : request.getSignMethod())));
    }

    @PutMapping("/{id}/reject")
    @Operation(summary = "Từ chối biên bản (Chờ duyệt -> Từ chối)")
    public ResponseEntity<Object> reject(@PathVariable("id") Long id,
                                        @RequestBody(required = false) DocReasonRequest request) {
        return ResponseBuilder.ok(signerAccess.run(id,
                () -> docHeaderService.reject(id, request == null ? null : request.getReason())));
    }

    @PutMapping("/{id}/cancel")
    @Operation(summary = "Hủy biên bản đã duyệt (bắt buộc lý do)")
    public ResponseEntity<Object> cancel(@PathVariable("id") Long id,
                                        @RequestBody(required = false) DocReasonRequest request) {
        return ResponseBuilder.ok(docHeaderService.cancel(id, request == null ? null : request.getReason()));
    }

    @PostMapping("/{id}/clone")
    @Operation(summary = "Nhân bản biên bản thành bản Dự thảo mới")
    public ResponseEntity<Object> clone(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(docHeaderService.clone(id));
    }

    @GetMapping("/{id}/decision-tree")
    @Operation(summary = "Cây Quyết định của chế độ Tiến trình",
            description = "id là Quyết định bất kỳ trong chuỗi hoặc chứng từ của nhánh. Trả chain (cấp cao nhất → "
                    + "Quyết định sinh nhánh) và branches (mỗi Chi cục trong lưới của Quyết định đó, kèm Quyết định và "
                    + "chứng từ đã lập cho nhánh, cờ ended).")
    public ResponseEntity<Object> getDecisionTree(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(docHeaderService.getDecisionTree(id));
    }

    @PostMapping("/{id}/finish-execution")
    @Operation(summary = "Kết thúc nhập hàng",
            description = "Quyết định đang ở Trạng thái thực hiện = Đang thực hiện chuyển Hoàn thành; Quyết định con "
                    + "và cấp trên tính lại theo (cấp trên Hoàn thành khi mọi nhánh con Hoàn thành). Nhánh nhập thiếu "
                    + "chỉ tiêu thì body {reason} bắt buộc, lưu vào QĐ đầu nhánh (cột Lý do của danh sách). Nhánh chưa có "
                    + "QĐ Chi cục: id là QĐ sinh nhánh + body {branchUnitId}.")
    public ResponseEntity<Object> finishExecution(@PathVariable("id") Long id,
                                                  @RequestBody(required = false) DocFinishRequest request) {
        return ResponseBuilder.ok(docHeaderService.finishExecution(id, request == null ? null : request.getReason(),
                request == null ? null : request.getBranchUnitId()));
    }

    @PostMapping("/{id}/reopen-execution")
    @Operation(summary = "Mở lại hồ sơ xuất hàng",
            description = "Quyết định đã Kết thúc xuất hàng (có mốc Kết thúc của chính nó) về Đang thực hiện: gỡ mốc Kết thúc "
                    + "và lý do chênh lệch đã ghi, nhánh hết đóng băng, ⊕ hiện lại.")
    public ResponseEntity<Object> reopenExecution(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(docHeaderService.reopenExecution(id));
    }

    @PostMapping("/{id}/start-execution")
    @Operation(summary = "Bắt đầu thực hiện nhập hàng cho một Chi cục / mở bộ hồ sơ xuất hàng",
            description = "Nhập: id là Quyết định sinh nhánh (cấp Cục), body {branchUnitId} phải có trong lưới Chi cục "
                    + "của Quyết định. Xuất: id là QĐ xuất cấp Chi cục (\"+\" Hiển thị bộ hồ sơ đi kèm), body bỏ qua; "
                    + "không đổi Trạng thái thực hiện. Cây mới hiện bộ chứng từ của nhánh. Trả cây Quyết định.")
    public ResponseEntity<Object> startBranchExecution(@PathVariable("id") Long id,
                                                       @RequestBody DocStartBranchRequest request) {
        Long branchUnitId = request == null ? null : request.getBranchUnitId();
        return ResponseBuilder.ok(docHeaderService.startBranchExecution(id, branchUnitId));
    }

    @GetMapping("/{id}/finish-execution/check")
    @Operation(summary = "Đối chiếu chỉ tiêu trước khi Kết thúc nhập hàng",
            description = "Trả các mặt hàng nhập thiếu (chỉ tiêu Cục giao cho Chi cục so với thực nhập trên Phiếu nhập "
                    + "kho Đã duyệt của nhánh) và lý do đã ghi. Rỗng = nhập đủ hoặc nhánh không có chỉ tiêu.")
    public ResponseEntity<Object> checkFinishExecution(@PathVariable("id") Long id,
            @RequestParam(value = "branchUnitId", required = false) Long branchUnitId) {
        return ResponseBuilder.ok(docHeaderService.checkFinishExecution(id, branchUnitId));
    }

    @PostMapping("/ref-links")
    @Operation(summary = "Đích liên kết chứng từ cho cột danh sách REF_DOC (nhiều dòng một lần)",
            description = "Với mỗi chứng từ nguồn và mỗi vai (CLICK_TARGET), trả chứng từ đích theo DOC_CROSS_REF. "
                    + "Đích ngoài hệ thống chỉ có linkDocNo (không có linkDocHeaderId).")
    public ResponseEntity<Object> resolveRefLinks(@RequestBody DocRefLinkRequest request) {
        return ResponseBuilder.ok(docRefLinkService.resolve(request));
    }

    @GetMapping("/{id}/links")
    @Operation(summary = "Lấy liên kết chứng từ của biên bản")
    public ResponseEntity<Object> getLinks(@PathVariable("id") Long id) {
        return ResponseBuilder.ok(docHeaderService.getLinks(id));
    }

    @PutMapping("/{id}/links")
    @Operation(summary = "Lưu liên kết chứng từ của biên bản (chỉ khi Dự thảo / Từ chối)")
    public ResponseEntity<Object> saveLinks(@PathVariable("id") Long id,
                                            @RequestBody List<DocCrossRefDto> links) {
        docHeaderService.replaceLinks(id, links);
        return ResponseBuilder.okMessage("Lưu liên kết chứng từ của biên bản thành công");
    }

    @GetMapping("/{id}/render")
    @Operation(summary = "Xem trước văn bản sinh từ mẫu MinIO",
            description = "Trả thẳng nội dung tệp (DOCX/PDF), KHÔNG lưu vào quản lý văn bản. "
                    + "attachment=false (mặc định) trả inline để FE nhúng preview; true ép tải xuống. "
                    + "view=true luôn trả PDF (trình duyệt không nhúng được Word); mặc định theo DOC_TYPE.OUTPUT_FORMAT.")
    public ResponseEntity<byte[]> renderDocument(@PathVariable("id") Long id,
                                                 @RequestParam(value = "attachment", defaultValue = "false") boolean attachment,
                                                 @RequestParam(value = "view", defaultValue = "false") boolean view) {
        DocRenderedFileDto rendered = signerAccess.read(id, () -> view
                ? docTemplateRenderService.generateForView(id)
                : docTemplateRenderService.generate(id));
        return fileResponse(rendered, attachment);
    }

    @PostMapping("/render-preview")
    @Operation(summary = "Xem trước văn bản từ dữ liệu đang nhập trên form (chưa lưu / đang sửa chưa lưu)",
            description = "Body giống lúc lưu (docTypeCode, attrs, gridAttrs, signatures). Điền dữ liệu vào mẫu rồi trả PDF inline; "
                    + "KHÔNG ghi CSDL/MinIO, không cấp số chứng từ.")
    public ResponseEntity<byte[]> renderPreview(@RequestBody DocHeaderDto dto) {
        return fileResponse(docTemplateRenderService.previewFromPayload(dto), false);
    }

    private static ResponseEntity<byte[]> fileResponse(DocRenderedFileDto rendered, boolean attachment) {
        ContentDisposition cd = (attachment ? ContentDisposition.attachment() : ContentDisposition.inline())
                .filename(rendered.getFileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, cd.toString())
                .contentType(MediaType.parseMediaType(
                        ContentTypeUtils.detect(rendered.getContent(), rendered.getFileName())))
                .body(rendered.getContent());
    }
}
