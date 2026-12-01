package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.PreservationBookDto;
import com.fis.inventory.entity.DocSignature;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.model.mapper.PreservationBookMapper;
import com.fis.inventory.repository.DocSignatureRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.PreservationBookRepository;
import com.fis.inventory.repository.PreservationLogRepository;
import com.fis.inventory.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * "Ngày mở sổ" (md Sổ theo dõi bảo quản: = ngày bìa sổ được duyệt) — không có cột riêng, tính khi đọc: duyệt trong hệ
 * thống lấy ngày chữ ký SIGNED cuối, gửi duyệt bên ngoài lấy Ngày phê duyệt.
 */
class PreservationBookOpenedDateTest {

    private PreservationBookRepository bookRepository;
    private DocSignatureRepository signatureRepository;
    private PreservationBookMapper mapper;
    private PreservationBookServiceImpl service;

    @BeforeEach
    void setUp() {
        bookRepository = mock(PreservationBookRepository.class);
        signatureRepository = mock(DocSignatureRepository.class);
        mapper = mock(PreservationBookMapper.class);
        service = new PreservationBookServiceImpl(
                bookRepository,
                mock(PreservationLogRepository.class),
                mock(WarehouseRepository.class),
                mock(GoodsCategoryRepository.class),
                mock(PreservationBookExcelHelper.class),
                mock(PreservationDiaryExcelHelper.class),
                mapper,
                mock(MessageHelper.class),
                mock(com.fis.inventory.repository.GoodsRepository.class),
                mock(DocNoGenerator.class),
                signatureRepository,
                mock(PreservationBookApprovalFlow.class),
                mock(PreservationBookDocumentService.class),
                mock(com.fis.file.document.pdf.PdfConverter.class),
                TestCatalogs.preservationDocConfig());
    }

    private PreservationBookDto load(String approvalStatus, String submitMode, LocalDate extApprovalDate) {
        PreservationBookDto row = new PreservationBookDto();
        row.setId(7L);
        row.setApprovalStatus(approvalStatus);
        row.setSignSubmitMode(submitMode);
        row.setExtApprovalDate(extApprovalDate);
        PreservationBook entity = new PreservationBook();
        entity.setBookId(7L);
        when(bookRepository.findById(7L)).thenReturn(Optional.of(entity));
        when(mapper.toDto(any(PreservationBook.class))).thenReturn(row);
        return service.getById(7L);
    }

    private static DocSignature signature(String result, LocalDateTime signedAt) {
        return DocSignature.builder().ownerTable("PRESERVATION_BOOK").ownerId(7L).signResult(result)
                .signedAt(signedAt).build();
    }

    @Test
    @DisplayName("Duyệt trong hệ thống: ngày chữ ký SIGNED cuối (bước ký cuối = lúc bìa được duyệt)")
    void internal_lastSignedDate() {
        when(signatureRepository.findByOwnerTableAndOwnerIdIn(eq("PRESERVATION_BOOK"), anyCollection())).thenReturn(List.of(
                signature("SIGNED", LocalDateTime.of(2026, 10, 20, 9, 0)),
                signature("SIGNED", LocalDateTime.of(2026, 10, 22, 16, 30)),
                signature("REJECTED", LocalDateTime.of(2026, 10, 25, 8, 0))));

        assertThat(load("DaDuyet", "INTERNAL", null).getOpenedDate()).isEqualTo(LocalDate.of(2026, 10, 22));
    }

    @Test
    @DisplayName("Gửi duyệt bên ngoài: Ngày phê duyệt của văn bản, không đọc chữ ký")
    void external_approvalDate() {
        PreservationBookDto result = load("DaDuyet", "EXTERNAL", LocalDate.of(2026, 10, 15));

        assertThat(result.getOpenedDate()).isEqualTo(LocalDate.of(2026, 10, 15));
        verify(signatureRepository, never()).findByOwnerTableAndOwnerIdIn(eq("PRESERVATION_BOOK"), anyCollection());
    }

    @Test
    @DisplayName("Sổ chưa duyệt (Chờ duyệt) thì chưa có Ngày mở sổ")
    void notApproved_empty() {
        assertThat(load("ChoDuyet", "INTERNAL", null).getOpenedDate()).isNull();
    }

    @Test
    @DisplayName("Sổ duyệt trước luồng ký 4 bước (không có chữ ký): để trống, không đoán")
    void legacyWithoutSignature_empty() {
        when(signatureRepository.findByOwnerTableAndOwnerIdIn(eq("PRESERVATION_BOOK"), anyCollection()))
                .thenReturn(List.of());

        assertThat(load("DaDuyet", null, null).getOpenedDate()).isNull();
    }
}
