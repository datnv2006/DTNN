package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.file.document.DocumentGenerator;
import com.fis.file.document.model.DocxFillData;
import com.fis.file.service.FileStorageManager;
import com.fis.file.service.FileStorageService;
import com.fis.inventory.dto.PreservationBookDto;
import com.fis.inventory.dto.PreservationLogDto;
import com.fis.inventory.entity.DocType;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.model.response.DocumentFileRes;
import com.fis.inventory.model.response.FileDownloadDto;
import com.fis.inventory.repository.DocTypeRepository;
import com.fis.inventory.service.DocumentService;
import com.fis.inventory.service.PreservationLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** "Xem văn bản" Sổ theo dõi bảo quản trả đúng tệp theo hình thức + trạng thái (hanx chốt 17/10/2026). */
class PreservationBookDocumentServiceTest {

    private DocumentService documentService;
    private DocumentGenerator generator;
    private PreservationLogService logService;
    private PreservationBookDocumentService service;

    @BeforeEach
    void setUp() throws Exception {
        documentService = mock(DocumentService.class);
        generator = mock(DocumentGenerator.class);
        logService = mock(PreservationLogService.class);
        DocTypeRepository docTypeRepository = mock(DocTypeRepository.class);
        DocType docType = new DocType();
        docType.setTemplatePath("doc-templates/so-bao-quan/STD-m05-hd.docx");
        when(docTypeRepository.findFirstByDocTypeCode("STD")).thenReturn(Optional.of(docType));
        FileStorageManager storageManager = mock(FileStorageManager.class);
        FileStorageService storage = mock(FileStorageService.class);
        when(storageManager.getDefault()).thenReturn(storage);
        when(storage.get(null, "doc-templates/so-bao-quan/STD-m05-hd.docx")).thenReturn(new byte[]{1});
        when(generator.fillToPdf(any(), any(), anyString())).thenReturn("pdf-moi".getBytes());
        service = new PreservationBookDocumentService(docTypeRepository, storageManager, generator, documentService,
                logService, mock(MessageHelper.class));
    }

    private static PreservationBook entity(String status, String mode, String fileKey) {
        PreservationBook e = new PreservationBook();
        e.setBookId(7L);
        e.setBookNo("STD-0001-2026");
        e.setApprovalStatus(status);
        e.setSignSubmitMode(mode);
        e.setCurrentFileKey(fileKey);
        return e;
    }

    private static PreservationBookDto dto() {
        PreservationBookDto dto = new PreservationBookDto();
        dto.setId(7L);
        dto.setBookNo("STD-0001-2026");
        return dto;
    }

    @Test
    @DisplayName("Sổ Đã duyệt ký trong hệ thống: trả FILE KÝ CUỐI CÙNG ở CURRENT_FILE_KEY, không sinh lại")
    void view_approvedInternalReturnsLastSignedFile() throws Exception {
        when(documentService.getFileContentByPath("k4.pdf"))
                .thenReturn(Optional.of(FileDownloadDto.builder().content("da-ky".getBytes()).fileName("x").build()));

        var file = service.view(entity("DaDuyet", "INTERNAL", "k4.pdf"), PreservationBookDocumentServiceTest::dto);

        assertThat(new String(file.content())).isEqualTo("da-ky");
        assertThat(file.fileName()).isEqualTo("so-theo-doi-bao-quan-STD-0001-2026.pdf");
        verify(generator, never()).fillToPdf(any(), any(), anyString());
    }

    @Test
    @DisplayName("Gửi duyệt bên ngoài: trả FILE SCAN mới nhất đã tải lên (EXTERNAL_APPROVAL)")
    void view_externalReturnsScan() {
        DocumentFileRes old = DocumentFileRes.builder().fileId(3L).build();
        DocumentFileRes latest = DocumentFileRes.builder().fileId(9L).build();
        when(documentService.getFilesByObjectAndRole("PRESERVATION_BOOK", 7L, "EXTERNAL_APPROVAL"))
                .thenReturn(List.of(latest, old));
        when(documentService.getFileContentForDownload(9L)).thenReturn(Optional.of(
                FileDownloadDto.builder().content("scan".getBytes()).fileName("ban-ky.pdf").build()));

        var file = service.view(entity("DaDuyet", "EXTERNAL", null), PreservationBookDocumentServiceTest::dto);

        assertThat(new String(file.content())).isEqualTo("scan");
        assertThat(file.fileName()).isEqualTo("ban-ky.pdf");
    }

    @Test
    @DisplayName("Sổ duyệt ngoài TRƯỚC 17/10 (không bắt tải file scan): sinh từ mẫu, không báo lỗi")
    void view_legacyExternalWithoutScanRendersTemplate() {
        when(documentService.getFilesByObjectAndRole(any(), any(), any())).thenReturn(List.of());

        var file = service.view(entity("DaDuyet", "EXTERNAL", null), PreservationBookDocumentServiceTest::dto);

        assertThat(new String(file.content())).isEqualTo("pdf-moi");
    }

    @Test
    @DisplayName("Đọc lỗi bản ký hiện hành: trả bản ĐÓNG BĂNG lúc trình, không sinh lại (bản sinh lại không có chữ ký)")
    void view_signedUnreadableFallsBackToFrozen() throws Exception {
        when(documentService.getFileContentByPath("k4.pdf")).thenReturn(Optional.empty());
        when(documentService.getFilesByObjectAndRole("PRESERVATION_BOOK", 7L, "GENERATED_DOCUMENT"))
                .thenReturn(List.of(DocumentFileRes.builder().fileId(5L).build()));
        when(documentService.getFileContentForDownload(5L)).thenReturn(Optional.of(
                FileDownloadDto.builder().content("dong-bang".getBytes()).fileName("so.pdf").build()));

        var file = service.view(entity("DaDuyet", "INTERNAL", "k4.pdf"), PreservationBookDocumentServiceTest::dto);

        assertThat(new String(file.content())).isEqualTo("dong-bang");
        verify(generator, never()).fillToPdf(any(), any(), anyString());
    }

    @Test
    @DisplayName("Mất cả bản ký lẫn bản đóng băng: báo lỗi, không trả bản không chữ ký như văn bản đã duyệt")
    void view_signedAndFrozenMissingFails() {
        when(documentService.getFileContentByPath("k4.pdf")).thenReturn(Optional.empty());
        when(documentService.getFilesByObjectAndRole(any(), any(), any())).thenReturn(List.of());

        var signedBook = entity("DaDuyet", "INTERNAL", "k4.pdf");

        assertThatThrownBy(() -> service.view(signedBook, PreservationBookDocumentServiceTest::dto))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("Dự thảo / Từ chối: sinh từ mẫu bằng dữ liệu hiện tại (bỏ qua bản ký dở của lượt bị từ chối)")
    void view_draftOrRejectedRendersFromTemplate() {
        var draft = service.view(entity("DuThao", null, null), PreservationBookDocumentServiceTest::dto);
        var rejected = service.view(entity("TuChoi", "INTERNAL", "k2.pdf"), PreservationBookDocumentServiceTest::dto);

        assertThat(new String(draft.content())).isEqualTo("pdf-moi");
        assertThat(new String(rejected.content())).isEqualTo("pdf-moi");
        verify(documentService, never()).getFileContentByPath(anyString());
    }

    @Test
    @DisplayName("Đóng băng lúc Gửi duyệt: lưu PDF vai GENERATED_DOCUMENT, trả khoá object đầy đủ của bản mới nhất")
    void freeze_storesAndReturnsFullKey() {
        when(documentService.getFilesByObjectAndRole("PRESERVATION_BOOK", 7L, "GENERATED_DOCUMENT")).thenReturn(List.of(
                DocumentFileRes.builder().fileId(1L).filePath("ims/old.pdf").build(),
                DocumentFileRes.builder().fileId(5L).filePath("ims/generated/so-7.pdf").build()));

        assertThat(service.freeze(dto())).isEqualTo("ims/generated/so-7.pdf");
        verify(documentService).uploadAndLinkDocument(any(), anyString(), anyString(), eq("PRESERVATION_BOOK"),
                eq(7L), eq("GENERATED_DOCUMENT"));
    }

    @Test
    @DisplayName("Điền mẫu: nhật ký đi qua LƯỚI NHAT_KY; cột ký = người kiểm tra lần đó (không phải thủ kho)")
    void fillData_logGridUsesInspectorName() {
        PreservationBookDto book = dto();
        book.setBranchName("Khu vực Hà Nội");
        book.setLotName("Lô 02-1");
        book.setCompartmentName("Ngăn 113");
        book.setBuildingName("Kho A1");
        book.setKeeper("Nguyễn Văn Kho");
        book.setQty(new BigDecimal("1250000.500"));
        book.setUomName("kg");
        book.setImportFromDate(LocalDate.of(2026, 9, 1));
        book.setImportToDate(LocalDate.of(2026, 9, 30));
        PreservationLogDto signed = new PreservationLogDto();
        signed.setLogDate(LocalDateTime.of(2026, 10, 1, 8, 30));
        signed.setPerformer("Trần Thị Kiểm");
        signed.setSigned(true);
        signed.setSignerName("Trần Thị Kiểm");
        PreservationLogDto unsigned = new PreservationLogDto();

        DocxFillData data = PreservationBookFillData.of(book, List.of(signed, unsigned));

        Map<String, String> p = data.getPlaceholders();
        assertThat(p).containsEntry("${CHI_CUC}", "CHI CỤC DỰ TRỮ NHÀ NƯỚC KHU VỰC HÀ NỘI")
                .containsEntry("${VI_TRI}", "Lô 02-1 / Ngăn 113 / Kho A1")
                .containsEntry("${SO_LUONG}", "1.250.000,5 kg")
                .containsEntry("${THOI_GIAN_NHAP}", "từ ngày 01/09/2026 đến ngày 30/09/2026")
                .containsEntry("${THU_KHO}", "Nguyễn Văn Kho");
        List<Map<String, String>> rows = data.getGridRows().get(PreservationBookFillData.LOG_GRID);
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsEntry("${NK_STT}", "1").containsEntry("${NK_NGAY}", "01/10/2026 08:30")
                .containsEntry("${NK_KY_TEN}", "Trần Thị Kiểm ✓ Đã ký số");
        assertThat(rows.get(1)).containsEntry("${NK_KY_TEN}", "");
        assertThat(data.hasGrids()).isTrue();
    }

    @Test
    @DisplayName("Chi cục đã có chữ 'Chi cục' thì giữ nguyên, chỉ viết hoa")
    void orgHeader_keepsChiCucPrefix() {
        assertThat(PreservationBookFillData.orgHeader("Chi cục DTNN khu vực Hà Nội"))
                .isEqualTo("CHI CỤC DTNN KHU VỰC HÀ NỘI");
        assertThat(PreservationBookFillData.orgHeader(null)).isEqualTo("CHI CỤC DỰ TRỮ NHÀ NƯỚC KHU VỰC ……");
    }

    @Test
    @DisplayName("Xem văn bản form trống (So-bao-quan.md dòng 129): các ô trang bìa trống in '……'")
    void fillData_emptyCoverPrintsDots() {
        DocxFillData data = PreservationBookFillData.of(new com.fis.inventory.dto.PreservationBookDto(), List.of());

        assertThat(data.getPlaceholders())
                .containsEntry("${SO_SO}", "……")
                .containsEntry("${DIEM_KHO}", "……")
                .containsEntry("${VI_TRI}", "……")
                .containsEntry("${LOAI_HANG}", "……")
                .containsEntry("${TEN_HANG}", "……")
                .containsEntry("${THU_KHO}", "……")
                .containsEntry("${SO_LUONG}", "……")
                .containsEntry("${THOI_GIAN_NHAP}", "……")
                .containsEntry("${PHUONG_THUC_BQ}", "……")
                // Chưa đóng / chưa mở lại: cả nhãn lẫn giá trị trống (chỉ in khi đã phát sinh)
                .containsEntry("${NHAN_NGAY_DONG}", "")
                .containsEntry("${NGAY_DONG_SO}", "")
                .containsEntry("${NHAN_NGAY_MO_LAI}", "")
                .containsEntry("${NGAY_MO_LAI}", "");
    }

    @Test
    @DisplayName("Bìa sổ: Thời gian nhập hàng 'từ ngày … đến ngày …'; đã đóng / mở lại thì in nhãn + ngày (tester TC_0243, TC_0300)")
    void fillData_importPeriodAndCloseReopenDates() {
        var book = new com.fis.inventory.dto.PreservationBookDto();
        book.setImportFromDate(java.time.LocalDate.of(2026, 10, 22));
        book.setImportToDate(java.time.LocalDate.of(2026, 10, 22));
        book.setClosedAt(java.time.LocalDateTime.of(2026, 10, 26, 9, 30));
        book.setReopenedAt(java.time.LocalDateTime.of(2026, 10, 26, 15, 0));

        DocxFillData data = PreservationBookFillData.of(book, List.of());

        assertThat(data.getPlaceholders())
                .containsEntry("${THOI_GIAN_NHAP}", "từ ngày 22/10/2026 đến ngày 22/10/2026")
                .containsEntry("${NHAN_NGAY_DONG}", "Ngày đóng sổ")
                .containsEntry("${NGAY_DONG_SO}", "26/10/2026")
                .containsEntry("${NHAN_NGAY_MO_LAI}", "Ngày mở lại")
                .containsEntry("${NGAY_MO_LAI}", "26/10/2026");
    }

    @Test
    @DisplayName("Sổ trình trước 17/10 (Chờ duyệt, không có file ký): sinh từ mẫu")
    void view_legacyPendingRendersFromTemplate() throws Exception {
        ArgumentCaptor<DocxFillData> data = ArgumentCaptor.forClass(DocxFillData.class);

        var file = service.view(entity("ChoDuyet", null, null), PreservationBookDocumentServiceTest::dto);

        assertThat(new String(file.content())).isEqualTo("pdf-moi");
        verify(generator).fillToPdf(any(), data.capture(), anyString());
        assertThat(data.getValue().getPlaceholders()).containsEntry("${SO_SO}", "STD-0001-2026");
    }
}
