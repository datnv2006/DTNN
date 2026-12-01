package com.fis.inventory.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.inventory.dto.DocRegisterDto;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Xuất danh sách theo mẫu "THỐNG KÊ THÔNG TIN CHI TIẾT VỀ CHỨNG THƯ GIÁM ĐỊNH CHẤT LƯỢNG VÀ PHIẾU AN TOÀN THỰC PHẨM" (md
 * "Mẫu Xuất danh sách", prototype {@code xuat-thong-ke-chung-thu.js}, file đích BA {@code Xuat-chung-thu-CTGD-Gao-2026.xlsx}).
 */
class DocRegisterStatisticsSheetTest {

    private static final String CERT = "Chứng thư giám định";
    private static final String FOOD = "Phiếu an toàn thực phẩm";
    private static final String KV1 = "Chi cục DTNN Khu vực I";
    private static final String KV3 = "Chi cục DTNN Khu vực III";

    private final DocRegisterExcelHelper helper = new DocRegisterExcelHelper();

    @Test
    @DisplayName("Mẫu THỐNG KÊ: một sheet, tiêu đề, cột 3 tầng và dòng số thứ tự cột")
    void export_titleAndColumnHeaders() throws Exception {
        try (Workbook workbook = exportSample()) {
            Sheet sheet = workbook.getSheetAt(0);
            assertThat(workbook.getNumberOfSheets()).isEqualTo(1);
            assertThat(sheet.getSheetName()).isEqualTo("Thống kê chứng thư");

            assertThat(text(sheet, 0, 0)).isEqualTo("CỤC DỰ TRỮ NHÀ NƯỚC");
            assertThat(text(sheet, 1, 0)).isEqualTo("BAN KHOA HỌC VÀ CÔNG NGHỆ BẢO QUẢN");
            assertThat(text(sheet, 3, 0)).isEqualTo("THỐNG KÊ THÔNG TIN CHI TIẾT VỀ CHỨNG THƯ GIÁM ĐỊNH CHẤT LƯỢNG VÀ PHIẾU "
                    + "AN TOÀN THỰC PHẨM GẠO NHẬP NĂM 2026");
            assertThat(text(sheet, 5, 1)).isEqualTo("Chi Cục DTNNKV /địa điểm nhập gạo");
            assertThat(text(sheet, 7, 3)).isEqualTo("Tổ chức thử nghiệm");
            assertThat(text(sheet, 7, 9)).isEqualTo("Ngày trả KQ");
            assertThat(number(sheet, 8, 0)).isEqualTo(1);
            assertThat(number(sheet, 8, 15)).isEqualTo(18);
        }
    }

    @Test
    @DisplayName("Mẫu THỐNG KÊ: Tổng cộng, nhóm Chi cục theo khu vực, Điểm kho so số theo giá trị")
    void export_totalAndBranchGroups() throws Exception {
        try (Workbook workbook = exportSample()) {
            Sheet sheet = workbook.getSheetAt(0);
            // Tổng cộng: 3 chứng thư giám định, số lượng cộng theo hợp đồng (1000 + 500 + 1200)
            assertThat(text(sheet, 9, 0)).isEqualTo("Tổng cộng");
            assertThat(number(sheet, 9, 4)).isEqualTo(3);
            assertThat(number(sheet, 9, 6)).isEqualTo(2700);

            // Chi cục khu vực I trước khu vực III; dòng nhóm nền xanh
            assertThat(number(sheet, 11, 0)).isEqualTo(1);
            assertThat(text(sheet, 11, 1)).isEqualTo(KV1);
            assertThat(number(sheet, 11, 4)).isEqualTo(2);
            assertThat(number(sheet, 11, 6)).isEqualTo(1500);
            assertThat(((XSSFCellStyle) sheet.getRow(11).getCell(1).getCellStyle()).getFillForegroundXSSFColor().getARGBHex())
                    .endsWith("DCE6F1");

            // Điểm kho ĐK2 trước ĐK10 (so số theo giá trị); HĐ-2 thiếu phiếu → dòng dưới để trống
            assertThat(text(sheet, 12, 1)).isEqualTo("ĐK2. KV1 - Kho Đông Anh");
            assertThat(text(sheet, 12, 4)).isEqualTo("C2");
            assertThat(text(sheet, 13, 3)).isEmpty();
            assertThat(text(sheet, 13, 4)).isEmpty();
        }
    }

    @Test
    @DisplayName("Mẫu THỐNG KÊ: mỗi hợp đồng 2 dòng (chứng thư trên, phiếu ATTP dưới), ghi chú nối")
    void export_contractPairRows() throws Exception {
        try (Workbook workbook = exportSample()) {
            Sheet sheet = workbook.getSheetAt(0);
            // HĐ-1: trên = chứng thư, dưới = phiếu ATTP; ghi chú 2 bản nối "; "
            assertThat(number(sheet, 14, 0)).isEqualTo(2);
            assertThat(text(sheet, 14, 1)).isEqualTo("ĐK10. KV1 - Kho Phúc Yên");
            assertThat(text(sheet, 14, 3)).isEqualTo("Vinacontrol Hải Phòng");
            assertThat(text(sheet, 14, 4)).isEqualTo("C1");
            assertThat(text(sheet, 14, 5)).isEqualTo("04/06/2026");
            assertThat(text(sheet, 14, 7)).isEqualTo("26/05/2026 - 03/06/2026");
            assertThat(text(sheet, 15, 3)).isEqualTo("Trung tâm thử nghiệm 2");
            assertThat(text(sheet, 15, 4)).isEqualTo("P1");
            assertThat(text(sheet, 15, 5)).isEqualTo("29/05/2026");
            assertThat(text(sheet, 15, 8)).isEqualTo("27/05/2026");
            assertThat(text(sheet, 15, 9)).isEqualTo("29/05/2026");
            assertThat(text(sheet, 14, 10)).isEqualTo("HD-1");
            assertThat(text(sheet, 14, 11)).isEqualTo("22/05/2026");
            assertThat(text(sheet, 14, 15)).isEqualTo("ghi chú chứng thư; ghi chú phiếu");

            assertThat(number(sheet, 16, 0)).isEqualTo(2);
            assertThat(text(sheet, 16, 1)).isEqualTo(KV3);
        }
    }

    @Test
    @DisplayName("Mẫu THỐNG KÊ: ô gộp, chân ký người lập, phông Times New Roman")
    void export_mergesSignatureAndFont() throws Exception {
        try (Workbook workbook = exportSample()) {
            Sheet sheet = workbook.getSheetAt(0);
            List<String> merges = sheet.getMergedRegions().stream().map(CellRangeAddress::formatAsString).toList();
            assertThat(merges).contains("A1:D1", "A4:P4", "A6:A8", "H6:J6", "I7:J7", "A10:C10", "B12:D12",
                    "A13:A14", "B13:B14", "C15:C16", "G15:G16", "H15:J15", "K15:K16", "P15:P16", "A15:A16");

            // Chân ký: cách dòng dữ liệu cuối 3 dòng; họ tên người lập ở dòng thứ 6 của khối
            assertThat(text(sheet, 21, 1)).isEqualTo("NGƯỜI LẬP BIỂU");
            assertThat(text(sheet, 21, 10)).isEqualTo("BAN KHOA HỌC VÀ CÔNG NGHỆ BẢO QUẢN");
            assertThat(text(sheet, 22, 1)).isEqualTo("(ký và ghi rõ họ tên)");
            assertThat(text(sheet, 26, 1)).isEqualTo("Lê Viết Tú");

            assertThat(workbook.getFontAt(sheet.getRow(14).getCell(4).getCellStyle().getFontIndex()).getFontName())
                    .isEqualTo("Times New Roman");
            assertThat(sheet.getRow(14).getCell(4).getCellStyle().getBorderTop()).isNotNull();
        }
    }

    /** Đưa vào lộn thứ tự: Chi cục III trước I, Điểm kho ĐK10 trước ĐK2, phiếu trước chứng thư. */
    private Workbook exportSample() throws IOException {
        List<DocRegisterDto> rows = List.of(
                registerRow(KV3, "ĐK1. KV3 - Kho Ninh Bình", "HD-3", CERT, "C3", 1200).inspectionOrg("Vinacontrol Cần Thơ").build(),
                registerRow(KV1, "ĐK10. KV1 - Kho Phúc Yên", "HD-1", FOOD, "P1", 1000).testOrg("Trung tâm thử nghiệm 2")
                        .docDate(LocalDate.of(2026, 5, 29))
                        .foodSafetySampleDate(LocalDate.of(2026, 5, 27)).foodSafetyResultDate(LocalDate.of(2026, 5, 29))
                        .note("ghi chú phiếu").build(),
                registerRow(KV1, "ĐK10. KV1 - Kho Phúc Yên", "HD-1", CERT, "C1", 1000).inspectionOrg("Vinacontrol Hải Phòng")
                        .physSampleDate(LocalDate.of(2026, 5, 26)).physResultDate(LocalDate.of(2026, 6, 3))
                        .note("ghi chú chứng thư").build(),
                registerRow(KV1, "ĐK2. KV1 - Kho Đông Anh", "HD-2", CERT, "C2", 500).build(),
                registerRow(KV3, "ĐK1. KV3 - Kho Ninh Bình", "HD-3", FOOD, "P3", 1200).build());

        return new XSSFWorkbook(new ByteArrayInputStream(helper.export(rows, "Lê Viết Tú")));
    }

    @Test
    @DisplayName("<Tên hàng>: một tên hàng bỏ chữ 'tẻ' cuối; nhiều tên hàng cùng loại → tên loại; còn lại → 'hàng dự trữ quốc gia'")
    void reportGoodsName() {
        DocRegisterDto gao = DocRegisterDto.builder().goodsName("Gạo tẻ").goodsCategoryName("Lương thực").build();
        DocRegisterDto thoc = DocRegisterDto.builder().goodsName("Thóc tẻ").goodsCategoryName("Lương thực").build();
        DocRegisterDto muoi = DocRegisterDto.builder().goodsName("Muối trắng").goodsCategoryName("Muối").build();

        assertThat(DocRegisterStatisticsSheet.reportGoodsName(List.of(gao, gao))).isEqualTo("Gạo");
        assertThat(DocRegisterStatisticsSheet.reportGoodsName(List.of(gao, thoc))).isEqualTo("Lương thực");
        assertThat(DocRegisterStatisticsSheet.reportGoodsName(List.of(gao, muoi))).isEqualTo("hàng dự trữ quốc gia");
        assertThat(DocRegisterStatisticsSheet.reportGoodsName(List.of())).isEqualTo("hàng dự trữ quốc gia");
    }

    @Test
    @DisplayName("<Năm> = năm lớn nhất của Ngày cấp; không có ngày nào thì năm hiện tại")
    void reportYear() {
        assertThat(DocRegisterStatisticsSheet.reportYear(List.of(
                DocRegisterDto.builder().docDate(LocalDate.of(2025, 12, 31)).build(),
                DocRegisterDto.builder().docDate(LocalDate.of(2026, 1, 2)).build()))).isEqualTo(2026);
        assertThat(DocRegisterStatisticsSheet.reportYear(List.of())).isEqualTo(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH).getYear());
    }

    @Test
    @DisplayName("Sắp xếp: Chi cục theo số khu vực La Mã; tên có số so theo giá trị (ĐK2 trước ĐK10)")
    void ordering() {
        assertThat(DocRegisterStatisticsSheet.romanValue("XIV")).isEqualTo(14);
        assertThat(DocRegisterStatisticsSheet.romanValue("IX")).isEqualTo(9);
        assertThat(DocRegisterStatisticsSheet.compareBranch(KV3, "Chi cục DTNN Khu vực X")).isNegative();
        assertThat(DocRegisterStatisticsSheet.compareBranch("Chi cục khác", KV1)).isPositive();
        assertThat(DocRegisterStatisticsSheet.compareNatural("ĐK2. KV1", "ĐK10. KV1")).isNegative();
        assertThat(DocRegisterStatisticsSheet.isFoodSafety(DocRegisterDto.builder().docTypeName(FOOD).build())).isTrue();
        assertThat(DocRegisterStatisticsSheet.isFoodSafety(DocRegisterDto.builder().docTypeName("Phiếu ATTP").build())).isTrue();
        assertThat(DocRegisterStatisticsSheet.isFoodSafety(DocRegisterDto.builder().docTypeName(CERT).build())).isFalse();
    }

    @Test
    @DisplayName("Thời gian giám định: 'dd/mm/yyyy - dd/mm/yyyy'; một ngày thì ngày đó; không có thì trống")
    void period() {
        assertThat(DocRegisterStatisticsSheet.period(LocalDate.of(2026, 6, 3), LocalDate.of(2026, 6, 10)))
                .isEqualTo("03/06/2026 - 10/06/2026");
        assertThat(DocRegisterStatisticsSheet.period(null, LocalDate.of(2026, 6, 10))).isEqualTo("10/06/2026");
        assertThat(DocRegisterStatisticsSheet.period(null, null)).isEmpty();
    }

    private static DocRegisterDto.DocRegisterDtoBuilder registerRow(String branch, String site, String contract, String type,
            String docNo, int quantity) {
        return DocRegisterDto.builder()
                .orgUnitName(branch).warehouseLabel(site).contractNo(contract).contractSignDate(LocalDate.of(2026, 5, 22))
                .docTypeName(type).docNo(docNo).docDate(LocalDate.of(2026, 6, 4)).goodsName("Gạo tẻ")
                .goodsCategoryName("Lương thực").inspectedQty(BigDecimal.valueOf(quantity)).supplierName("Công ty A");
    }

    private static String text(Sheet sheet, int r, int c) {
        Row row = sheet.getRow(r);
        Cell cell = row == null ? null : row.getCell(c);
        return cell == null ? "" : cell.getStringCellValue();
    }

    private static double number(Sheet sheet, int r, int c) {
        Cell cell = sheet.getRow(r).getCell(c);
        assertThat(cell.getCellType()).isEqualTo(CellType.NUMERIC);
        return cell.getNumericCellValue();
    }
}
