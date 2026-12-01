package com.fis.category.controller;

import com.fis.category.dto.partner.PartnerExportDecisionLineDto;
import com.fis.category.dto.partner.PartnerGoodsCategoryDto;
import com.fis.category.dto.partner.PartnerGoodsDto;
import com.fis.category.dto.partner.PartnerStockLotDto;
import com.fis.category.dto.partner.PartnerUomDto;
import com.fis.category.dto.partner.PartnerWarehouseDto;
import com.fis.category.service.PartnerCatalogService;
import com.fis.category.service.PartnerExportDecisionService;
import com.fis.category.service.PartnerStockService;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * API FIS cung cấp cho Liên danh (sheet "API cung cấp cho Liên danh", mục I). Tham số + trường trong data đặt tiếng Việt
 * không dấu camelCase (hanx chốt 22/10); khung envelope giữ chuẩn liên danh. Chỉ đọc; kết quả bọc envelope chung
 * {@code {status, message, data, ...}} — {@code data} là mảng bản ghi mô tả ở từng API.
 *
 * @since 22/10/2026
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/partner")
@Tag(name = "PartnerController", description = "API cung cấp cho Liên danh")
public class PartnerController {

    private static final String DATA_ARRAY = "Thành công — trường data là mảng các bản ghi dưới đây";

    private final PartnerStockService stockService;
    private final PartnerCatalogService catalogService;
    private final PartnerExportDecisionService exportDecisionService;

    @GetMapping("/stock-lots")
    @Operation(summary = "I.1 Thông tin Nhập-Xuất-Tồn kho: tồn theo lô tại ngày",
            description = "Mỗi dòng = 1 lô (1 lần nhập kho hoặc 1 số dư khởi tạo) còn hàng tại ngày tra cứu. "
                    + "Số lượng = nhập − xuất đã duyệt có ngày nhập/xuất ≤ ngày tra cứu.")
    @ApiResponse(responseCode = "200", description = DATA_ARRAY,
            content = @Content(array = @ArraySchema(schema = @Schema(implementation = PartnerStockLotDto.class))))
    public ResponseEntity<Object> stockLots(
            @Parameter(description = "Mã điểm kho (hoặc mã nút kho bất kỳ — lấy cả các kho con). Bỏ trống = mọi kho")
            @RequestParam(name = "maDiemKho", required = false) String warehouseCode,
            @Parameter(description = "Mã hàng. Bỏ trống = mọi mặt hàng")
            @RequestParam(name = "maHang", required = false) String goodsCode,
            @Parameter(description = "Ngày tra cứu yyyy-MM-dd. Bỏ trống = hôm nay")
            @RequestParam(name = "ngay", required = false) String date) {
        return ResponseBuilder.ok(stockService.stockLots(warehouseCode, goodsCode, date));
    }

    @GetMapping("/goods")
    @Operation(summary = "I.2 Danh mục hàng: mã hàng, tên hàng, đơn vị tính, loại hàng")
    @ApiResponse(responseCode = "200", description = DATA_ARRAY,
            content = @Content(array = @ArraySchema(schema = @Schema(implementation = PartnerGoodsDto.class))))
    public ResponseEntity<Object> goods(
            @Parameter(description = "Mã loại hàng (lấy từ API I.3). Bỏ trống = mọi loại")
            @RequestParam(name = "maLoaiHang", required = false) String categoryCode) {
        return ResponseBuilder.ok(catalogService.goods(categoryCode));
    }

    @GetMapping("/goods-categories")
    @Operation(summary = "I.3 Danh mục loại hàng: mã, tên, Bộ/ngành quản lý")
    @ApiResponse(responseCode = "200", description = DATA_ARRAY,
            content = @Content(array = @ArraySchema(schema = @Schema(implementation = PartnerGoodsCategoryDto.class))))
    public ResponseEntity<Object> goodsCategories() {
        return ResponseBuilder.ok(catalogService.goodsCategories());
    }

    @GetMapping("/warehouses")
    @Operation(summary = "I.4 Danh mục kho: mã kho, tên kho, đơn vị cấp trên")
    @ApiResponse(responseCode = "200", description = DATA_ARRAY,
            content = @Content(array = @ArraySchema(schema = @Schema(implementation = PartnerWarehouseDto.class))))
    public ResponseEntity<Object> warehouses(
            @Parameter(description = "Cấp kho: DEPT / BRANCH / SITE / BUILDING / COMPARTMENT / LOT. Bỏ trống = mọi cấp")
            @RequestParam(name = "capKho", required = false) String whLevel) {
        return ResponseBuilder.ok(catalogService.warehouses(whLevel));
    }

    @GetMapping("/uoms")
    @Operation(summary = "I.5 Danh mục đơn vị tính đi kèm hàng (Danh mục dùng chung, nhóm UNIT)")
    @ApiResponse(responseCode = "200", description = DATA_ARRAY,
            content = @Content(array = @ArraySchema(schema = @Schema(implementation = PartnerUomDto.class))))
    public ResponseEntity<Object> uoms() {
        return ResponseBuilder.ok(catalogService.uoms());
    }

    @GetMapping("/export-decisions")
    @Operation(summary = "I.6 Dữ liệu xuất cấp: dòng hàng thực xuất theo phiếu xuất kho đã duyệt của quyết định",
            description = "Mỗi dòng = 1 dòng hàng của Phiếu xuất kho ĐÃ DUYỆT có Số quyết định trùng. Thông tin chung "
                    + "(ngày ban hành, đơn vị ban hành, trích yếu, lý do, thời gian thực hiện) lấy từ Quyết định xuất "
                    + "hàng đã duyệt cùng số. Năm ban hành so với ngày ban hành quyết định.")
    @ApiResponse(responseCode = "200", description = DATA_ARRAY,
            content = @Content(array = @ArraySchema(schema = @Schema(implementation = PartnerExportDecisionLineDto.class))))
    public ResponseEntity<Object> exportDecisions(
            @Parameter(description = "Số quyết định (bắt buộc)", required = true)
            @RequestParam(name = "soQuyetDinh", required = false) String decisionNo,
            @Parameter(description = "Năm ban hành (yyyy). Bỏ trống = mọi năm")
            @RequestParam(name = "namBanHanh", required = false) String year) {
        return ResponseBuilder.ok(exportDecisionService.exportDecisionLines(decisionNo, year));
    }
}
