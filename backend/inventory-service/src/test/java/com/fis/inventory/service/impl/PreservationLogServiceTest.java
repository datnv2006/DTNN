package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.PreservationCriteriaOptionDto;
import com.fis.inventory.dto.PreservationLogDto;
import com.fis.inventory.dto.PreservationLogItemDto;
import com.fis.inventory.entity.DocSignature;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.entity.PreservationLog;
import com.fis.inventory.entity.PreservationLogItem;
import com.fis.inventory.dto.PreservationIncidentFileDto;
import com.fis.inventory.model.mapper.PreservationBookMapper;
import com.fis.inventory.model.request.PreservationIncidentRequest;
import com.fis.inventory.repository.DocSignatureRepository;
import com.fis.inventory.repository.PreservationBookRepository;
import com.fis.inventory.repository.PreservationLogItemRepository;
import com.fis.inventory.repository.PreservationLogRepository;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Ghi chép bảo quản theo đặc tả {@code So-bao-quan.md} (BA gửi 2026-09-30): khi nào được thêm/sửa,
 * trường bắt buộc, tóm tắt kết quả và nạp chỉ tiêu theo Loại kiểm tra.
 */
class PreservationLogServiceTest {

    private PreservationBookRepository bookRepository;
    private PreservationLogRepository logRepository;
    private PreservationLogItemRepository itemRepository;
    private DocSignatureRepository signatureRepository;
    private PreservationIncidentAttachments incidentAttachments;
    private PreservationLogServiceImpl service;

    @BeforeEach
    void setUp() {
        bookRepository = mock(PreservationBookRepository.class);
        logRepository = mock(PreservationLogRepository.class);
        itemRepository = mock(PreservationLogItemRepository.class);
        signatureRepository = mock(DocSignatureRepository.class);
        PreservationBookMapper mapper = mock(PreservationBookMapper.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        // Trả thẳng key (và tham số) để test đọc được lỗi nào bị ném.
        when(messageHelper.getMessage(anyString())).thenAnswer(call -> call.getArgument(0));
        when(messageHelper.getMessage(anyString(), any(Object[].class))).thenAnswer(call ->
                call.getArgument(0) + ":" + call.getArgument(1));
        incidentAttachments = mock(PreservationIncidentAttachments.class);
        service = new PreservationLogServiceImpl(bookRepository, logRepository, itemRepository, signatureRepository,
                mapper, messageHelper, incidentAttachments);

        when(mapper.toLogEntity(any(PreservationLogDto.class))).thenAnswer(call -> {
            PreservationLogDto dto = call.getArgument(0);
            PreservationLog entity = new PreservationLog();
            entity.setLogDate(dto.getLogDate());
            entity.setCheckType(dto.getCheckType());
            entity.setPerformer(dto.getPerformer());
            entity.setContent(dto.getContent());
            return entity;
        });
        when(mapper.toLogDto(any(PreservationLog.class))).thenAnswer(call -> {
            PreservationLog entity = call.getArgument(0);
            PreservationLogDto dto = new PreservationLogDto();
            dto.setId(entity.getLogId());
            dto.setResult(entity.getResult());
            dto.setContent(entity.getContent());
            return dto;
        });
        when(mapper.toLogItemEntity(any(PreservationLogItemDto.class))).thenAnswer(call -> {
            PreservationLogItemDto dto = call.getArgument(0);
            PreservationLogItem entity = new PreservationLogItem();
            entity.setCriteriaName(dto.getCriteriaName());
            entity.setIsPass(dto.getIsPass());
            entity.setFailReason(dto.getFailReason());
            entity.setRequirement(dto.getRequirement());
            return entity;
        });
        when(logRepository.save(any(PreservationLog.class))).thenAnswer(call -> {
            PreservationLog entity = call.getArgument(0);
            if (entity.getLogId() == null) {
                entity.setLogId(500L);
            }
            return entity;
        });
    }

    private PreservationBook book(String approvalStatus, String logStatus) {
        PreservationBook entity = new PreservationBook();
        entity.setBookId(7L);
        entity.setApprovalStatus(approvalStatus);
        entity.setLogStatus(logStatus);
        entity.setGoodsId(22L);
        when(bookRepository.findById(7L)).thenReturn(Optional.of(entity));
        return entity;
    }

    private PreservationLogItemDto item(String name, Integer isPass, String reason) {
        PreservationLogItemDto dto = new PreservationLogItemDto();
        dto.setCriteriaName(name);
        dto.setIsPass(isPass);
        dto.setFailReason(reason);
        return dto;
    }

    private PreservationLogDto validLog() {
        PreservationLogDto dto = new PreservationLogDto();
        dto.setCheckType("tuan");
        dto.setLogDate(LocalDateTime.of(2026, 9, 30, 8, 30));
        dto.setPerformer("Nguyễn Văn A");
        dto.setPin("123456");
        dto.setItems(new ArrayList<>(List.of(
                item("Màu sắc", 1, "lý do thừa"),
                item("Độ ẩm", 1, null),
                item("Côn trùng", 0, "Phát hiện mọt"))));
        return dto;
    }

    @Test
    @DisplayName("Thêm ghi chép ở sổ Đã duyệt + Đã mở: lưu kèm chỉ tiêu, tóm tắt N/M chỉ tiêu đạt")
    void addLog_onApprovedOpenBook_savesItemsAndSummary() {
        book("DaDuyet", "da-mo");

        PreservationLogDto result = service.addLog(7L, validLog());

        ArgumentCaptor<PreservationLog> logCaptor = ArgumentCaptor.forClass(PreservationLog.class);
        verify(logRepository).save(logCaptor.capture());
        PreservationLog saved = logCaptor.getValue();
        assertThat(saved.getBookId()).isEqualTo(7L);
        assertThat(saved.getGoodsId()).isEqualTo(22L);
        // Nhập mã cũ (chữ thường "tuan") → ghi mã STORAGE_CHECK mới: 1 = Hàng tuần.
        assertThat(saved.getCheckType()).isEqualTo("1");
        assertThat(saved.getResult()).isEqualTo("2/3 chỉ tiêu đạt");
        assertThat(result.getContent()).isEqualTo("2/3 chỉ tiêu đạt");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PreservationLogItem>> itemsCaptor = ArgumentCaptor.forClass(List.class);
        verify(itemRepository).saveAll(itemsCaptor.capture());
        List<PreservationLogItem> items = itemsCaptor.getValue();
        assertThat(items).hasSize(3);
        assertThat(items).extracting(PreservationLogItem::getLogId).containsOnly(500L);
        assertThat(items).extracting(PreservationLogItem::getSeqNo).containsExactly(1, 2, 3);
        // Đạt thì không giữ lý do; Không đạt giữ nguyên.
        assertThat(items.get(0).getFailReason()).isNull();
        assertThat(items.get(2).getFailReason()).isEqualTo("Phát hiện mọt");
    }

    @Test
    @DisplayName("Sổ Đã đóng / Chờ duyệt / Từ chối / Đã duyệt nhưng chưa mở: không thêm được ghi chép")
    void addLog_blockedWhenBookNotWritable() {
        book("DaDuyet", "da-dong");
        PreservationLogDto dto = validLog();
        assertThatThrownBy(() -> service.addLog(7L, dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("preservationBook.validation.log.bookClosed");

        book("ChoDuyet", "chua-mo");
        assertThatThrownBy(() -> service.addLog(7L, dto))
                .hasMessage("preservationBook.validation.log.bookNotOpen");

        book("TuChoi", "chua-mo");
        assertThatThrownBy(() -> service.addLog(7L, dto))
                .hasMessage("preservationBook.validation.log.bookNotOpen");

        verify(logRepository, never()).save(any());
    }

    @Test
    @DisplayName("Bug 26/10 (So-bao-quan.md): bìa Dự thảo KHÔNG thêm được ghi chép — chỉ sau khi bìa được duyệt")
    void addLog_blockedOnDraft() {
        book("DuThao", "chua-mo");
        PreservationLogDto dto = validLog();

        assertThatThrownBy(() -> service.addLog(7L, dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("preservationBook.validation.log.bookNotOpen");
        verify(logRepository, never()).save(any());
    }

    @Test
    @DisplayName("Thiếu Loại kiểm tra / Ngày kiểm tra / Người thực hiện → chặn đúng trường")
    void addLog_requiresGeneralFields() {
        book("DaDuyet", "da-mo");

        PreservationLogDto noType = validLog();
        noType.setCheckType(" ");
        assertThatThrownBy(() -> service.addLog(7L, noType))
                .hasMessage("preservationBook.validation.log.checkType.required");

        PreservationLogDto badType = validLog();
        badType.setCheckType("HANG_GIO");
        assertThatThrownBy(() -> service.addLog(7L, badType))
                .hasMessage("preservationBook.validation.log.checkType.required");

        PreservationLogDto noDate = validLog();
        noDate.setLogDate(null);
        assertThatThrownBy(() -> service.addLog(7L, noDate))
                .hasMessage("preservationBook.validation.log.logDate.required");

        PreservationLogDto noPerformer = validLog();
        noPerformer.setPerformer(null);
        assertThatThrownBy(() -> service.addLog(7L, noPerformer))
                .hasMessage("preservationBook.validation.log.performer.required");
    }

    @Test
    @DisplayName("Chỉ tiêu chưa tích Đạt/Không đạt, hoặc Không đạt mà thiếu lý do → liệt kê tên chỉ tiêu")
    void addLog_requiresResultAndReasonPerItem() {
        book("DaDuyet", "da-mo");

        PreservationLogDto unticked = validLog();
        unticked.getItems().add(item("Mùi", null, null));
        assertThatThrownBy(() -> service.addLog(7L, unticked))
                .hasMessageStartingWith("preservationBook.validation.log.item.resultRequired")
                .hasMessageContaining("Mùi");

        PreservationLogDto noReason = validLog();
        noReason.getItems().add(item("Vệ sinh kho", 0, "  "));
        assertThatThrownBy(() -> service.addLog(7L, noReason))
                .hasMessageStartingWith("preservationBook.validation.log.item.reasonRequired")
                .hasMessageContaining("Vệ sinh kho");

        verify(logRepository, never()).save(any());
    }

    @Test
    @DisplayName("Sửa / xóa ghi chép chỉ khi bìa còn Dự thảo; xóa thì xóa luôn chỉ tiêu của lần ghi")
    void updateAndDelete_onlyOnDraft() {
        book("DaDuyet", "da-mo");
        assertThatThrownBy(() -> service.updateLog(7L, 500L, validLog()))
                .hasMessage("preservationBook.validation.log.editNotDraft");
        assertThatThrownBy(() -> service.deleteLog(7L, 500L))
                .hasMessage("preservationBook.validation.log.editNotDraft");

        book("DuThao", "chua-mo");
        PreservationLog existing = new PreservationLog();
        existing.setLogId(500L);
        existing.setBookId(7L);
        when(logRepository.findById(500L)).thenReturn(Optional.of(existing));

        service.deleteLog(7L, 500L);

        verify(itemRepository).deleteByLogId(500L);
        // Chữ ký của dòng nằm ở DOC_SIGNATURE (không FK) — xóa dòng thì xóa luôn, không để mồ côi.
        verify(signatureRepository).deleteByOwnerTableAndOwnerId("PRESERVATION_LOG", 500L);
        verify(logRepository).delete(existing);
    }

    @Test
    @DisplayName("Sửa nội dung ghi chép thì gỡ chữ ký cũ và ký lại bằng PIN gửi kèm (lưu = đã ký)")
    void updateLog_resignsWithPin() {
        book("DuThao", "chua-mo");
        PreservationLog existing = new PreservationLog();
        existing.setLogId(500L);
        existing.setBookId(7L);
        when(logRepository.findById(500L)).thenReturn(Optional.of(existing));

        service.updateLog(7L, 500L, validLog());

        verify(signatureRepository).deleteByOwnerTableAndOwnerId("PRESERVATION_LOG", 500L);
        verify(signatureRepository).save(any(DocSignature.class));

        PreservationLogDto noPin = validLog();
        noPin.setPin(" ");
        assertThatThrownBy(() -> service.updateLog(7L, 500L, noPin))
                .hasMessage("preservationBook.validation.log.sign.required");
    }

    @Test
    @DisplayName("Đặc tả 12/10: chưa ký số (thiếu PIN) thì không lưu ghi chép; có PIN thì lưu kèm chữ ký, trạng thái Đã duyệt")
    void addLog_requiresSignature() {
        book("DaDuyet", "da-mo");
        PreservationLogDto noPin = validLog();
        noPin.setPin(null);
        assertThatThrownBy(() -> service.addLog(7L, noPin))
                .hasMessage("preservationBook.validation.log.sign.required");
        verify(logRepository, never()).save(any());

        when(signatureRepository.findFullName(any())).thenReturn("Trần Văn B");
        PreservationLogDto result = service.addLog(7L, validLog());

        ArgumentCaptor<DocSignature> saved = ArgumentCaptor.forClass(DocSignature.class);
        verify(signatureRepository).save(saved.capture());
        assertThat(saved.getValue().getOwnerId()).isEqualTo(500L);
        assertThat(saved.getValue().getSignerName()).isEqualTo("Trần Văn B");
        assertThat(result.getStatus()).isEqualTo("DA_DUYET");
        assertThat(result.getPin()).isNull();
    }

    private PreservationLog cancellableLog() {
        PreservationLog existing = new PreservationLog();
        existing.setLogId(500L);
        existing.setBookId(7L);
        when(logRepository.findById(500L)).thenReturn(Optional.of(existing));
        when(signatureRepository.existsByOwnerTableAndOwnerId("PRESERVATION_LOG", 500L)).thenReturn(true);
        return existing;
    }

    @Test
    @DisplayName("Đặc tả 12/10: Hủy ghi chép đã ký — lưu lý do, người + giờ hủy; trạng thái Đã hủy; được hủy cả khi bìa đã duyệt")
    void cancelLog_marksCancelled() {
        book("DaDuyet", "da-mo");
        PreservationLog log = cancellableLog();

        PreservationLogDto result = service.cancelLog(7L, 500L, "  Nhập nhầm kỳ kiểm tra  ");

        assertThat(log.getCancelReason()).isEqualTo("Nhập nhầm kỳ kiểm tra");
        assertThat(log.getCancelledAt()).isNotNull();
        assertThat(result.getStatus()).isEqualTo("DA_HUY");
    }

    @Test
    @DisplayName("Hủy ghi chép bị chặn: thiếu lý do, lý do quá 1000 ký tự, chưa ký số, đã hủy rồi")
    void cancelLog_guards() {
        book("DaDuyet", "da-mo");
        PreservationLog log = cancellableLog();
        assertThatThrownBy(() -> service.cancelLog(7L, 500L, "   "))
                .hasMessage("preservationBook.validation.log.cancel.reasonRequired");
        assertThatThrownBy(() -> service.cancelLog(7L, 500L, "x".repeat(1001)))
                .hasMessageContaining("preservationBook.validation.log.cancel.reasonTooLong");

        when(signatureRepository.existsByOwnerTableAndOwnerId("PRESERVATION_LOG", 500L)).thenReturn(false);
        assertThatThrownBy(() -> service.cancelLog(7L, 500L, "Lý do"))
                .hasMessage("preservationBook.validation.log.cancel.notSigned");

        log.setCancelledAt(LocalDateTime.of(2026, 10, 12, 9, 0));
        assertThatThrownBy(() -> service.cancelLog(7L, 500L, "Lý do"))
                .hasMessage("preservationBook.validation.log.cancelled");
        verify(logRepository, never()).save(any());
    }

    @Test
    @DisplayName("Dòng Đã hủy chỉ còn Xem: không sửa, không xóa, không ký")
    void cancelledLog_isReadOnly() {
        book("DuThao", "chua-mo");
        PreservationLog log = cancellableLog();
        log.setCancelledAt(LocalDateTime.of(2026, 10, 12, 9, 0));
        assertThatThrownBy(() -> service.updateLog(7L, 500L, validLog()))
                .hasMessage("preservationBook.validation.log.cancelled");
        assertThatThrownBy(() -> service.deleteLog(7L, 500L))
                .hasMessage("preservationBook.validation.log.cancelled");
        // Ký số chỉ có ở sổ Đã duyệt + Đã mở (bìa Dự thảo không còn ghi chép — bug 26/10).
        book("DaDuyet", "da-mo");
        assertThatThrownBy(() -> service.signLog(7L, 500L, "123456"))
                .hasMessage("preservationBook.validation.log.cancelled");
        verify(logRepository, never()).delete(any(PreservationLog.class));
    }

    private PreservationLog signableLog() {
        PreservationLog existing = new PreservationLog();
        existing.setLogId(500L);
        existing.setBookId(7L);
        existing.setPerformerPosition("Thủ kho");
        when(logRepository.findById(500L)).thenReturn(Optional.of(existing));
        PreservationLogItem passed = new PreservationLogItem();
        passed.setLogId(500L);
        passed.setCriteriaName("Màu sắc");
        passed.setIsPass(1);
        when(itemRepository.findByLogIdInOrderBySeqNoAscLogItemIdAsc(anyList())).thenReturn(List.of(passed));
        return existing;
    }

    @Test
    @DisplayName("Ký số dòng nhật ký: ghi DOC_SIGNATURE vai PERFORMER theo họ tên SYNC_USER, dòng trả về hiện đã ký")
    void signLog_savesSignatureOnDocSignature() {
        book("DaDuyet", "da-mo");
        PreservationLog log = signableLog();
        when(signatureRepository.findFullName(any())).thenReturn("Trần Văn B");
        when(signatureRepository.save(any(DocSignature.class))).thenAnswer(call -> call.getArgument(0));
        ArgumentCaptor<DocSignature> saved = ArgumentCaptor.forClass(DocSignature.class);

        service.signLog(7L, 500L, " 123456 ");

        verify(signatureRepository).save(saved.capture());
        assertThat(saved.getValue().getOwnerTable()).isEqualTo("PRESERVATION_LOG");
        assertThat(saved.getValue().getOwnerId()).isEqualTo(500L);
        assertThat(saved.getValue().getSignRole()).isEqualTo("PERFORMER");
        assertThat(saved.getValue().getSignSide()).isEqualTo("INTERNAL");
        assertThat(saved.getValue().getSignResult()).isEqualTo("SIGNED");
        assertThat(saved.getValue().getSignerName()).isEqualTo("Trần Văn B");
        assertThat(saved.getValue().getPosition()).isEqualTo("Thủ kho");
        assertThat(saved.getValue().getSignedAt()).isNotNull();

        when(signatureRepository.findByOwnerTableAndOwnerIdIn(any(), anyList())).thenReturn(List.of(saved.getValue()));
        when(logRepository.findByBookIdOrderByLogIdAsc(7L)).thenReturn(List.of(log));
        assertThat(service.getLogs(7L)).singleElement().satisfies(dto -> {
            assertThat(dto.getSigned()).isTrue();
            assertThat(dto.getSignerName()).isEqualTo("Trần Văn B");
        });
    }

    @Test
    @DisplayName("Ký số bị chặn: thiếu PIN, đã ký rồi, chỉ tiêu chưa có kết quả, sổ đã đóng")
    void signLog_guards() {
        book("DaDuyet", "da-mo");
        signableLog();
        assertThatThrownBy(() -> service.signLog(7L, 500L, "  "))
                .hasMessage("preservationBook.validation.log.sign.pinRequired");

        when(signatureRepository.existsByOwnerTableAndOwnerId("PRESERVATION_LOG", 500L)).thenReturn(true);
        assertThatThrownBy(() -> service.signLog(7L, 500L, "123456"))
                .hasMessage("preservationBook.validation.log.sign.alreadySigned");

        when(signatureRepository.existsByOwnerTableAndOwnerId("PRESERVATION_LOG", 500L)).thenReturn(false);
        PreservationLogItem missing = new PreservationLogItem();
        missing.setCriteriaName("Độ ẩm");
        when(itemRepository.findByLogIdInOrderBySeqNoAscLogItemIdAsc(anyList())).thenReturn(List.of(missing));
        assertThatThrownBy(() -> service.signLog(7L, 500L, "123456"))
                .hasMessageContaining("preservationBook.validation.log.item.resultRequired");

        book("DaDuyet", "da-dong");
        assertThatThrownBy(() -> service.signLog(7L, 500L, "123456"))
                .hasMessage("preservationBook.validation.log.bookClosed");
        verify(signatureRepository, never()).save(any(DocSignature.class));
    }

    @Test
    @DisplayName("Ghi chép của sổ KHÁC thì không sửa/xóa được qua sổ này")
    void deleteLog_rejectsLogOfAnotherBook() {
        book("DuThao", "chua-mo");
        PreservationLog other = new PreservationLog();
        other.setLogId(600L);
        other.setBookId(99L);
        when(logRepository.findById(600L)).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.deleteLog(7L, 600L))
                .hasMessage("preservationBook.validation.log.notFound");
        verify(logRepository, never()).delete(any(PreservationLog.class));
    }

    @Test
    @DisplayName("Nạp chỉ tiêu: Đột xuất / để trống → không lọc theo Loại kiểm tra; gắn giá trị khai sẵn đúng chỉ tiêu")
    void getCriteria_adhocLoadsAllAndAttachesValues() {
        Object[] visual = {new BigDecimal("1"), "CQ01", "Màu sắc", "DROPDOWN", null, "TUAN", "CAM_QUAN", "Trắng đều"};
        Object[] technical = {new BigDecimal("2"), "KT01", "Độ ẩm", "NUMBER", "%", "TUAN", "KY_THUAT", "≤ 13,5"};
        when(logRepository.findApplicableCriteria(32L, -1L, null, List.of("-"))).thenReturn(List.of(visual, technical));
        Object[] value = {new BigDecimal("1"), "TRANG", "Trắng"};
        when(logRepository.findCriteriaValues(any())).thenReturn(List.<Object[]>of(value));

        List<PreservationCriteriaOptionDto> result = service.getCriteria(32L, null, "dot_xuat");

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getIndicatorType()).isEqualTo("CAM_QUAN");
        assertThat(result.get(0).getValues()).singleElement()
                .satisfies(option -> assertThat(option.getLabel()).isEqualTo("Trắng"));
        assertThat(result.get(1).getDataType()).isEqualTo("NUMBER");
        assertThat(result.get(1).getRequirement()).isEqualTo("≤ 13,5");
        assertThat(result.get(1).getValues()).isEmpty();
    }

    @Test
    @DisplayName("Nạp chỉ tiêu theo kỳ: truyền đúng mã Loại kiểm tra (viết hoa) xuống truy vấn")
    void getCriteria_periodicPassesCheckType() {
        when(logRepository.findApplicableCriteria(32L, 22L, "2", List.of("2", "THANG"))).thenReturn(List.of());

        // Mã cũ " thang " và mã mới "2" cùng lọc theo cả hai (chỉ tiêu có thể còn lưu mã cũ tới khi chuyển dữ liệu).
        assertThat(service.getCriteria(32L, 22L, " thang ")).isEmpty();
        assertThat(service.getCriteria(32L, 22L, "2")).isEmpty();

        verify(logRepository, times(2)).findApplicableCriteria(32L, 22L, "2", List.of("2", "THANG"));
        verify(logRepository, never()).findCriteriaValues(any());
        verify(logRepository, never()).findApplicableCriteria(any(), any(), isNull(), any());
        verify(itemRepository, never()).saveAll(anyList());
    }

    // ───────────── Xử lý sự cố (So-bao-quan.md 21/10, cột DB D3 anh Hà 22/10) ─────────────

    private PreservationLog incidentLog(Integer hasIncident) {
        PreservationLog existing = cancellableLog();
        existing.setHasIncident(hasIncident);
        return existing;
    }

    private PreservationIncidentRequest incident(String scope, String form, String handling, Long... documentIds) {
        return PreservationIncidentRequest.builder()
                .incidentScope(scope)
                .incidentSubmitForm(form)
                .incidentHandling(handling)
                .documentIds(List.of(documentIds))
                .build();
    }

    @Test
    @DisplayName("Thêm ghi chép: ô Có sự cố tick → HAS_INCIDENT = 1, trả Đang xử lý; không tick → 0, không có trạng thái xử lý")
    void addLog_savesIncidentFlag() {
        book("DaDuyet", "da-mo");
        PreservationLogDto withIncident = validLog();
        withIncident.setHasIncident(true);

        PreservationLogDto result = service.addLog(7L, withIncident);

        ArgumentCaptor<PreservationLog> captor = ArgumentCaptor.forClass(PreservationLog.class);
        verify(logRepository).save(captor.capture());
        assertThat(captor.getValue().getHasIncident()).isEqualTo(1);
        assertThat(result.getHasIncident()).isTrue();
        assertThat(result.getIncidentStatus()).isEqualTo("DANG_XU_LY");

        PreservationLogDto noIncident = service.addLog(7L, validLog());
        assertThat(noIncident.getHasIncident()).isFalse();
        assertThat(noIncident.getIncidentStatus()).isNull();
    }

    @Test
    @DisplayName("Lưu kết quả Trong thẩm quyền: bỏ Hình thức trình, lưu kết quả + người/giờ, gắn file, dòng chuyển Đã xử lý")
    void saveIncident_inAuthority_resolves() {
        book("DaDuyet", "da-mo");
        PreservationLog log = incidentLog(1);
        when(incidentAttachments.load(500L)).thenReturn(List.of(
                PreservationIncidentFileDto.builder().documentId(91L).fileId(3L).fileName("bien-ban.pdf").build()));

        PreservationLogDto result = service.saveIncident(7L, 500L,
                incident(" in_authority ", "TO_TRINH", "  Đã phun thuốc khử trùng  ", 91L));

        // Nhập mã cũ → ghi PRO_RANGE mới: 0 = Trong thẩm quyền.
        assertThat(log.getIncidentScope()).isEqualTo("0");
        assertThat(log.getIncidentSubmitForm()).isNull();
        assertThat(log.getIncidentHandling()).isEqualTo("Đã phun thuốc khử trùng");
        assertThat(log.getIncidentResolvedAt()).isNotNull();
        verify(incidentAttachments).validate(Set.of(91L), 500L);
        verify(incidentAttachments).sync(500L, Set.of(91L));
        assertThat(result.getIncidentStatus()).isEqualTo("DA_XU_LY");
        assertThat(result.getIncidentFiles()).extracting(PreservationIncidentFileDto::getFileName)
                .containsExactly("bien-ban.pdf");
    }

    @Test
    @DisplayName("Ngoài thẩm quyền: bắt buộc Hình thức trình (Tờ trình / Công văn) và được lưu")
    void saveIncident_outAuthority_requiresSubmitForm() {
        book("DaDuyet", "da-mo");
        PreservationLog log = incidentLog(1);

        assertThatThrownBy(() -> service.saveIncident(7L, 500L, incident("OUT_AUTHORITY", null, "Trình Cục")))
                .hasMessage("preservationBook.validation.log.incident.submitFormRequired");
        assertThatThrownBy(() -> service.saveIncident(7L, 500L, incident("OUT_AUTHORITY", "EMAIL", "Trình Cục")))
                .hasMessage("preservationBook.validation.log.incident.submitFormRequired");

        service.saveIncident(7L, 500L, incident("OUT_AUTHORITY", "cong_van", "Gửi công văn phối hợp"));
        assertThat(log.getIncidentScope()).isEqualTo("1");
        assertThat(log.getIncidentSubmitForm()).isEqualTo("CONG_VAN");

        // Mã mới "1" (Vượt thẩm quyền) cũng được nhận và cũng bắt buộc Hình thức trình.
        assertThatThrownBy(() -> service.saveIncident(7L, 500L, incident("1", null, "Trình Cục")))
                .hasMessage("preservationBook.validation.log.incident.submitFormRequired");
    }

    @Test
    @DisplayName("Lưu kết quả bị chặn: dòng không có sự cố, đã hủy, thiếu Phạm vi, thiếu / quá 1000 ký tự Kết quả xử lý")
    void saveIncident_guards() {
        book("DaDuyet", "da-mo");
        PreservationLog log = incidentLog(0);
        assertThatThrownBy(() -> service.saveIncident(7L, 500L, incident("IN_AUTHORITY", null, "x")))
                .hasMessage("preservationBook.validation.log.incident.none");

        log.setHasIncident(1);
        assertThatThrownBy(() -> service.saveIncident(7L, 500L, incident(null, null, "x")))
                .hasMessage("preservationBook.validation.log.incident.scopeRequired");
        assertThatThrownBy(() -> service.saveIncident(7L, 500L, incident("IN_AUTHORITY", null, "   ")))
                .hasMessage("preservationBook.validation.log.incident.handlingRequired");
        assertThatThrownBy(() -> service.saveIncident(7L, 500L, incident("IN_AUTHORITY", null, "a".repeat(1001))))
                .hasMessage("preservationBook.validation.log.incident.handlingTooLong:1000");

        log.setCancelledAt(LocalDateTime.of(2026, 10, 22, 9, 0));
        assertThatThrownBy(() -> service.saveIncident(7L, 500L, incident("IN_AUTHORITY", null, "x")))
                .hasMessage("preservationBook.validation.log.cancelled");

        verify(logRepository, never()).save(any());
        verify(incidentAttachments, never()).sync(eq(500L), any());
    }

    @Test
    @DisplayName("Sửa ghi chép (bìa Dự thảo) bỏ tick Có sự cố → xóa kết quả xử lý và gỡ file đính kèm")
    void updateLog_untickIncident_clearsResult() {
        book("DuThao", "chua-mo");
        PreservationLog log = incidentLog(1);
        log.setIncidentScope("IN_AUTHORITY");
        log.setIncidentHandling("Đã xử lý");
        log.setIncidentResolvedAt(LocalDateTime.of(2026, 10, 22, 9, 0));
        // Sổ Vật tư - thiết bị: đối tượng / phụ kiện / số lượng có sự cố cũng phải xóa cùng kết quả xử lý.
        log.setIncidentTarget("ACCESSORY");
        log.setIncidentAccessoryId(77L);
        log.setIncidentAccessoryName("Túi đựng nhà bạt (PK-NB-01)");
        log.setIncidentQty(2L);

        service.updateLog(7L, 500L, validLog());

        assertThat(log.getHasIncident()).isZero();
        assertThat(log.getIncidentScope()).isNull();
        assertThat(log.getIncidentHandling()).isNull();
        assertThat(log.getIncidentResolvedAt()).isNull();
        assertThat(log.getIncidentTarget()).isNull();
        assertThat(log.getIncidentAccessoryId()).isNull();
        assertThat(log.getIncidentAccessoryName()).isNull();
        assertThat(log.getIncidentQty()).isNull();
        verify(incidentAttachments).sync(500L, Set.of());
    }

    // ───────────── Đối tượng có sự cố — CHỈ Sổ Vật tư - thiết bị (So-bao-quan.md 28/10, dòng 205-207, 213) ─────────────

    private PreservationIncidentRequest vttbIncident(String target, Long accessoryId, String accessoryName, String qty) {
        return PreservationIncidentRequest.builder()
                .incidentTarget(target)
                .incidentAccessoryId(accessoryId)
                .incidentAccessoryName(accessoryName)
                .incidentQty(qty == null ? null : new BigDecimal(qty))
                .incidentScope("IN_AUTHORITY")
                .incidentHandling("Đã thay phụ kiện")
                .documentIds(List.of())
                .build();
    }

    @Test
    @DisplayName("Đối tượng Hàng hóa + Số lượng 5: lưu GOODS và SL; phụ kiện gửi kèm bị bỏ (chỉ Phụ kiện mới có phụ kiện)")
    void saveIncident_vttbGoods_savesTargetAndQty() {
        book("DaDuyet", "da-mo");
        PreservationLog log = incidentLog(1);

        PreservationLogDto result = service.saveIncident(7L, 500L, vttbIncident(" goods ", 99L, "Túi (PK-1)", "5"));

        assertThat(log.getIncidentTarget()).isEqualTo("GOODS");
        assertThat(log.getIncidentAccessoryId()).isNull();
        assertThat(log.getIncidentAccessoryName()).isNull();
        assertThat(log.getIncidentQty()).isEqualTo(5L);
        assertThat(result.getIncidentStatus()).isEqualTo("DA_XU_LY");
    }

    @Test
    @DisplayName("Đối tượng Phụ kiện: lưu id + 'Tên (Mã)' sẵn + Số lượng; Số lượng để trống thì lưu null")
    void saveIncident_vttbAccessory_savesAccessoryAndName() {
        book("DaDuyet", "da-mo");
        PreservationLog log = incidentLog(1);

        service.saveIncident(7L, 500L, vttbIncident("ACCESSORY", 77L, "  Túi đựng nhà bạt (PK-NB-01) ", "2"));
        assertThat(log.getIncidentTarget()).isEqualTo("ACCESSORY");
        assertThat(log.getIncidentAccessoryId()).isEqualTo(77L);
        assertThat(log.getIncidentAccessoryName()).isEqualTo("Túi đựng nhà bạt (PK-NB-01)");
        assertThat(log.getIncidentQty()).isEqualTo(2L);

        service.saveIncident(7L, 500L, vttbIncident("ACCESSORY", 77L, "Túi đựng nhà bạt (PK-NB-01)", null));
        assertThat(log.getIncidentQty()).isNull();
    }

    @Test
    @DisplayName("Phụ kiện dài quá 260 ký tự: cắt cho vừa cột INCIDENT_ACCESSORY_NAME, không ORA-12899")
    void saveIncident_vttbAccessory_longNameTruncated() {
        book("DaDuyet", "da-mo");
        PreservationLog log = incidentLog(1);

        service.saveIncident(7L, 500L, vttbIncident("ACCESSORY", 77L, "x".repeat(400), null));

        assertThat(log.getIncidentAccessoryName()).hasSize(260);
    }

    @Test
    @DisplayName("Chọn Phụ kiện mà chưa chọn phụ kiện nào → 'Vui lòng chọn Phụ kiện có sự cố.', không lưu gì")
    void saveIncident_vttbAccessory_requiresAccessory() {
        book("DaDuyet", "da-mo");
        incidentLog(1);

        assertThatThrownBy(() -> service.saveIncident(7L, 500L, vttbIncident("ACCESSORY", null, null, "2")))
                .isInstanceOf(ValidationException.class)
                .hasMessage("preservationBook.validation.log.incident.accessoryRequired");
        verify(logRepository, never()).save(any());
    }

    @Test
    @DisplayName("Số lượng có nhập phải là số nguyên > 0: 0, âm, thập phân bị chặn (nhãn theo đối tượng); 3.0 coi là 3")
    void saveIncident_vttb_qtyMustBePositiveInteger() {
        book("DaDuyet", "da-mo");
        PreservationLog log = incidentLog(1);

        for (String bad : List.of("0", "-1", "2.5", "1000000000000")) {
            assertThatThrownBy(() -> service.saveIncident(7L, 500L, vttbIncident("GOODS", null, null, bad)))
                    .as(bad)
                    .hasMessage("preservationBook.validation.log.incident.qtyInvalid.goods");
        }
        assertThatThrownBy(() -> service.saveIncident(7L, 500L, vttbIncident("ACCESSORY", 77L, "Túi (PK-1)", "0")))
                .hasMessage("preservationBook.validation.log.incident.qtyInvalid.accessory");
        verify(logRepository, never()).save(any());

        service.saveIncident(7L, 500L, vttbIncident("GOODS", null, null, "3.0"));
        assertThat(log.getIncidentQty()).isEqualTo(3L);
    }

    @Test
    @DisplayName("Đối tượng lạ (không phải GOODS/ACCESSORY) → báo lỗi, không lưu")
    void saveIncident_vttb_unknownTargetRejected() {
        book("DaDuyet", "da-mo");
        incidentLog(1);

        assertThatThrownBy(() -> service.saveIncident(7L, 500L, vttbIncident("OTHER", null, null, null)))
                .hasMessage("preservationBook.validation.log.incident.targetInvalid:OTHER");
        verify(logRepository, never()).save(any());
    }

    @Test
    @DisplayName("Khối đối tượng kiểm TRƯỚC Phạm vi xử lý (đúng thứ tự trên popup): cả hai sai thì báo lỗi của khối đầu")
    void saveIncident_vttb_targetCheckedBeforeScope() {
        book("DaDuyet", "da-mo");
        incidentLog(1);
        PreservationIncidentRequest request = vttbIncident("ACCESSORY", null, null, null);
        request.setIncidentScope(null);

        assertThatThrownBy(() -> service.saveIncident(7L, 500L, request))
                .hasMessage("preservationBook.validation.log.incident.accessoryRequired");
    }

    @Test
    @DisplayName("Sổ Lương thực / Muối (không gửi đối tượng): 4 cột đối tượng LUÔN null, kể cả khi gửi kèm số lượng / phụ kiện; lưu lại xóa giá trị cũ")
    void saveIncident_foodOrSalt_ignoresTargetBlock() {
        book("DaDuyet", "da-mo");
        PreservationLog log = incidentLog(1);
        log.setIncidentTarget("ACCESSORY");
        log.setIncidentAccessoryId(77L);
        log.setIncidentAccessoryName("Cũ (PK-1)");
        log.setIncidentQty(9L);

        service.saveIncident(7L, 500L, vttbIncident(null, 77L, "Túi (PK-1)", "5"));

        assertThat(log.getIncidentTarget()).isNull();
        assertThat(log.getIncidentAccessoryId()).isNull();
        assertThat(log.getIncidentAccessoryName()).isNull();
        assertThat(log.getIncidentQty()).isNull();
        assertThat(log.getIncidentResolvedAt()).isNotNull();
    }
}
