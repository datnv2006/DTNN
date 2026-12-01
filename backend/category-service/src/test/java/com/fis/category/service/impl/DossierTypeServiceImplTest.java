package com.fis.category.service.impl;

import com.fis.category.dto.DossierTypeDto;
import com.fis.category.entity.DossierType;
import com.fis.category.model.mapper.DossierTypeMapper;
import com.fis.category.model.request.DossierTypeFilterRequest;
import com.fis.category.repository.DossierTypeRepository;
import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test cho {@link DossierTypeServiceImpl}. Mỗi luật nghiệp vụ có tối thiểu 1 happy-path
 * và 1 error-path. Repository/Mapper/MessageHelper được mock; {@code repo} kế thừa từ
 * {@link com.fis.data.service.impl.BaseServiceImpl} được set qua {@link ReflectionTestUtils}.
 *
 * @author system
 * @since 2026-07-28
 */
@ExtendWith(MockitoExtension.class)
class DossierTypeServiceImplTest {

    @Mock
    private DossierTypeRepository repository;

    @Mock
    private DossierTypeMapper mapper;

    @Mock
    private MessageHelper messageHelper;

    /** Checklist DOSSIER_TYPE_DOC — mock để test này chỉ soi luật của loại hồ sơ. */
    @Mock
    private DossierTypeDocSync docSync;

    private DossierTypeServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DossierTypeServiceImpl(messageHelper, mapper, docSync, repository);
        ReflectionTestUtils.setField(service, "repo", repository);
    }

    private DossierType entity(Long id, String code, String name, String processCode, Integer status) {
        return DossierType.builder()
                .dossierTypeId(id)
                .code(code)
                .name(name)
                .processCode(processCode)
                .status(status)
                .build();
    }

    private DossierTypeDto dto(Long id, String code, String name, String processCode, Integer status) {
        return DossierTypeDto.builder()
                .dossierTypeId(id)
                .code(code)
                .name(name)
                .processCode(processCode)
                .status(status)
                .build();
    }

    // ===================== getDossierTypeById =====================

    @Test
    void getDossierTypeById_found_returnsDto() {
        DossierType e = entity(1L, "DT001", "Ho so cap phep", "PROC01", 1);
        DossierTypeDto d = dto(1L, "DT001", "Ho so cap phep", "PROC01", 1);
        when(repository.findById(1L)).thenReturn(Optional.of(e));
        when(mapper.toDossierTypeDto(e)).thenReturn(d);

        DossierTypeDto result = service.getDossierTypeById(1L);

        assertThat(result).isEqualTo(d);
    }

    @Test
    void getDossierTypeById_notFound_throwsValidationException() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getDossierTypeById(99L))
                .isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("dossierType.notFound", 99L);
    }

    // ===================== search =====================

    @Test
    void searchDossierTypes_emptyFilterAndNoPagination_usesDefaultPageAndSort() {
        SearchRequest<DossierTypeFilterRequest> request = new SearchRequest<>();
        Page<DossierType> page = new PageImpl<>(Collections.emptyList());
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);

        PageableResponse<DossierTypeDto> result = service.searchDossierTypes(request);

        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isZero();
    }

    @Test
    void searchDossierTypes_withFilterAndPagination_mapsPageContent() {
        SearchRequest<DossierTypeFilterRequest> request = new SearchRequest<>();
        DossierTypeFilterRequest filter = new DossierTypeFilterRequest();
        filter.setCode("DT");
        filter.setKeyword("ho so");
        request.setFilter(filter);
        Pagination pagination = new Pagination();
        pagination.setPage(2);
        pagination.setSize(5);
        request.setPagination(pagination);

        DossierType e = entity(1L, "DT001", "Ho so cap phep", "PROC01", 1);
        DossierTypeDto d = dto(1L, "DT001", "Ho so cap phep", "PROC01", 1);
        Page<DossierType> page = new PageImpl<>(List.of(e));
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);
        when(mapper.toDossierTypeDto(e)).thenReturn(d);

        PageableResponse<DossierTypeDto> result = service.searchDossierTypes(request);

        assertThat(result.getContent()).containsExactly(d);
    }

    // ===================== addNewDossierType =====================

    @Test
    void addNewDossierType_missingCode_throwsValidationException() {
        DossierTypeDto d = dto(null, null, "Ten", "PROC01", 1);

        assertThatThrownBy(() -> service.addNewDossierType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("dossierType.validation.code.required");
    }

    @Test
    void addNewDossierType_missingName_throwsValidationException() {
        DossierTypeDto d = dto(null, "DT001", null, "PROC01", 1);

        assertThatThrownBy(() -> service.addNewDossierType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("dossierType.validation.name.required");
    }

    @Test
    void addNewDossierType_missingProcessCode_throwsValidationException() {
        DossierTypeDto d = dto(null, "DT001", "Ten", null, 1);

        assertThatThrownBy(() -> service.addNewDossierType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("dossierType.validation.processCode.required");
    }

    @Test
    void addNewDossierType_duplicateCode_throwsValidationException() {
        DossierTypeDto d = dto(null, "DT001", "Ten", "PROC01", 1);
        when(repository.existsByCode("DT001")).thenReturn(true);

        assertThatThrownBy(() -> service.addNewDossierType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("dossierType.validation.code.duplicate", "DT001");
    }

    @Test
    void addNewDossierType_missingStatus_throwsValidationException() {
        DossierTypeDto d = dto(null, "DT001", "Ho so cap phep", "PROC01", null);
        assertThatThrownBy(() -> service.addNewDossierType(d)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("dossierType.validation.status.required");
    }

    @Test
    void addNewDossierType_success_setsCreatedAudit() {
        DossierTypeDto d = dto(null, "DT001", "Ho so cap phep", "PROC01", 1);
        DossierType mapped = entity(null, "DT001", "Ho so cap phep", "PROC01", 1);
        when(repository.existsByCode("DT001")).thenReturn(false);
        when(mapper.toDossierTypeEntity(d)).thenReturn(mapped);
        when(repository.save(mapped)).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toDossierTypeDto(mapped)).thenReturn(dto(1L, "DT001", "Ho so cap phep", "PROC01", 1));

        DossierTypeDto result = service.addNewDossierType(d);

        assertThat(mapped.getStatus()).isEqualTo(1);
        assertThat(mapped.getCreatedAt()).isNotNull();
        assertThat(result.getCode()).isEqualTo("DT001");
        verify(repository).save(mapped);
    }

    @Test
    void addNewDossierType_withStatusProvided_keepsProvidedStatus() {
        DossierTypeDto d = dto(null, "DT002", "Ho so khac", "PROC02", 0);
        DossierType mapped = entity(null, "DT002", "Ho so khac", "PROC02", 0);
        when(repository.existsByCode("DT002")).thenReturn(false);
        when(mapper.toDossierTypeEntity(d)).thenReturn(mapped);
        when(repository.save(mapped)).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toDossierTypeDto(mapped)).thenReturn(dto(2L, "DT002", "Ho so khac", "PROC02", 0));

        service.addNewDossierType(d);

        assertThat(mapped.getStatus()).isZero();
    }

    // ===================== updateDossierType =====================

    @Test
    void updateDossierType_missingId_throwsValidationException() {
        DossierTypeDto d = dto(null, "DT001", "Ten", "PROC01", 1);

        assertThatThrownBy(() -> service.updateDossierType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("dossierType.validation.id.required");
    }

    @Test
    void updateDossierType_missingStatus_throwsValidationException() {
        DossierTypeDto d = dto(1L, "DT001", "Ten", "PROC01", null);

        assertThatThrownBy(() -> service.updateDossierType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("dossierType.validation.status.required");
    }

    @Test
    void updateDossierType_notFound_throwsValidationException() {
        DossierTypeDto d = dto(1L, "DT001", "Ten", "PROC01", 1);
        when(repository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateDossierType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("dossierType.notFound", 1L);
    }

    @Test
    void updateDossierType_duplicateCode_throwsValidationException() {
        DossierTypeDto d = dto(1L, "DT001", "Ten moi", "PROC01", 1);
        DossierType existing = entity(1L, "DT001", "Ten cu", "PROC01", 1);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.existsByCodeAndIdNot("DT001", 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.updateDossierType(d)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("dossierType.validation.code.duplicate", "DT001");
    }

    @Test
    void updateDossierType_success_keepsOriginalCodeAndUpdatesOtherFields() {
        DossierTypeDto d = dto(1L, "DT999-attempted-change", "Ten moi", "PROC02", 0);
        DossierType existing = entity(1L, "DT001", "Ten cu", "PROC01", 1);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.existsByCodeAndIdNot("DT999-attempted-change", 1L)).thenReturn(false);
        when(repository.save(existing)).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toDossierTypeDto(existing)).thenReturn(dto(1L, "DT001", "Ten moi", "PROC02", 0));

        DossierTypeDto result = service.updateDossierType(d);

        // Code không đổi dù dto gửi lên code khác — readonly khi update
        assertThat(existing.getCode()).isEqualTo("DT001");
        assertThat(existing.getName()).isEqualTo("Ten moi");
        assertThat(existing.getProcessCode()).isEqualTo("PROC02");
        assertThat(existing.getStatus()).isZero();
        assertThat(existing.getUpdatedAt()).isNotNull();
        assertThat(result.getCode()).isEqualTo("DT001");
    }

    // ===================== deleteDossierType =====================

    @Test
    void deleteDossierType_notFound_throwsRuntimeException() {
        when(repository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteDossierType(1L))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Không tìm thấy loại hồ sơ");

        verify(repository, never()).save(any());
        verify(repository, never()).deleteById(any());
    }

    @Test
    void deleteDossierType_success_setsStatusInactiveAndSaves() {
        DossierType existing = entity(1L, "DT001", "Ten", "PROC01", 1);
        when(repository.findById(1L)).thenReturn(Optional.of(existing));

        service.deleteDossierType(1L);

        assertThat(existing.getStatus()).isZero();
        verify(repository, times(1)).save(existing);
        verify(repository, never()).deleteById(anyLong());
    }

    // ===================== getActiveDossierTypes =====================

    @Test
    void getActiveDossierTypes_returnsListOrderedByCode() {
        DossierType e1 = entity(1L, "DT001", "A", "PROC01", 1);
        DossierType e2 = entity(2L, "DT002", "B", "PROC02", 1);
        when(repository.findByStatusOrderByCodeAsc(1)).thenReturn(List.of(e1, e2));
        when(mapper.toDossierTypeDtos(List.of(e1, e2)))
                .thenReturn(List.of(dto(1L, "DT001", "A", "PROC01", 1), dto(2L, "DT002", "B", "PROC02", 1)));

        List<DossierTypeDto> result = service.getActiveDossierTypes();

        assertThat(result).extracting(DossierTypeDto::getCode).containsExactly("DT001", "DT002");
    }

    // ===================== importExcel =====================

    @Test
    void importExcel_nullFile_throwsValidationException() {
        assertThatThrownBy(() -> service.importExcel(null)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("dossierType.validation.file.required");
    }

    @Test
    void importExcel_invalidFormat_throwsValidationException() {
        MultipartFile file = new MockMultipartFile("file", "data.csv", "text/csv", "a,b".getBytes());

        assertThatThrownBy(() -> service.importExcel(file)).isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage("dossierType.validation.file.invalidFormat");
    }

    @Test
    void importExcel_success_upsertsNewRowByCode() throws Exception {
        byte[] xlsx = buildSampleWorkbook();
        MultipartFile file = new MockMultipartFile("file", "dossier-type.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsx);

        when(repository.findByCode("DT001")).thenReturn(Optional.empty());
        when(repository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(mapper.toDossierTypeDtos(any())).thenReturn(List.of(dto(1L, "DT001", "Ho so moi", "PROC01", 1)));

        List<DossierTypeDto> result = service.importExcel(file);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getCode()).isEqualTo("DT001");
    }

    private byte[] buildSampleWorkbook() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Sheet1");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Ma");
            header.createCell(1).setCellValue("Ten");
            header.createCell(2).setCellValue("Quy trinh");
            header.createCell(3).setCellValue("Trang thai");

            Row data = sheet.createRow(1);
            data.createCell(0).setCellValue("DT001");
            data.createCell(1).setCellValue("Ho so moi");
            data.createCell(2).setCellValue("PROC01");
            data.createCell(3).setCellValue("Hoạt động");

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        }
    }

    // ===================== exportToExcel =====================

    @Test
    void exportToExcel_generatesNonEmptyWorkbookBytes() {
        List<DossierTypeDto> data = List.of(dto(1L, "DT001", "Ho so cap phep", "PROC01", 1));

        byte[] result = service.exportToExcel(data);

        assertThat(result).isNotEmpty();
    }
}
