package com.fis.inventory.service.impl;

import com.fis.inventory.dto.QualityCriteriaSetDto;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * File xuất danh sách bộ chỉ tiêu. Cả màn Chỉ tiêu kho (md 12/10) lẫn màn Yêu cầu về chất lượng hàng (md 21/10) xuất cột
 * "Mã chỉ tiêu" là MÃ HÀNG DTQG — đúng giá trị hiển thị trên lưới — để file xuất ra nhập ngược lại được.
 */
class QualityCriteriaExportTest {

    private final QualityCriteriaExcelHelper helper = new QualityCriteriaExcelHelper();

    private static QualityCriteriaSetDto dto() {
        return QualityCriteriaSetDto.builder().criteriaCode("CTK-0001").goodsCode("0101").criteriaSetName("Bộ nhà kho Gạo tẻ")
                .goodsCategoryName("Lương thực").goodsName("Gạo tẻ").applyScope("NhapHang")
                .effectiveDate(LocalDate.of(2026, 1, 5)).status(1).updatedBy("hanx")
                .preservationMethods(List.of("BaoQuanLanh", "DoRoi")).build();
    }

    /** Giá trị các ô của dòng dữ liệu đầu tiên (dòng 1, dưới tiêu đề), đọc hết ra danh sách trước khi đóng workbook. */
    private List<String> firstDataRowValues(byte[] bytes) throws Exception {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Row row = workbook.getSheetAt(0).getRow(1);
            return IntStream.range(0, row.getLastCellNum())
                    .mapToObj(i -> row.getCell(i) == null ? "" : row.getCell(i).getStringCellValue()).toList();
        }
    }

    @Test
    @DisplayName("Xuất màn kho: cột Mã = Mã hàng DTQG, nhãn hình thức bảo quản (mới và cũ), Người cập nhật, Trạng thái")
    void warehouseExport_codeColumnIsGoodsCode() throws Exception {
        List<String> values = firstDataRowValues(helper.export(List.of(dto()), true));

        assertThat(values.get(0)).isEqualTo("0101");
        assertThat(values.get(4)).isEqualTo("Bảo quản lạnh; Đổ rời");
        assertThat(values).contains("hanx", "Hiệu lực");
    }

    @Test
    @DisplayName("Bộ cũ chưa gắn mặt hàng (không có Mã hàng): xuất mã nội bộ để dòng không bị trống")
    void warehouseExport_noGoodsCode_fallsBackToInternalCode() throws Exception {
        QualityCriteriaSetDto legacy = dto();
        legacy.setGoodsCode(null);

        assertThat(firstDataRowValues(helper.export(List.of(legacy), true)).get(0)).isEqualTo("CTK-0001");
    }

    @Test
    @DisplayName("Xuất màn Yêu cầu về chất lượng hàng (md 21/10): cột Mã cũng là Mã hàng DTQG, không còn là mã nội bộ")
    void goodsExport_codeColumnIsGoodsCode() throws Exception {
        List<String> values = firstDataRowValues(helper.export(List.of(dto()), false));

        assertThat(values.get(0)).isEqualTo("0101");
        // Không có cột Hình thức bảo quản: Điều kiện áp dụng ở vị trí 4, Người cập nhật + Trạng thái ở cuối.
        assertThat(values.get(4)).isEqualTo("Nhập hàng");
        assertThat(values).hasSize(10).contains("hanx", "Hiệu lực");
    }

    @Test
    @DisplayName("Xuất màn chất lượng hàng: bộ cũ chưa gắn hàng vẫn xuất mã nội bộ để dòng không bị trống")
    void goodsExport_noGoodsCode_fallsBackToInternalCode() throws Exception {
        QualityCriteriaSetDto legacy = dto();
        legacy.setGoodsCode(null);

        assertThat(firstDataRowValues(helper.export(List.of(legacy), false)).get(0)).isEqualTo("CTK-0001");
    }
}
