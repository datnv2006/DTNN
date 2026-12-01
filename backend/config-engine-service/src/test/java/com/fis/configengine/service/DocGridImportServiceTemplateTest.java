package com.fis.configengine.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.fis.configengine.dto.DocGridTemplateRequestDto;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeGrid;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeGridRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import java.io.ByteArrayInputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Tệp mẫu nhập Excel của lưới (NHVK kiểu 3: sheet nhập + sheet bộ phận theo mặt hàng) — chỉ lưới bật ALLOW_IMPORT_XLS. */
@ExtendWith(MockitoExtension.class)
class DocGridImportServiceTemplateTest {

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
        lenient().when(docTypeRepository.findByCodeIgnoreCase("NHVK"))
                .thenReturn(Optional.of(DocType.builder().docTypeId(5L).code("NHVK").build()));
    }

    private void grid(int allowImport) {
        when(docTypeGridRepository.findByDocTypeId(5L)).thenReturn(List.of(
                DocTypeGrid.builder().gridKey("SERIAL").allowImportXls(allowImport).status(1).build()));
    }

    private static DocGridTemplateRequestDto request() {
        return DocGridTemplateRequestDto.builder().code("NHVK").gridKey("serial").sheets(List.of(
                DocGridTemplateRequestDto.Sheet.builder().name("Nhập serial")
                        .headers(List.of("Serial thiết bị", "Bảo hành từ ngày", "Mã bộ phận", "Serial bộ phận")).build(),
                DocGridTemplateRequestDto.Sheet.builder().name("Danh sách serial bộ phận: theo mặt hàng của phiếu [dài quá 31]")
                        .headers(List.of("Mã bộ phận", "Tên bộ phận"))
                        .rows(List.of(List.of("BP-NB-01", "Khung nhà bạt"), List.of("PK-NB-01", "Cọc neo"))).build()))
                .build();
    }

    @Test
    void writesTheEntrySheetAndTheLookupSheet() throws Exception {
        grid(1);
        byte[] bytes = service.template(request());
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(2);
            assertThat(wb.getSheetAt(0).getRow(0).getCell(3).getStringCellValue()).isEqualTo("Serial bộ phận");
            assertThat(wb.getSheetAt(0).getLastRowNum()).isZero();
            assertThat(wb.getSheetAt(1).getSheetName()).hasSizeLessThanOrEqualTo(31).doesNotContain(":", "[", "]");
            assertThat(wb.getSheetAt(1).getRow(2).getCell(0).getStringCellValue()).isEqualTo("PK-NB-01");
        }
    }

    @Test
    void gridWithoutExcelImportIsRejected() {
        grid(0);
        var invalid = request();
        assertThatThrownBy(() -> service.template(invalid)).isInstanceOf(ValidationException.class);
    }

    @Test
    void sheetNamesStayUnique() {
        Set<String> used = new HashSet<>();
        assertThat(DocGridImportService.sheetName("Bộ phận", 0, used)).isEqualTo("Bộ phận");
        assertThat(DocGridImportService.sheetName("Bộ phận", 1, used)).isEqualTo("Bộ phận (2)");
        assertThat(DocGridImportService.sheetName(" ", 2, used)).isEqualTo("Sheet3");
    }
}
