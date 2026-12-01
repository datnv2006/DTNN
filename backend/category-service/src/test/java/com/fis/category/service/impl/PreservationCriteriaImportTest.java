package com.fis.category.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fis.category.entity.Goods;
import com.fis.category.entity.PreservationCriteria;
import com.fis.category.model.mapper.PreservationCriteriaMapper;
import com.fis.category.repository.GoodsCategoryRepository;
import com.fis.category.repository.GoodsRepository;
import com.fis.category.repository.PreservationCriteriaRepository;
import com.fis.category.repository.PreservationCriteriaValueRepository;
import com.fis.category.repository.RegulationTypeRepository;
import com.fis.category.service.PreservationCriteriaService;
import com.fis.core.helper.MessageHelper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Nhập từ file (chi_tieu_so_bq.md): trùng Mã chỉ tiêu đã có → dòng lỗi, không ghi đè bản ghi cũ. */
@ExtendWith(MockitoExtension.class)
class PreservationCriteriaImportTest {

    private static final String[] HEADERS = {"Mã chỉ tiêu", "Tên chỉ tiêu", "Loại hàng", "Tên hàng", "Loại kiểm tra",
            "Kiểu dữ liệu"};

    @Mock private PreservationCriteriaRepository repo;
    @Mock private MessageHelper messageHelper;
    @Mock private PreservationCriteriaMapper mapper;
    @Mock private PreservationCriteriaValueRepository valueRepository;
    @Mock private GoodsCategoryRepository goodsCategoryRepository;
    @Mock private GoodsRepository goodsRepository;
    @Mock private ApDomainRepository apDomainRepository;
    @Mock private RegulationTypeRepository regulationTypeRepository;

    private PreservationCriteriaServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PreservationCriteriaServiceImpl(messageHelper, mapper, valueRepository, goodsCategoryRepository,
                goodsRepository, apDomainRepository, regulationTypeRepository);
        ReflectionTestUtils.setField(service, "repo", repo);

        lenient().when(messageHelper.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(messageHelper.getMessage(anyString(), any(Object[].class))).thenAnswer(inv -> {
            Object[] all = inv.getArguments();
            return "preservationCriteria.validation.code.duplicate".equals(all[0]) ? "Mã đã tồn tại: " + all[1]
                    : String.valueOf(all[0]);
        });
        when(goodsCategoryRepository.findIdsByTen("Lương thực")).thenReturn(List.of(77L));
        when(goodsRepository.findIdsByName("Gạo tẻ")).thenReturn(List.of(8L));
        Goods rice = Goods.builder().goodsId(8L).goodsCategoryId(77L).build();
        when(goodsRepository.findAllById(List.of(8L))).thenReturn(List.of(rice));
        when(apDomainRepository.findByTypeActive("STORAGE_CHECK"))
                .thenReturn(List.of(ApDomain.builder().type("STORAGE_CHECK").code("0").name("Hàng ngày").build()));
    }

    @Test
    void existingCodeIsRowErrorAndIsNotOverwritten() throws Exception {
        PreservationCriteria existing = PreservationCriteria.builder().criteriaCode("CT-MAU-01").criteriaName("Độ ẩm")
                .checkType("0").build();
        when(repo.findByCriteriaCode("CT-MAU-01")).thenReturn(Optional.of(existing));
        when(repo.findByCriteriaCode("CT-MOI-01")).thenReturn(Optional.empty());

        PreservationCriteriaService.ImportResultDto result = service.importExcel(file(
                new String[]{"CT-MAU-01", "Tên mới", "Lương thực", "Gạo tẻ", "Hàng ngày", "Số"},
                new String[]{"CT-MOI-01", "Chỉ tiêu mới", "Lương thực", "Gạo tẻ", "Hàng ngày", "Số"}));

        assertThat(result.isHasError()).isTrue();
        assertThat(result.getCreatedCount()).isEqualTo(1);
        assertThat(result.getUpdatedCount()).isZero();
        assertThat(result.getFailedCount()).isEqualTo(1);

        ArgumentCaptor<PreservationCriteria> saved = ArgumentCaptor.forClass(PreservationCriteria.class);
        verify(repo, times(1)).save(saved.capture());
        assertThat(saved.getValue().getCriteriaCode()).isEqualTo("CT-MOI-01");
        assertThat(existing.getCriteriaName()).isEqualTo("Độ ẩm");

        try (Workbook out = WorkbookFactory.create(new ByteArrayInputStream(result.getFileData()))) {
            Row first = out.getSheetAt(0).getRow(1);
            assertThat(first.getCell(HEADERS.length + 1).getStringCellValue()).isEqualTo("Mã đã tồn tại: CT-MAU-01");
        }
    }

    private static MockMultipartFile file(String[]... rows) throws Exception {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet();
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                header.createCell(i).setCellValue(HEADERS[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < rows[r].length; c++) {
                    row.createCell(c).setCellValue(rows[r][c]);
                }
            }
            wb.write(out);
            return new MockMultipartFile("file", "chi-tieu.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());
        }
    }
}
