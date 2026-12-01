package com.fis.inventory.service.impl;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.resolve.SignerPlanService;
import com.fis.approval.sign.DocumentSignerRegistry;
import com.fis.approval.sign.SignMode;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.service.TaskFacadeService;
import com.fis.common.constants.ZoneIdConstants;
import com.fis.inventory.service.DocumentService;
import org.springframework.test.util.ReflectionTestUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.PreservationBookDto;
import com.fis.inventory.entity.DocSignature;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.mapper.PreservationBookMapper;
import com.fis.inventory.repository.DocSignatureRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.PreservationBookRepository;
import com.fis.inventory.repository.PreservationLogRepository;
import com.fis.inventory.repository.WarehouseRepository;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.mockito.Mockito.mockStatic;
import com.fis.core.util.CoreUtils;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test luồng duyệt + sinh số sổ của Sổ theo dõi bảo quản (M05-HD).
 *
 * <p>Không dựng Spring, không cần DB: mock repository và mapper.</p>
 */
class PreservationBookWorkflowTest {

    private static final String OWNER_TABLE = "PRESERVATION_BOOK";

    private PreservationBookRepository bookRepository;
    private PreservationLogRepository logRepository;
    private PreservationBookMapper mapper;
    private WarehouseRepository warehouseRepository;
    private DocNoGenerator docNoGenerator;
    private DocSignatureRepository signatureRepository;
    private com.fis.inventory.repository.GoodsRepository goodsRepository;
    private MessageHelper messageHelper;
    private ApprovalEngine approvalEngine;
    private PreservationBookDocumentService documents;
    private DocumentService documentService;
    private TaskFacadeService taskFacadeService;
    private PreservationExternalScanValidator scanValidator;
    private SignerPlanService signerPlanService;
    private PreservationBookServiceImpl service;

    @BeforeEach
    void setUp() {
        bookRepository = mock(PreservationBookRepository.class);
        logRepository = mock(PreservationLogRepository.class);
        mapper = mock(PreservationBookMapper.class);
        warehouseRepository = mock(WarehouseRepository.class);
        docNoGenerator = mock(DocNoGenerator.class);
        signatureRepository = mock(DocSignatureRepository.class);
        goodsRepository = mock(com.fis.inventory.repository.GoodsRepository.class);
        messageHelper = mock(MessageHelper.class);
        approvalEngine = mock(ApprovalEngine.class);
        documents = mock(PreservationBookDocumentService.class);
        documentService = mock(DocumentService.class);
        taskFacadeService = mock(TaskFacadeService.class);
        scanValidator = mock(PreservationExternalScanValidator.class);
        signerPlanService = mock(SignerPlanService.class);
        // Mặc định người gửi duyệt ĐƯỢC giao chân ký đầu (Thủ kho) — luật 28/10: người lập phải có chân ký trên bìa sổ.
        when(signerPlanService.plan(any(), any())).thenAnswer(call ->
                planWith(((ApprovalTarget) call.getArgument(0)).getInitiator(), "truongdiem", "ktbq", "chicuc"));
        DocumentSignerRegistry signerRegistry = mock(DocumentSignerRegistry.class);
        when(signerRegistry.defaultMode()).thenReturn(SignMode.PDF);
        PreservationApprovalAdapter adapter = new PreservationApprovalAdapter(signerRegistry);
        ReflectionTestUtils.setField(adapter, "processKey", "so-bq-ky-4-buoc");
        PreservationBookApprovalFlow approvalFlow = new PreservationBookApprovalFlow(approvalEngine,
                signerPlanService, taskFacadeService, adapter, documents, documentService, scanValidator,
                messageHelper);
        service = new PreservationBookServiceImpl(
                bookRepository,
                logRepository,
                warehouseRepository,
                mock(GoodsCategoryRepository.class),
                mock(PreservationBookExcelHelper.class),
                mock(PreservationDiaryExcelHelper.class),
                mapper,
                messageHelper,
                goodsRepository,
                docNoGenerator,
                signatureRepository,
                approvalFlow,
                documents,
                mock(com.fis.file.document.pdf.PdfConverter.class),
                TestCatalogs.preservationDocConfig());

        // save() phải CẤP ID cho bản ghi mới: duplicate()/create() gọi getById(id) ở cuối, thiếu id
        // là findById(null) -> không thấy -> ném lỗi "không tìm thấy sổ".
        when(bookRepository.save(any(PreservationBook.class))).thenAnswer(call -> {
            PreservationBook entity = call.getArgument(0);
            if (entity.getBookId() == null) {
                entity.setBookId(999L);
                when(bookRepository.findById(999L)).thenReturn(Optional.of(entity));
            }
            return entity;
        });
        // Vị trí kho mặc định của các test lập/sửa sổ: Lô 3 (không gắn Chi cục) và Ngăn 40 — đặc tả
        // 01/10 bắt sổ gắn tới Ngăn/Lô, thiếu nút kho là validate chặn trước khi tới phần cần kiểm.
        when(warehouseRepository.findById(3L)).thenReturn(Optional.of(warehouse(3L, "LOT", null)));
        when(warehouseRepository.findById(40L)).thenReturn(Optional.of(warehouse(40L, "COMPARTMENT", null)));
        // getById() ở cuối mỗi bước duyệt chỉ để trả DTO cho FE — test quan tâm entity đã lưu.
        when(mapper.toDto(any(PreservationBook.class))).thenAnswer(call -> {
            PreservationBook entity = call.getArgument(0);
            PreservationBookDto dto = new PreservationBookDto();
            dto.setId(entity.getBookId());
            dto.setBookNo(entity.getBookNo());
            dto.setApprovalStatus(entity.getApprovalStatus());
            dto.setLogStatus(entity.getLogStatus());
            dto.setGoodsId(entity.getGoodsId());
            dto.setUom(entity.getUom());
            return dto;
        });
    }

    private static Warehouse warehouse(Long id, String level, Long parentId) {
        Warehouse node = new Warehouse();
        node.setId(id);
        node.setWhLevel(level);
        node.setParentId(parentId);
        return node;
    }

    private PreservationBook book(Long id, String status) {
        PreservationBook entity = new PreservationBook();
        entity.setBookId(id);
        entity.setBookNo("03/2026");
        entity.setApprovalStatus(status);
        // Người gửi duyệt = người lập khi không có tài khoản đăng nhập (unit test): engine/adapter lấy createdBy làm initiator.
        entity.setCreatedBy("tester");
        // Sổ hợp lệ có số lượng > 0: gửi duyệt kiểm lại luật này nên bản ghi mẫu phải có.
        entity.setQty(new BigDecimal("10"));
        when(bookRepository.findById(id)).thenReturn(Optional.of(entity));
        when(bookRepository.findByIdForUpdate(id)).thenReturn(Optional.of(entity));
        return entity;
    }

    /** Kế hoạch ký 4 bước theo thứ tự bản in; mỗi phần tử là người được giao mặc định của bước đó. */
    private static SignerPlanService.SignerPlan planWith(String... assignees) {
        String[] keys = {"thuKho", "truongDiemKho", "truongPhongKtbq", "ktChiCucTruong"};
        List<SignerPlanService.StepPlan> steps = new java.util.ArrayList<>();
        for (int i = 0; i < assignees.length; i++) {
            steps.add(new SignerPlanService.StepPlan(keys[i], keys[i], "ROLE_" + i, "SITE", true, assignees[i],
                    assignees[i], List.of(), null, null, null));
        }
        return new SignerPlanService.SignerPlan(steps, List.of());
    }

    /** Message key trả về nguyên văn để assert đúng thông báo nào được ném ra. */
    private void echoMessageKeys() {
        when(messageHelper.getMessage(anyString())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    @DisplayName("Gửi duyệt trong hệ thống: đóng băng PDF mẫu M05-HD rồi chạy luồng ký 4 bước -> Chờ duyệt")
    void submit_internalGoesPending() {
        PreservationBook entity = book(7L, "DuThao");
        entity.setWarehouseId(40L);
        when(documents.freeze(any())).thenReturn("ims/generated-docs/so-7.pdf");
        when(approvalEngine.submit(any(), any())).thenReturn(
                new ApprovalOutcome(ApprovalOutcome.State.PENDING, "ims/generated-docs/so-7.pdf", "pi-1", List.of()));

        PreservationBookDto result = service.submit(7L, new PreservationBookDto());

        assertThat(entity.getApprovalStatus()).isEqualTo("ChoDuyet");
        assertThat(result.getApprovalStatus()).isEqualTo("ChoDuyet");
        assertThat(entity.getSignSubmitMode()).isEqualTo("INTERNAL");
        assertThat(entity.getCurrentFileKey()).isEqualTo("ims/generated-docs/so-7.pdf");
        ArgumentCaptor<ApprovalTarget> target = ArgumentCaptor.forClass(ApprovalTarget.class);
        verify(approvalEngine).submit(target.capture(), any());
        assertThat(target.getValue().getOwnerTable()).isEqualTo(OWNER_TABLE);
        assertThat(target.getValue().getOwnerId()).isEqualTo(7L);
        assertThat(target.getValue().getProcessKey()).isEqualTo("so-bq-ky-4-buoc");
        assertThat(target.getValue().getOrgId()).isEqualTo(40L);
        assertThat(target.getValue().getFileKey()).isEqualTo("ims/generated-docs/so-7.pdf");
        assertThat(target.getValue().getSignMode()).isEqualTo("PDF");
        assertThat(target.getValue().isValidateAllSteps()).isTrue();
    }

    // ───── So-bao-quan.md 28/10: Gửi duyệt trong hệ thống — người lập phải có chân ký trên bìa sổ ─────

    @Test
    @DisplayName("Người lập KHÔNG được giao chân ký nào trên bìa sổ: báo 'Không gửi duyệt được', giữ Dự thảo, không đóng băng PDF, không start luồng ký")
    void submit_internalWithoutOwnSignatureLegRejected() {
        echoMessageKeys();
        PreservationBook entity = book(7L, "DuThao");
        doReturn(planWith("thukho.a", "truongdiem.b", "ktbq.c", "chicuc.d")).when(signerPlanService).plan(any(), any());

        assertThatThrownBy(() -> service.submit(7L, new PreservationBookDto()))
                .isInstanceOf(ValidationException.class)
                .hasMessage("preservationBook.validation.submit.noOwnSignature");

        assertThat(entity.getApprovalStatus()).isEqualTo("DuThao");
        assertThat(entity.getSignSubmitMode()).isNull();
        verify(documents, never()).freeze(any());
        verify(approvalEngine, never()).submit(any(), any());
        verify(bookRepository, never()).save(any(PreservationBook.class));
    }

    @Test
    @DisplayName("Chân ký của người lập có thể là bất kỳ chân nào (kể cả chân sau, không phân biệt hoa thường) hoặc do popup chọn người ký chỉ định")
    void submit_internalAnyOwnLegAllowsSubmit() {
        book(7L, "DuThao");
        when(documents.freeze(any())).thenReturn("k0.pdf");
        when(approvalEngine.submit(any(), any())).thenReturn(
                new ApprovalOutcome(ApprovalOutcome.State.PENDING, "k0.pdf", "pi-1", List.of()));

        // Chân THỨ BA mặc định là người lập, viết hoa khác chữ thường.
        doAnswer(call -> planWith("thukho.a", "truongdiem.b",
                ((ApprovalTarget) call.getArgument(0)).getInitiator().toUpperCase(), "chicuc.d"))
                .when(signerPlanService).plan(any(), any());
        service.submit(7L, new PreservationBookDto());

        // Người lập được chọn thay ở popup chọn người ký: ưu tiên hơn người mặc định.
        doAnswer(call -> new SignerPlanService.SignerPlan(List.of(
                new SignerPlanService.StepPlan("thuKho", "Thủ kho", "KEEPER", "SITE", true, "thukho.a", "A", List.of(),
                        ((ApprovalTarget) call.getArgument(0)).getInitiator(), "Người lập", null)), List.of()))
                .when(signerPlanService).plan(any(), any());
        PreservationBook again = book(8L, "DuThao");
        service.submit(8L, new PreservationBookDto());

        verify(approvalEngine, times(2)).submit(any(), any());
        assertThat(again.getApprovalStatus()).isEqualTo("ChoDuyet");
    }

    @Test
    @DisplayName("Người được giao chân chỉ là ứng viên của vai (chưa chọn đích danh) thì CHƯA tính là có chân ký")
    void submit_internalCandidateOnlyIsNotALeg() {
        echoMessageKeys();
        book(7L, "DuThao");
        doAnswer(call -> new SignerPlanService.SignerPlan(List.of(
                new SignerPlanService.StepPlan("thuKho", "Thủ kho", "KEEPER", "SITE", true, null, null,
                        List.of(((ApprovalTarget) call.getArgument(0)).getInitiator(), "khac"), null, null, null)),
                List.of())).when(signerPlanService).plan(any(), any());

        assertThatThrownBy(() -> service.submit(7L, new PreservationBookDto()))
                .hasMessage("preservationBook.validation.submit.noOwnSignature");
        verify(approvalEngine, never()).submit(any(), any());
    }

    @Test
    @DisplayName("Gửi duyệt BÊN NGOÀI không phải ký số nên KHÔNG bị luật 'phải có chân ký': vẫn sang thẳng Đã duyệt")
    void submit_externalIgnoresOwnLegRule() {
        PreservationBook entity = book(7L, "DuThao");
        doReturn(planWith("a", "b", "c", "d")).when(signerPlanService).plan(any(), any());
        PreservationBookDto dto = new PreservationBookDto();
        dto.setSignSubmitMode("EXTERNAL");
        dto.setExtApprovalNo("123/QD-DTNN");
        dto.setExtApprovalDate(LocalDate.of(2026, 10, 20));
        dto.setDocumentIds(List.of(11L));

        service.submit(7L, dto);

        assertThat(entity.getApprovalStatus()).isEqualTo("DaDuyet");
        verify(signerPlanService, never()).plan(any(), any());
    }

    @Test
    @DisplayName("Gửi duyệt ký SIM bật, người gửi còn bước mở: phản hồi simSignRequired=true; tắt/không có bước: false")
    void submit_internal_simSignRequiredTheoEngine() {
        PreservationBook entity = book(7L, "DuThao");
        when(documents.freeze(any())).thenReturn("ims/generated-docs/so-7.pdf");
        when(approvalEngine.submit(any(), any())).thenReturn(
                new ApprovalOutcome(ApprovalOutcome.State.PENDING, "ims/generated-docs/so-7.pdf", "pi-1", List.of()));
        when(approvalEngine.simSignRequired(any())).thenReturn(true);

        assertThat(service.submit(7L, new PreservationBookDto()).isSimSignRequired()).isTrue();

        entity.setApprovalStatus("DuThao");
        when(approvalEngine.simSignRequired(any())).thenReturn(false);
        assertThat(service.submit(7L, new PreservationBookDto()).isSimSignRequired()).isFalse();
    }

    @Test
    @DisplayName("Người lập là người ký bước cuối (engine ký luôn khi gửi): Đã duyệt + sổ Đã mở")
    void submit_internalSelfSignedToEnd() {
        PreservationBook entity = book(7L, "DuThao");
        when(documents.freeze(any())).thenReturn("k0.pdf");
        when(approvalEngine.submit(any(), any())).thenReturn(
                new ApprovalOutcome(ApprovalOutcome.State.APPROVED, "k4.pdf", "pi-1", List.of()));

        service.submit(7L, new PreservationBookDto());

        assertThat(entity.getApprovalStatus()).isEqualTo("DaDuyet");
        assertThat(entity.getLogStatus()).isEqualTo("1");
        assertThat(entity.getCurrentFileKey()).isEqualTo("k4.pdf");
    }

    @Test
    @DisplayName("Sổ bị Từ chối KHÔNG được gửi duyệt lại — BA chốt 16/09, muốn lập lại thì Nhân bản")
    void submit_blockedFromRejected() {
        PreservationBook entity = book(7L, "TuChoi");
        PreservationBookDto dto = new PreservationBookDto();

        assertThatThrownBy(() -> service.submit(7L, dto))
                .isInstanceOf(ValidationException.class);

        assertThat(entity.getApprovalStatus()).isEqualTo("TuChoi");
    }

    @Test
    @DisplayName("Sổ bị Từ chối KHÔNG được sửa — chặn ở backend, không chỉ ẩn nút")
    void update_blockedFromRejected() {
        PreservationBook entity = book(7L, "TuChoi");
        PreservationBookDto dto = new PreservationBookDto();
        dto.setId(7L);
        dto.setWarehouseId(40L);
        dto.setContractNo("HD-01/2026");

        assertThatThrownBy(() -> service.update(dto)).isInstanceOf(ValidationException.class);

        assertThat(entity.getApprovalStatus()).isEqualTo("TuChoi");
        verify(bookRepository, never()).save(any(PreservationBook.class));
    }

    @Test
    @DisplayName("Sổ bị Từ chối KHÔNG được xóa")
    void delete_blockedFromRejected() {
        book(7L, "TuChoi");

        assertThatThrownBy(() -> service.delete(7L)).isInstanceOf(ValidationException.class);

        verify(bookRepository, never()).deleteById(any());
    }

    @Test
    @DisplayName("Sổ ĐÃ DUYỆT cũng không được sửa/xóa")
    void update_blockedFromApproved() {
        PreservationBook entity = book(7L, "DaDuyet");
        PreservationBookDto dto = new PreservationBookDto();
        dto.setId(7L);
        dto.setWarehouseId(40L);
        dto.setContractNo("HD-01/2026");

        assertThatThrownBy(() -> service.update(dto)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.delete(7L)).isInstanceOf(ValidationException.class);

        assertThat(entity.getApprovalStatus()).isEqualTo("DaDuyet");
    }

    @Test
    @DisplayName("Gửi duyệt BÊN NGOÀI đủ số văn bản + ngày: sang thẳng Đã duyệt")
    void submit_externalGoesApproved() {
        PreservationBook entity = book(7L, "DuThao");
        PreservationBookDto dto = new PreservationBookDto();
        dto.setSignSubmitMode("EXTERNAL");
        dto.setExtApprovalNo("123/QD-DTNN");
        dto.setExtApprovalDate(LocalDate.of(2026, 9, 16));
        dto.setDocumentIds(List.of(11L));

        service.submit(7L, dto);

        assertThat(entity.getApprovalStatus()).isEqualTo("DaDuyet");
        assertThat(entity.getLogStatus()).isEqualTo("1");
        assertThat(entity.getExtApprovalNo()).isEqualTo("123/QD-DTNN");
        assertThat(entity.getSignSubmitMode()).isEqualTo("EXTERNAL");
        verify(scanValidator).requireUsable(7L, List.of(11L));
        verify(documentService).linkDocumentToObject(11L, OWNER_TABLE, 7L, "EXTERNAL_APPROVAL");
        verify(approvalEngine, never()).submit(any(), any());
        verify(bookRepository).findByIdForUpdate(7L);
    }

    @Test
    @DisplayName("Gửi ngoài với file scan không dùng được (của người khác / đã gắn hồ sơ khác): chặn, không gắn")
    void submit_externalInvalidScanRejected() {
        PreservationBook entity = book(7L, "DuThao");
        PreservationBookDto dto = new PreservationBookDto();
        dto.setSignSubmitMode("EXTERNAL");
        dto.setExtApprovalNo("123/QD-DTNN");
        dto.setExtApprovalDate(LocalDate.of(2026, 9, 16));
        dto.setDocumentIds(List.of(99L));
        doThrow(new ValidationException("invalid")).when(scanValidator).requireUsable(7L, List.of(99L));

        assertThatThrownBy(() -> service.submit(7L, dto)).isInstanceOf(ValidationException.class);

        assertThat(entity.getApprovalStatus()).isEqualTo("DuThao");
        verify(documentService, never()).linkDocumentToObject(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Sổ Chờ duyệt trình trước 17/10 (không file ký): canSign bật để còn Phê duyệt/Từ chối được trên màn")
    void getById_legacyPendingCanSign() {
        book(7L, "ChoDuyet").setSignSubmitMode("INTERNAL");

        assertThat(service.getById(7L).isCanSign()).isTrue();
        verify(taskFacadeService, never()).activeTasksByBusinessKey(any());
    }

    @Test
    @DisplayName("Chi tiết sổ đang ký: bước chưa ai nhận thì giao lại (assignStalled) rồi xét canSign theo người được giao")
    void getById_reassignsStalledStepThenCanSign() {
        pendingInternal(7L);
        TaskViewDto unassigned = new TaskViewDto();
        TaskViewDto mine = new TaskViewDto();
        mine.setAssignee("demo.thukho.hn01");
        when(taskFacadeService.activeTasksByBusinessKey("PRESERVATION_BOOK:7"))
                .thenReturn(List.of(unassigned), List.of(mine));

        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("demo.thukho.hn01");
            assertThat(service.getById(7L).isCanSign()).isTrue();
        }
        verify(approvalEngine).assignStalled(any());
    }

    @Test
    @DisplayName("Chi tiết sổ đang ký: người không được giao bước đang mở thì canSign=false")
    void getById_notAssigneeCannotSign() {
        pendingInternal(7L);
        TaskViewDto other = new TaskViewDto();
        other.setAssignee("truongdiemkho.phucly");
        when(taskFacadeService.activeTasksByBusinessKey("PRESERVATION_BOOK:7")).thenReturn(List.of(other));

        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("demo.thukho.hn01");
            assertThat(service.getById(7L).isCanSign()).isFalse();
        }
        verify(approvalEngine, never()).assignStalled(any());
    }

    @Test
    @DisplayName("Gửi duyệt bên ngoài đủ số + ngày nhưng THIẾU file scan: chặn (So-bao-quan.md:170 Tải lên bắt buộc)")
    void submit_externalMissingFileRejected() {
        PreservationBook entity = book(7L, "DuThao");
        PreservationBookDto dto = new PreservationBookDto();
        dto.setSignSubmitMode("EXTERNAL");
        dto.setExtApprovalNo("123/QD-DTNN");
        dto.setExtApprovalDate(LocalDate.of(2026, 9, 16));

        assertThatThrownBy(() -> service.submit(7L, dto)).isInstanceOf(ValidationException.class);

        assertThat(entity.getApprovalStatus()).isEqualTo("DuThao");
        verify(documentService, never()).linkDocumentToObject(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Gửi duyệt bên ngoài thiếu số văn bản: báo lỗi nghiệp vụ, KHÔNG đổi trạng thái")
    void submit_externalMissingFieldsRejected() {
        PreservationBook entity = book(7L, "DuThao");
        PreservationBookDto dto = new PreservationBookDto();
        dto.setSignSubmitMode("EXTERNAL");

        assertThatThrownBy(() -> service.submit(7L, dto)).isInstanceOf(ValidationException.class);

        assertThat(entity.getApprovalStatus()).isEqualTo("DuThao");
    }

    @Test
    @DisplayName("Đã duyệt thì không gửi duyệt lại được")
    void submit_blockedWhenApproved() {
        book(7L, "DaDuyet");
        PreservationBookDto dto = new PreservationBookDto();

        assertThatThrownBy(() -> service.submit(7L, dto))
                .isInstanceOf(ValidationException.class);
    }

    private PreservationBook pendingInternal(Long id) {
        PreservationBook entity = book(id, "ChoDuyet");
        entity.setSignSubmitMode("INTERNAL");
        entity.setCurrentFileKey("k1.pdf");
        return entity;
    }

    @Test
    @DisplayName("Phê duyệt chữ ký cuối (đủ 4 chân ký): Đã duyệt, file hiện hành = bản ký cuối")
    void approve_pendingGoesApproved() {
        PreservationBook entity = pendingInternal(7L);
        when(approvalEngine.approve(any())).thenReturn(
                new ApprovalOutcome(ApprovalOutcome.State.APPROVED, "k4.pdf", null, List.of()));

        service.approve(7L, "123456");

        assertThat(entity.getApprovalStatus()).isEqualTo("DaDuyet");
        assertThat(entity.getCurrentFileKey()).isEqualTo("k4.pdf");
        ArgumentCaptor<ApprovalTarget> target = ArgumentCaptor.forClass(ApprovalTarget.class);
        verify(approvalEngine).approve(target.capture());
        assertThat(target.getValue().getFileKey()).isEqualTo("k1.pdf");
    }

    @Test
    @DisplayName("Mỗi lô/ngăn/kho + mặt hàng chỉ 01 sổ hiệu lực: đã có sổ hiệu lực khác thì CHẶN cả Gửi duyệt lẫn Phê duyệt (TC_QLCL_STDBQ_0303)")
    void submitAndApprove_blockedWhenAnotherActiveBookExists() {
        echoMessageKeys();
        PreservationBook draft = book(7L, "DuThao");
        draft.setWarehouseId(40L);
        draft.setGoodsId(5L);
        when(bookRepository.existsActiveOther(7L, 40L, 5L)).thenReturn(true);
        PreservationBookDto dto = new PreservationBookDto();

        assertThatThrownBy(() -> service.submit(7L, dto))
                .isInstanceOf(ValidationException.class).hasMessage("preservationBook.validation.activeExists");
        assertThat(draft.getApprovalStatus()).isEqualTo("DuThao");
        verify(approvalEngine, never()).submit(any(), any());

        PreservationBook pending = pendingInternal(8L);
        pending.setWarehouseId(40L);
        pending.setGoodsId(5L);
        when(bookRepository.existsActiveOther(8L, 40L, 5L)).thenReturn(true);
        assertThatThrownBy(() -> service.approve(8L, "123456"))
                .isInstanceOf(ValidationException.class).hasMessage("preservationBook.validation.activeExists");
        assertThat(pending.getApprovalStatus()).isEqualTo("ChoDuyet");
        verify(approvalEngine, never()).approve(any());
    }

    @Test
    @DisplayName("Xem văn bản ở Thêm mới (So-bao-quan.md dòng 129): sinh PDF từ dữ liệu form — không validate, không lưu")
    void preview_rendersFormDataWithoutSaving() {
        PreservationBookDto form = new PreservationBookDto();
        form.setQty(null);
        PreservationBookDocumentService.RenderedFile pdf = new PreservationBookDocumentService.RenderedFile(new byte[] {1}, "so.pdf");
        when(documents.render(form)).thenReturn(pdf);

        assertThat(service.preview(form)).isSameAs(pdf);
        // Không gửi gì (form trống): vẫn dựng được văn bản từ DTO rỗng, không ném lỗi validate.
        assertThat(service.preview(null)).isSameAs(pdf);
        verify(bookRepository, never()).save(any());
        verify(documents, never()).freeze(any());
    }

    @Test
    @DisplayName("Phê duyệt chưa đủ chân ký: vẫn Chờ duyệt, file hiện hành đổi sang bản vừa ký chồng, trả cảnh báo engine")
    void approve_intermediateSignerStaysPending() {
        PreservationBook entity = pendingInternal(7L);
        when(approvalEngine.approve(any())).thenReturn(
                new ApprovalOutcome(ApprovalOutcome.State.PENDING, "k2.pdf", null, List.of(), "chưa giao được bước kế"));

        PreservationBookDto result = service.approve(7L, "123456");

        assertThat(entity.getApprovalStatus()).isEqualTo("ChoDuyet");
        assertThat(entity.getCurrentFileKey()).isEqualTo("k2.pdf");
        assertThat(result.getWarning()).isEqualTo("chưa giao được bước kế");
    }

    @Test
    @DisplayName("Phê duyệt: trả tên chân ký người đăng nhập vừa ký (bỏ tiền tố KT.) để FE báo 'Đã ghi nhận ký số của …'")
    void approve_returnsSignedStepName() {
        pendingInternal(7L);
        TaskViewDto other = new TaskViewDto();
        other.setAssignee("truongdiemkho.phucly");
        other.setName("Trưởng điểm kho");
        TaskViewDto mine = new TaskViewDto();
        mine.setAssignee("demo.ccq");
        mine.setName("KT.Chi cục trưởng");
        when(taskFacadeService.activeTasksByBusinessKey("PRESERVATION_BOOK:7")).thenReturn(List.of(other, mine));
        when(approvalEngine.approve(any())).thenReturn(
                new ApprovalOutcome(ApprovalOutcome.State.PENDING, "k2.pdf", null, List.of()));

        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("demo.ccq");
            assertThat(service.approve(7L, "123456").getSignedStepName()).isEqualTo("Chi cục trưởng");
        }
    }

    @Test
    @DisplayName("Phê duyệt: bpm lỗi khi tra bước ký ⇒ vẫn duyệt, tên chân ký null")
    void approve_stepLookupFailureStillApproves() {
        pendingInternal(7L);
        when(taskFacadeService.activeTasksByBusinessKey(any())).thenThrow(new IllegalStateException("bpm down"));
        when(approvalEngine.approve(any())).thenReturn(
                new ApprovalOutcome(ApprovalOutcome.State.PENDING, "k2.pdf", null, List.of()));

        assertThat(service.approve(7L, "123456").getSignedStepName()).isNull();
        verify(approvalEngine).approve(any());
    }

    @Test
    @DisplayName("Phê duyệt thiếu mã PIN: chặn, không gọi engine")
    void approve_requiresPin() {
        PreservationBook entity = pendingInternal(7L);

        assertThatThrownBy(() -> service.approve(7L, "  ")).isInstanceOf(ValidationException.class);

        assertThat(entity.getApprovalStatus()).isEqualTo("ChoDuyet");
        verify(approvalEngine, never()).approve(any());
    }

    @Test
    @DisplayName("Sổ trình TRƯỚC luồng 4 bước (Chờ duyệt, không có file ký): duyệt thẳng như cũ để không treo")
    void approve_legacyPendingWithoutFile() {
        PreservationBook entity = book(7L, "ChoDuyet");

        service.approve(7L, "123456");

        assertThat(entity.getApprovalStatus()).isEqualTo("DaDuyet");
        verify(approvalEngine, never()).approve(any());
    }

    @Test
    @DisplayName("Phê duyệt bản Dự thảo: bị chặn")
    void approve_blockedWhenDraft() {
        book(7L, "DuThao");

        assertThatThrownBy(() -> service.approve(7L, "123456")).isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("Từ chối sổ đang ký trong hệ thống: engine ghi dòng REJECTED + lý do đã cắt khoảng trắng, sổ TuChoi")
    void reject_setsRejectedStatus() {
        PreservationBook entity = pendingInternal(7L);
        when(approvalEngine.reject(any(), eq("Thiếu chữ ký thủ kho"))).thenReturn(
                new ApprovalOutcome(ApprovalOutcome.State.REJECTED, "k1.pdf", null, List.of()));

        service.reject(7L, "  Thiếu chữ ký thủ kho  ");

        assertThat(entity.getApprovalStatus()).isEqualTo("TuChoi");
        verify(approvalEngine).reject(any(), eq("Thiếu chữ ký thủ kho"));
    }

    @Test
    @DisplayName("Từ chối sổ trình trước luồng 4 bước: chỉ ghi dòng REJECTED vai APPROVER (không có bước Flowable)")
    void reject_legacyRecordsRejection() {
        PreservationBook entity = book(7L, "ChoDuyet");
        when(approvalEngine.recordRejection(any(), eq("APPROVER"), eq("Sai số lượng"))).thenReturn(
                new ApprovalOutcome(ApprovalOutcome.State.REJECTED, null, null, List.of()));

        service.reject(7L, "Sai số lượng");

        assertThat(entity.getApprovalStatus()).isEqualTo("TuChoi");
        verify(approvalEngine, never()).reject(any(), any());
    }

    @Test
    @DisplayName("Sổ Từ chối (chi tiết lẫn danh sách — cùng enrich): trả lý do từ chối đã lưu")
    void getById_returnsRejectReason() {
        book(7L, "TuChoi");
        when(signatureRepository.findByOwnerTableAndOwnerIdIn(OWNER_TABLE, List.of(7L)))
                .thenReturn(List.of(DocSignature.builder().ownerId(7L).signRole("truongDiemKho")
                        .signResult("REJECTED").rejectReason("Thiếu chữ ký thủ kho").build()));

        assertThat(service.getById(7L).getRejectReason()).isEqualTo("Thiếu chữ ký thủ kho");
    }

    @Test
    @DisplayName("Sổ chưa duyệt, chưa từ chối (Dự thảo): không đọc chữ ký bìa")
    void getById_skipsSignaturesWhenDraft() {
        book(7L, "DuThao");

        assertThat(service.getById(7L).getRejectReason()).isNull();
        verify(signatureRepository, never()).findByOwnerTableAndOwnerIdIn(any(), any());
    }

    @Test
    @DisplayName("Sổ Đã duyệt: đọc chữ ký để lấy Ngày mở sổ, nhưng không có lý do từ chối")
    void getById_approvedHasNoRejectReason() {
        book(7L, "DaDuyet");
        when(signatureRepository.findByOwnerTableAndOwnerIdIn(OWNER_TABLE, List.of(7L)))
                .thenReturn(List.of(DocSignature.builder().ownerId(7L).signResult("SIGNED")
                        .signedAt(java.time.LocalDateTime.of(2026, 10, 22, 9, 0)).build()));

        PreservationBookDto result = service.getById(7L);

        assertThat(result.getRejectReason()).isNull();
        assertThat(result.getOpenedDate()).isEqualTo(java.time.LocalDate.of(2026, 10, 22));
    }

    @Test
    @DisplayName("Từ chối không có lý do: báo lỗi, KHÔNG đổi trạng thái")
    void reject_requiresReason() {
        PreservationBook entity = book(7L, "ChoDuyet");

        assertThatThrownBy(() -> service.reject(7L, "  ")).isInstanceOf(ValidationException.class);

        assertThat(entity.getApprovalStatus()).isEqualTo("ChoDuyet");
    }

    @Test
    @DisplayName("Số sổ tự sinh theo quy tắc Danh mục chứng từ: cấp theo Chi cục của vị trí kho")
    void create_generatesBookNoByDocTypeRule() {
        Warehouse lot = new Warehouse();
        lot.setId(3L);
        lot.setWhLevel("LOT");
        lot.setParentId(2L);
        Warehouse branch = new Warehouse();
        branch.setId(2L);
        branch.setWhLevel("BRANCH");
        branch.setCode("CCKVX");
        when(warehouseRepository.findById(3L)).thenReturn(Optional.of(lot));
        when(warehouseRepository.findById(2L)).thenReturn(Optional.of(branch));
        when(docNoGenerator.next("STD", 2L, "CCKVX")).thenReturn("STD-0001-2026-CCKVX");
        when(bookRepository.existsByBookNo(anyString())).thenReturn(false);
        when(mapper.toEntity(any(PreservationBookDto.class))).thenReturn(new PreservationBook());

        PreservationBookDto dto = new PreservationBookDto();
        dto.setQty(new BigDecimal("10"));
        dto.setWarehouseId(3L);
        dto.setContractNo("HD-01/2026");

        service.create(dto);

        assertThat(dto.getBookNo()).isEqualTo("STD-0001-2026-CCKVX");
    }

    @Test
    @DisplayName("Số sổ dự phòng khi chưa cấp được theo quy tắc: STD-<số 4 chữ số>-<năm>, bỏ qua số đã dùng")
    void create_fallbackBookNoSkipsUsedNumbers() {
        String year = String.valueOf(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH).getYear());
        // Vị trí kho (Lô 3, stub ở setUp) không thuộc Chi cục nào -> không gọi được bộ cấp số.
        when(bookRepository.countByBookNoStartingWith("STD-")).thenReturn(4L);
        when(bookRepository.existsByBookNo("STD-0005-" + year)).thenReturn(true);
        when(bookRepository.existsByBookNo("STD-0006-" + year)).thenReturn(false);
        when(mapper.toEntity(any(PreservationBookDto.class))).thenReturn(new PreservationBook());

        PreservationBookDto dto = new PreservationBookDto();
        dto.setQty(new BigDecimal("10"));
        dto.setWarehouseId(3L);
        dto.setContractNo("HD-01/2026");

        service.create(dto);

        assertThat(dto.getBookNo()).isEqualTo("STD-0006-" + year);
    }

    @Test
    @DisplayName("Tạo sổ (So-bao-quan.md Validate): đã có sổ hiệu lực cho cùng vị trí + mặt hàng → chặn, không lưu")
    void create_blockedWhenActiveBookExists() {
        when(bookRepository.existsByBookNo(anyString())).thenReturn(false);
        when(bookRepository.existsActiveOther(null, 3L, 22L)).thenReturn(true);

        PreservationBookDto dto = new PreservationBookDto();
        dto.setQty(new BigDecimal("10"));
        dto.setBookNo("STD-0020-2026");
        dto.setWarehouseId(3L);
        dto.setGoodsId(22L);
        dto.setContractNo("HD-01/2026");

        assertThatThrownBy(() -> service.create(dto)).isInstanceOf(ValidationException.class);
        verify(messageHelper).getMessage("preservationBook.validation.activeExists");
        verify(bookRepository, never()).save(any(PreservationBook.class));
    }

    @Test
    @DisplayName("Thời gian nhập: đến ngày trước từ ngày thì chặn, không lưu; bằng nhau thì được")
    void create_rejectsReversedImportPeriod() {
        when(bookRepository.existsByBookNo(anyString())).thenReturn(false);
        when(mapper.toEntity(any(PreservationBookDto.class))).thenReturn(new PreservationBook());

        PreservationBookDto reversed = new PreservationBookDto();
        reversed.setQty(new BigDecimal("10"));
        reversed.setBookNo("STD-0010-2026");
        reversed.setWarehouseId(3L);
        reversed.setContractNo("HD-01/2026");
        reversed.setImportFromDate(LocalDate.of(2026, 9, 30));
        reversed.setImportToDate(LocalDate.of(2026, 8, 26));

        assertThatThrownBy(() -> service.create(reversed)).isInstanceOf(ValidationException.class);
        verify(bookRepository, never()).save(any(PreservationBook.class));

        PreservationBookDto sameDay = new PreservationBookDto();
        sameDay.setQty(new BigDecimal("10"));
        sameDay.setBookNo("STD-0011-2026");
        sameDay.setWarehouseId(3L);
        sameDay.setContractNo("HD-01/2026");
        sameDay.setImportFromDate(LocalDate.of(2026, 9, 30));
        sameDay.setImportToDate(LocalDate.of(2026, 9, 30));

        service.create(sameDay);

        verify(bookRepository).save(any(PreservationBook.class));
    }

    @Test
    @DisplayName("Số lượng (tester 16/10): bắt buộc và LỚN HƠN 0 — để trống báo 'bắt buộc'; 0, -50, -0,001 báo 'phải lớn hơn 0'; không lưu; số dương và số thập phân lưu được")
    void create_requiresPositiveQuantity() {
        echoMessageKeys();
        when(bookRepository.existsByBookNo(anyString())).thenReturn(false);
        when(mapper.toEntity(any(PreservationBookDto.class))).thenReturn(new PreservationBook());

        String[][] rejected = {
                {null, "preservationBook.validation.qty.required"},
                {"0", "preservationBook.validation.qty.positive"},
                {"-50", "preservationBook.validation.qty.positive"},
                {"-0.001", "preservationBook.validation.qty.positive"},
        };
        for (String[] row : rejected) {
            PreservationBookDto bad = new PreservationBookDto();
            bad.setBookNo("STD-0020-2026");
            bad.setWarehouseId(3L);
            bad.setContractNo("HD-01/2026");
            bad.setQty(row[0] == null ? null : new BigDecimal(row[0]));

            assertThatThrownBy(() -> service.create(bad))
                    .isInstanceOf(ValidationException.class)
                    .hasMessage(row[1]);
        }
        verify(bookRepository, never()).save(any(PreservationBook.class));

        String[] allowed = {"0.001", "50", "12.5"};
        for (int i = 0; i < allowed.length; i++) {
            PreservationBookDto ok = new PreservationBookDto();
            ok.setBookNo("STD-003" + i + "-2026");
            ok.setWarehouseId(3L);
            ok.setContractNo("HD-01/2026");
            ok.setQty(new BigDecimal(allowed[i]));
            service.create(ok);
        }
        verify(bookRepository, times(allowed.length)).save(any(PreservationBook.class));
    }

    @Test
    @DisplayName("Sửa sổ Dự thảo: cùng luật số lượng > 0 — sửa thành -50 bị chặn, không ghi đè số lượng cũ")
    void update_rejectsNonPositiveQuantity() {
        echoMessageKeys();
        PreservationBook entity = book(7L, "DuThao");
        when(bookRepository.existsByBookNoAndBookIdNot(anyString(), any())).thenReturn(false);

        PreservationBookDto dto = new PreservationBookDto();
        dto.setId(7L);
        dto.setBookNo("03/2026");
        dto.setWarehouseId(3L);
        dto.setContractNo("HD-01/2026");
        dto.setQty(new BigDecimal("-50"));

        assertThatThrownBy(() -> service.update(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessage("preservationBook.validation.qty.positive");
        assertThat(entity.getQty()).isEqualByComparingTo("10");
    }

    @Test
    @DisplayName("Gửi duyệt: sổ Dự thảo lập trước khi có luật (số lượng trống/0/âm) bị chặn, giữ nguyên Dự thảo — kể cả gửi duyệt bên ngoài")
    void submit_blocksLegacyDraftWithInvalidQuantity() {
        echoMessageKeys();
        PreservationBook entity = book(7L, "DuThao");
        PreservationBookDto external = new PreservationBookDto();
        external.setSignSubmitMode("EXTERNAL");
        external.setExtApprovalNo("123/QD-DTNN");
        external.setExtApprovalDate(LocalDate.of(2026, 9, 16));

        PreservationBookDto internal = new PreservationBookDto();

        for (BigDecimal qty : new BigDecimal[] {null, BigDecimal.ZERO, new BigDecimal("-50")}) {
            entity.setQty(qty);
            assertThatThrownBy(() -> service.submit(7L, internal))
                    .isInstanceOf(ValidationException.class);
            assertThatThrownBy(() -> service.submit(7L, external)).isInstanceOf(ValidationException.class);
        }

        assertThat(entity.getApprovalStatus()).isEqualTo("DuThao");
        verify(bookRepository, never()).save(any(PreservationBook.class));
    }

    private static com.fis.inventory.entity.Goods goods(Long id, String uom) {
        return com.fis.inventory.entity.Goods.builder().goodsId(id).goodsName("Gạo tẻ").uom(uom).status(1).build();
    }

    @Test
    @DisplayName("Tester 16/10: lập sổ khi ô Đơn vị tính để trống → backend điền theo mặt hàng (lưu MÃ UNIT, không lưu tên)")
    void create_fillsBlankUomFromGoods() {
        when(bookRepository.existsByBookNo(anyString())).thenReturn(false);
        PreservationBook mapped = new PreservationBook();
        mapped.setGoodsId(11L);
        when(mapper.toEntity(any(PreservationBookDto.class))).thenReturn(mapped);
        when(goodsRepository.findByGoodsIdIn(List.of(11L))).thenReturn(List.of(goods(11L, "11")));

        PreservationBookDto dto = new PreservationBookDto();
        dto.setBookNo("STD-0040-2026");
        dto.setWarehouseId(3L);
        dto.setContractNo("HD-01/2026");
        dto.setQty(new BigDecimal("10"));
        dto.setGoodsId(11L);
        service.create(dto);

        ArgumentCaptor<PreservationBook> saved = ArgumentCaptor.forClass(PreservationBook.class);
        verify(bookRepository).save(saved.capture());
        assertThat(saved.getValue().getUom()).isEqualTo("11");
    }

    @Test
    @DisplayName("Đơn vị tính đã có (FE tự điền theo hợp đồng hoặc người dùng nhập) thì GIỮ NGUYÊN, chỉ cắt khoảng trắng — không bị danh mục hàng đè")
    void create_keepsProvidedUom() {
        when(bookRepository.existsByBookNo(anyString())).thenReturn(false);
        PreservationBook mapped = new PreservationBook();
        mapped.setGoodsId(11L);
        mapped.setUom("  5 ");
        when(mapper.toEntity(any(PreservationBookDto.class))).thenReturn(mapped);

        PreservationBookDto dto = new PreservationBookDto();
        dto.setBookNo("STD-0041-2026");
        dto.setWarehouseId(3L);
        dto.setContractNo("HD-01/2026");
        dto.setQty(new BigDecimal("10"));
        service.create(dto);

        ArgumentCaptor<PreservationBook> saved = ArgumentCaptor.forClass(PreservationBook.class);
        verify(bookRepository).save(saved.capture());
        assertThat(saved.getValue().getUom()).isEqualTo("5");
    }

    @Test
    @DisplayName("Sửa sổ: ô Đơn vị tính trống thì điền theo mặt hàng; mặt hàng không có đơn vị trong danh mục thì để trống (không lỗi)")
    void update_fillsBlankUomFromGoods() {
        PreservationBook entity = book(7L, "DuThao");
        when(bookRepository.existsByBookNoAndBookIdNot(anyString(), any())).thenReturn(false);
        when(goodsRepository.findByGoodsIdIn(List.of(11L))).thenReturn(List.of(goods(11L, null)));

        PreservationBookDto dto = new PreservationBookDto();
        dto.setId(7L);
        dto.setBookNo("03/2026");
        dto.setWarehouseId(3L);
        dto.setContractNo("HD-01/2026");
        dto.setQty(new BigDecimal("10"));
        dto.setGoodsId(11L);
        dto.setUom("   ");
        service.update(dto);

        assertThat(entity.getUom()).isNull();

        when(goodsRepository.findByGoodsIdIn(List.of(11L))).thenReturn(List.of(goods(11L, "5")));
        service.update(dto);

        assertThat(entity.getUom()).isEqualTo("5");
    }

    @Test
    @DisplayName("Sổ lập trước đây chưa có đơn vị tính: màn Xem / danh sách / bản in lấy theo mặt hàng; sổ đã có đơn vị thì giữ")
    void getById_fillsBlankUomFromGoods() {
        PreservationBook blank = book(7L, "DaDuyet");
        blank.setGoodsId(11L);
        PreservationBook typed = book(8L, "DaDuyet");
        typed.setGoodsId(11L);
        typed.setUom("5");
        when(goodsRepository.findByGoodsIdIn(List.of(11L))).thenReturn(List.of(goods(11L, "11")));
        when(bookRepository.findUomNames()).thenReturn(List.<Object[]>of(
                new Object[] {"11", "Tấn"}, new Object[] {"5", "kg"}));

        // DTO giữ MÃ ở uom, tên ở uomName
        assertThat(service.getById(7L).getUom()).isEqualTo("11");
        assertThat(service.getById(7L).getUomName()).isEqualTo("Tấn");
        assertThat(service.getById(8L).getUom()).isEqualTo("5");
        assertThat(service.getById(8L).getUomName()).isEqualTo("kg");
    }

    @Test
    @DisplayName("BA 14/10 (câu 16): nguồn của sổ là SỐ HỢP ĐỒNG — bắt buộc, trống thì chặn, không lưu; có thì cắt khoảng trắng; chỉ có Số QĐ thì vẫn chặn")
    void create_requiresContractNo() {
        when(bookRepository.existsByBookNo(anyString())).thenReturn(false);
        when(mapper.toEntity(any(PreservationBookDto.class))).thenReturn(new PreservationBook());

        PreservationBookDto blank = new PreservationBookDto();
        blank.setBookNo("STD-0014-2026");
        blank.setWarehouseId(3L);
        blank.setContractNo("   ");
        // Số QĐ nhập là khóa của bản trước 14/10: có nó mà thiếu Số HĐ thì không còn đủ điều kiện lưu.
        blank.setDecisionNo("QD-01/2026");
        assertThatThrownBy(() -> service.create(blank)).isInstanceOf(ValidationException.class);
        verify(bookRepository, never()).save(any(PreservationBook.class));

        PreservationBookDto dto = new PreservationBookDto();
        dto.setQty(new BigDecimal("10"));
        dto.setBookNo("STD-0015-2026");
        dto.setWarehouseId(3L);
        dto.setContractNo(" HD-02/2026 ");
        when(signatureRepository.findFullName(any())).thenReturn("Lê Cán Bộ");
        when(signatureRepository.findUserId(any())).thenReturn(42L);
        dto.setInspector("FE gửi lên");
        ArgumentCaptor<PreservationBook> saved = ArgumentCaptor.forClass(PreservationBook.class);
        try (MockedStatic<CoreUtils> core = mockStatic(CoreUtils.class)) {
            core.when(CoreUtils::getUsername).thenReturn("canbo01");
            service.create(dto);
        }
        assertThat(dto.getContractNo()).isEqualTo("HD-02/2026");
        // Số QĐ không còn bắt buộc, cũng không tự điền.
        assertThat(dto.getDecisionNo()).isNull();
        // Đặc tả 12/10: Cán bộ kiểm tra tự điền theo tài khoản lập sổ, không nhận từ FE.
        verify(bookRepository).save(saved.capture());
        assertThat(saved.getValue().getInspector()).isEqualTo("Lê Cán Bộ");
        assertThat(saved.getValue().getInspectorUserId()).isEqualTo(42L);
    }

    @Test
    @DisplayName("Sửa sổ cũ lập theo QĐ: chọn Số HĐ rồi lưu thì Số QĐ cũ vẫn giữ (FE không gửi Số QĐ cũng không bị xóa)")
    void update_keepsLegacyDecisionNo() {
        PreservationBook entity = book(7L, "DuThao");
        entity.setDecisionNo("QD-OLD/2025");
        when(bookRepository.existsByBookNoAndBookIdNot(anyString(), any())).thenReturn(false);

        PreservationBookDto dto = new PreservationBookDto();
        dto.setQty(new BigDecimal("10"));
        dto.setId(7L);
        dto.setBookNo("03/2026");
        dto.setWarehouseId(40L);
        dto.setContractNo(" HD-05/2026 ");

        service.update(dto);

        assertThat(entity.getContractNo()).isEqualTo("HD-05/2026");
        assertThat(entity.getDecisionNo()).isEqualTo("QD-OLD/2025");
    }

    @Test
    @DisplayName("Sửa sổ: FE gửi Số QĐ (sổ cũ đọc lại rồi lưu) thì ghi đúng giá trị gửi lên")
    void update_writesDecisionNoWhenSent() {
        PreservationBook entity = book(7L, "DuThao");
        entity.setDecisionNo("QD-OLD/2025");
        when(bookRepository.existsByBookNoAndBookIdNot(anyString(), any())).thenReturn(false);

        PreservationBookDto dto = new PreservationBookDto();
        dto.setQty(new BigDecimal("10"));
        dto.setId(7L);
        dto.setBookNo("03/2026");
        dto.setWarehouseId(40L);
        dto.setContractNo("HD-05/2026");
        dto.setDecisionNo(" QD-NEW/2026 ");

        service.update(dto);

        assertThat(entity.getDecisionNo()).isEqualTo("QD-NEW/2026");
    }

    @Test
    @DisplayName("Đặc tả 01/10: vị trí lưu kho phải tới Ngăn/Lô — gắn vào Nhà kho hoặc nút không tồn tại thì chặn")
    void create_rejectsNonLeafLocation() {
        when(warehouseRepository.findById(30L)).thenReturn(Optional.of(warehouse(30L, "BUILDING", null)));
        when(warehouseRepository.findById(77L)).thenReturn(Optional.empty());
        when(bookRepository.existsByBookNo(anyString())).thenReturn(false);

        PreservationBookDto building = new PreservationBookDto();
        building.setBookNo("STD-0012-2026");
        building.setWarehouseId(30L);
        building.setContractNo("HD-01/2026");
        assertThatThrownBy(() -> service.create(building)).isInstanceOf(ValidationException.class);

        PreservationBookDto missing = new PreservationBookDto();
        missing.setBookNo("STD-0013-2026");
        missing.setWarehouseId(77L);
        missing.setContractNo("HD-01/2026");
        assertThatThrownBy(() -> service.create(missing)).isInstanceOf(ValidationException.class);

        verify(bookRepository, never()).save(any(PreservationBook.class));
    }

    @Test
    @DisplayName("Lập sổ: trạng thái sổ luôn là Chưa mở, không nhận giá trị gửi lên")
    void create_startsNotOpen() {
        when(bookRepository.existsByBookNo(anyString())).thenReturn(false);
        PreservationBook mapped = new PreservationBook();
        mapped.setLogStatus("da-dong");
        when(mapper.toEntity(any(PreservationBookDto.class))).thenReturn(mapped);

        PreservationBookDto dto = new PreservationBookDto();
        dto.setQty(new BigDecimal("10"));
        dto.setBookNo("STD-0009-2026");
        dto.setWarehouseId(3L);
        dto.setContractNo("HD-01/2026");

        service.create(dto);

        assertThat(mapped.getLogStatus()).isEqualTo("2");
        assertThat(mapped.getClosedAt()).isNull();
    }

    @Test
    @DisplayName("Phê duyệt: bìa Đã duyệt thì sổ chuyển Đã mở")
    void approve_opensBook() {
        PreservationBook entity = pendingInternal(7L);
        entity.setLogStatus("chua-mo");
        when(approvalEngine.approve(any())).thenReturn(
                new ApprovalOutcome(ApprovalOutcome.State.APPROVED, "k4.pdf", null, List.of()));

        service.approve(7L, "123456");

        assertThat(entity.getApprovalStatus()).isEqualTo("DaDuyet");
        assertThat(entity.getLogStatus()).isEqualTo("1");
    }

    @Test
    @DisplayName("Đóng sổ: Đã mở -> Đã đóng, ghi thời điểm đóng; sổ Chưa mở thì chặn")
    void close_onlyFromOpen() {
        PreservationBook open = book(7L, "DaDuyet");
        open.setLogStatus("da-mo");

        service.close(7L);

        assertThat(open.getLogStatus()).isEqualTo("0");
        assertThat(open.getClosedAt()).isNotNull();

        PreservationBook draft = book(8L, "DuThao");
        draft.setLogStatus("chua-mo");
        assertThatThrownBy(() -> service.close(8L)).isInstanceOf(ValidationException.class);
        // Bị chặn thì không ghi gì: mã cũ còn nguyên (chỉ lần GHI mới đổi sang mã mới).
        assertThat(draft.getLogStatus()).isEqualTo("chua-mo");
    }

    @Test
    @DisplayName("Mã trạng thái sổ theo sheet BA (1 Đang mở / 0 Đã đóng): đóng, mở lại đều chạy trên mã mới; đọc mã cũ cũng ra mã mới")
    void closeAndReopen_workOnNewLogStatusCodes() {
        PreservationBook open = book(7L, "DaDuyet");
        open.setLogStatus("1");

        service.close(7L);
        assertThat(open.getLogStatus()).isEqualTo("0");

        service.reopen(7L);
        assertThat(open.getLogStatus()).isEqualTo("1");

        assertThat(PreservationBookServiceImpl.effectiveLogStatus("da-mo", "DaDuyet")).isEqualTo("1");
        assertThat(PreservationBookServiceImpl.effectiveLogStatus("chua-mo", "DuThao")).isEqualTo("2");
        assertThat(PreservationBookServiceImpl.effectiveLogStatus(null, "DaDuyet")).isEqualTo("1");
        assertThat(PreservationBookServiceImpl.effectiveLogStatus(null, "DuThao")).isEqualTo("2");
    }

    @Test
    @DisplayName("Sổ cũ chưa có cột trạng thái sổ: bìa Đã duyệt coi như Đã mở nên đóng được")
    void close_legacyApprovedBookCountsAsOpen() {
        PreservationBook legacy = book(7L, "DaDuyet");

        service.close(7L);

        assertThat(legacy.getLogStatus()).isEqualTo("0");
    }

    @Test
    @DisplayName("Mở lại sổ: chặn khi đã có sổ khác còn hiệu lực cho cùng vị trí kho + mặt hàng")
    void reopen_blockedWhenAnotherBookOpen() {
        PreservationBook closed = book(7L, "DaDuyet");
        closed.setLogStatus("da-dong");
        closed.setWarehouseId(40L);
        closed.setDecisionNo("QD-01/2026");
        closed.setGoodsId(22L);
        when(bookRepository.existsActiveOther(7L, 40L, 22L)).thenReturn(true);

        assertThatThrownBy(() -> service.reopen(7L)).isInstanceOf(ValidationException.class);
        assertThat(closed.getLogStatus()).isEqualTo("da-dong");

        when(bookRepository.existsActiveOther(7L, 40L, 22L)).thenReturn(false);
        service.reopen(7L);

        assertThat(closed.getLogStatus()).isEqualTo("1");
        assertThat(closed.getReopenedAt()).isNotNull();
    }

    @Test
    @DisplayName("Xóa: sổ Dự thảo đã có ghi chép thì chặn; chưa có ghi chép thì xóa được")
    void delete_blockedWhenBookHasLogs() {
        book(7L, "DuThao");
        when(logRepository.countByBookId(7L)).thenReturn(2L);

        assertThatThrownBy(() -> service.delete(7L)).isInstanceOf(ValidationException.class);
        verify(bookRepository, never()).deleteById(any());

        when(logRepository.countByBookId(7L)).thenReturn(0L);
        service.delete(7L);

        verify(bookRepository).deleteById(7L);
    }

    @Test
    @DisplayName("Người dùng tự nhập số sổ thì GIỮ NGUYÊN, không sinh đè")
    void create_keepsProvidedBookNo() {
        when(bookRepository.existsByBookNo(anyString())).thenReturn(false);
        when(mapper.toEntity(any(PreservationBookDto.class))).thenReturn(new PreservationBook());

        PreservationBookDto dto = new PreservationBookDto();
        dto.setQty(new BigDecimal("10"));
        dto.setBookNo("99/2026");
        dto.setWarehouseId(3L);
        dto.setContractNo("HD-01/2026");

        service.create(dto);

        assertThat(dto.getBookNo()).isEqualTo("99/2026");
        verify(docNoGenerator, never()).next(anyString(), any(), any());
    }
}
