package com.fis.configengine.service;

import com.fis.configengine.dto.DocGridImportResultDto;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.entity.DocTypeGrid;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeGridRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Nhập Excel cho lưới: tiêu đề khớp theo khoá hoặc tên hiển thị, chỉ đọc giá trị chữ, báo cột không nhận ra.
 */
@ExtendWith(MockitoExtension.class)
class DocGridImportServiceTest {

    @Mock private DocTypeRepository docTypeRepository;
    @Mock private DocTypeGridRepository docTypeGridRepository;
    @Mock private DocTypeFieldRepository docTypeFieldRepository;
    @Mock private DocFieldKeyRepository docFieldKeyRepository;
    @Mock private MessageHelper messageHelper;

    @InjectMocks private DocGridImportService service;

    @BeforeEach
    void setUp() {
        lenient().when(messageHelper.getMessage(anyString(), any(Object[].class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(messageHelper.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(docTypeRepository.findByCodeIgnoreCase("BBBGK"))
                .thenReturn(Optional.of(DocType.builder().docTypeId(7L).code("BBBGK").build()));
        lenient().when(docTypeFieldRepository.findByDocTypeId(7L)).thenReturn(List.of(
                DocTypeField.builder().fieldKey("GOODS_ID").gridKey("WEIGH").label("Mã hàng").status(1).build(),
                DocTypeField.builder().fieldKey("ACTUAL_QTY").gridKey("WEIGH").status(1).build(),
                DocTypeField.builder().fieldKey("DOC_DATE").gridKey("WEIGH").label("Ngày cân").status(1).build(),
                DocTypeField.builder().fieldKey("UOM").gridKey("OTHER").label("ĐVT").status(1).build()));
        lenient().when(docFieldKeyRepository.findByFieldKeyIn(any())).thenReturn(
                List.of(DocFieldKey.builder().fieldKey("ACTUAL_QTY").labelVi("Số lượng thực tế").build()));
    }

    private void grid(Integer allowImport) {
        when(docTypeGridRepository.findByDocTypeId(7L)).thenReturn(List.of(
                DocTypeGrid.builder().gridKey("WEIGH").allowImportXls(allowImport).status(1).build()));
    }

    private static MockMultipartFile excel(Consumer<Sheet> fill) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            fill.accept(wb.createSheet("Sheet1"));
            wb.write(out);
            return new MockMultipartFile("file", "can-hang.xlsx", "application/vnd.ms-excel", out.toByteArray());
        }
    }

    @Test
    void docDong_tieuDeKhopTheoTenHienThiVaKhoa_boQuaCotLaVaDongTrong() throws IOException {
        grid(1);
        MockMultipartFile file = excel(sheet -> {
            Row h = sheet.createRow(1);               // dòng 0 trống: tiêu đề là dòng đầu có chữ
            h.createCell(0).setCellValue("Mã hàng *"); // tên hiển thị + dấu * bắt buộc
            h.createCell(1).setCellValue("ACTUAL_QTY"); // theo khoá
            h.createCell(2).setCellValue("Ghi chú thêm"); // không phải cột của lưới
            Row r1 = sheet.createRow(2);
            r1.createCell(0).setCellValue("G01");
            r1.createCell(1).setCellValue(10);
            r1.createCell(2).setCellValue("bỏ qua");
            sheet.createRow(3).createCell(0).setCellValue("   ");   // dòng toàn trống
            Row r2 = sheet.createRow(4);
            r2.createCell(0).setCellValue("G02");
            r2.createCell(1).setCellValue(12.5);
        });

        DocGridImportResultDto result = service.parse("BBBGK", "weigh", file);

        assertThat(result.getRows()).hasSize(2);
        assertThat(result.getRows().get(0)).containsEntry("GOODS_ID", "G01").containsEntry("ACTUAL_QTY", "10") // không phải "10.0"
                .doesNotContainKey("Ghi chú thêm");
        assertThat(result.getRows().get(1)).containsEntry("GOODS_ID", "G02").containsEntry("ACTUAL_QTY", "12.5");
        assertThat(result.getIgnoredColumns()).containsExactly("Ghi chú thêm");
    }

    @Test
    void odate_thanhNgayChuanIso() throws IOException {
        grid(1);
        MockMultipartFile file = excel(sheet -> {
            sheet.createRow(0).createCell(0).setCellValue("Ngày cân");
            sheet.getRow(0).createCell(1).setCellValue("Mã hàng");
            Row r = sheet.createRow(1);
            CreationHelper helper = sheet.getWorkbook().getCreationHelper();
            CellStyle date = sheet.getWorkbook().createCellStyle();
            date.setDataFormat(helper.createDataFormat().getFormat("dd/mm/yyyy"));
            r.createCell(0).setCellValue(java.sql.Date.valueOf(LocalDate.of(2026, 10, 7)));
            r.getCell(0).setCellStyle(date);
            r.createCell(1).setCellValue("G01");
        });

        assertThat(service.parse("BBBGK", "WEIGH", file).getRows().get(0))
                .containsEntry("DOC_DATE", "2026-10-07");
    }

    @Test
    void luoiKhongChoNhapExcel_baoLoi() throws IOException {
        grid(0);
        MockMultipartFile file = excel(sheet -> sheet.createRow(0).createCell(0).setCellValue("Mã hàng"));

        assertThatThrownBy(() -> service.parse("BBBGK", "WEIGH", file))
                .isInstanceOf(ValidationException.class).hasMessage("docGridImport.notAllowed");
    }

    @Test
    void khongNhanRaCotNao_baoLoi() throws IOException {
        grid(1);
        MockMultipartFile file = excel(sheet -> {
            sheet.createRow(0).createCell(0).setCellValue("Cột lạ");
            sheet.createRow(1).createCell(0).setCellValue("x");
        });

        assertThatThrownBy(() -> service.parse("BBBGK", "WEIGH", file))
                .isInstanceOf(ValidationException.class).hasMessage("docGridImport.noMatchedColumn");
    }

    @Test
    void chiCoTieuDeKhongCoDuLieu_baoLoiEmpty() throws IOException {
        grid(1);
        MockMultipartFile file = excel(sheet -> sheet.createRow(0).createCell(0).setCellValue("Mã hàng"));

        assertThatThrownBy(() -> service.parse("BBBGK", "WEIGH", file))
                .isInstanceOf(ValidationException.class).hasMessage("docGridImport.empty");
    }

    @Test
    void quaSoDongToiDa_baoLoi() throws IOException {
        grid(1);
        MockMultipartFile file = excel(sheet -> {
            sheet.createRow(0).createCell(0).setCellValue("Mã hàng");
            for (int i = 1; i <= DocGridImportService.MAX_ROWS + 1; i++) {
                sheet.createRow(i).createCell(0).setCellValue("G" + i);
            }
        });

        assertThatThrownBy(() -> service.parse("BBBGK", "WEIGH", file))
                .isInstanceOf(ValidationException.class).hasMessage("docGridImport.tooManyRows");
    }

    @Test
    void tepKhongPhaiExcelHoacRong_baoLoi() {
        MockMultipartFile notExcel = new MockMultipartFile("file", "a.txt", "text/plain", new byte[]{1});
        MockMultipartFile empty = new MockMultipartFile("file", "a.xlsx", "x", new byte[0]);

        assertThatThrownBy(() -> service.parse("BBBGK", "WEIGH", notExcel))
                .isInstanceOf(ValidationException.class).hasMessage("docGridImport.file.type");
        assertThatThrownBy(() -> service.parse("BBBGK", "WEIGH", empty))
                .isInstanceOf(ValidationException.class).hasMessage("docGridImport.file.required");
    }

    @Test
    void tepHongKhongDocDuoc_baoLoiUnreadable() {
        grid(1);
        MockMultipartFile corrupt = new MockMultipartFile("file", "a.xlsx", "x", new byte[]{1, 2, 3});

        assertThatThrownBy(() -> service.parse("BBBGK", "WEIGH", corrupt))
                .isInstanceOf(ValidationException.class).hasMessage("docGridImport.file.unreadable");
    }

    @Test
    void normalize_boDauHoaThuongVaKyTuLa() {
        assertThat(DocGridImportService.normalize("  Mã hàng * ")).isEqualTo("ma hang");
        assertThat(DocGridImportService.normalize("ĐVT")).isEqualTo("dvt");
        assertThat(DocGridImportService.normalize("GOODS_ID")).isEqualTo("goods id");
        assertThat(DocGridImportService.normalize(null)).isEmpty();
    }
}
