package com.fis.configengine.service.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.engine.ApprovalMethodPolicy;
import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.sim.SimSignContext;
import com.fis.approval.sim.SimSignException;
import com.fis.approval.sim.SimSignSaved;
import com.fis.approval.store.SignatureStore;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.configengine.service.StockPostingService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.http.HttpStatus;

/** Luồng chứng từ động: chỉ Chờ duyệt + INTERNAL ký được; lưu bản ký đi cùng đường Phê duyệt, idempotent. */
class DocSimSignFlowTest {

    private static final String TX = "cda84e76-44e8-4030-84ea-f3673e40bb78";

    private final DocHeaderRepository repo = mock(DocHeaderRepository.class);
    private final DocApprovalEngineAdapter adapter = mock(DocApprovalEngineAdapter.class);
    private final ApprovalEngine engine = mock(ApprovalEngine.class);
    private final SignatureStore store = mock(SignatureStore.class);
    private final StockPostingService stock = mock(StockPostingService.class);
    private final DocTypePolicyService policy = mock(DocTypePolicyService.class);
    private final DocApprovalMethodService methods = mock(DocApprovalMethodService.class);
    private final DocSimSignFlow flow = new DocSimSignFlow(repo, adapter, engine, store, stock, policy, methods);

    private DocHeader doc;
    private final ApprovalTarget target = ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(12L)
            .fileKey("import/f.pdf").displayCode("BB/001").build();

    @BeforeEach
    void setUp() {
        doc = DocHeader.builder().docHeaderId(12L).docTypeCode("BBKN").processKey("p1")
                .approvalStatus(AppConstants.ApprovalStatus.PENDING).signSubmitMode(AppConstants.SignSubmitMode.INTERNAL)
                .currentFileKey("import/f.pdf").build();
        when(repo.findActiveById(12L)).thenReturn(Optional.of(doc));
        when(repo.findByIdForUpdate(12L)).thenReturn(Optional.of(doc));
        when(adapter.target(any(), eq("p1"), eq(DocChosenSigners.Mode.LENIENT))).thenReturn(target);
    }

    private static final String REF = "DOC_HEADER:12:KEEPER:v0123456789ab";

    private static SimSignException thrown(Runnable call) {
        try {
            call.run();
        } catch (SimSignException e) {
            return e;
        }
        throw new AssertionError("không ném SimSignException");
    }

    @Test
    void prepare_chungTuChoDuyetInternal_traBuocDangGiaoChoNguoiGoi() {
        when(engine.currentStep(target)).thenReturn(new ApprovalEngine.Step("t1", "KEEPER", "Thủ kho"));

        SimSignContext ctx = flow.prepare(12L);

        assertThat(ctx.sourceRef()).isEqualTo(SimSignContext.sourceRefOf(target, "KEEPER"))
                .matches("DOC_HEADER:12:KEEPER:v[0-9a-f]{12}");
        assertThat(ctx.stepName()).isEqualTo("Thủ kho");
        assertThat(ctx.target()).isSameAs(target);
    }

    @Test
    void prepare_khongPhaiChoDuyetInternal_409() {
        for (String status : new String[] {AppConstants.ApprovalStatus.DRAFT, AppConstants.ApprovalStatus.APPROVED,
                AppConstants.ApprovalStatus.REJECTED}) {
            doc.setApprovalStatus(status);
            SimSignException e = thrown(() -> flow.prepare(12L));
            assertThat(e.status()).as(status).isEqualTo(HttpStatus.CONFLICT);
        }
        doc.setApprovalStatus(AppConstants.ApprovalStatus.PENDING);
        doc.setSignSubmitMode(AppConstants.SignSubmitMode.EXT_SYSTEM);
        assertThat(thrown(() -> flow.prepare(12L)).status()).isEqualTo(HttpStatus.CONFLICT);
        verify(engine, never()).currentStep(any());
    }

    @Test
    void prepare_loaiChungTuChiDoc_409() {
        when(policy.readOnlyRecord("BBKN")).thenReturn(true);

        assertThat(thrown(() -> flow.prepare(12L)).status()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void prepare_khongCoHoacNgoaiPhamVi_404() {
        when(repo.findActiveById(99L)).thenReturn(Optional.empty());

        assertThat(thrown(() -> flow.prepare(99L)).status()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void prepare_nguoiKhacDuocGiao_403TuEngine() {
        when(engine.currentStep(target)).thenThrow(new SimSignException(HttpStatus.FORBIDDEN, "SIM_NOT_ASSIGNEE", "k"));

        assertThat(thrown(() -> flow.prepare(12L)).status()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void complete_diCungDuongPheDuyet_apDungKetQuaRoiDongBoSoKhoVaLuu() {
        ApprovalOutcome outcome = new ApprovalOutcome(ApprovalOutcome.State.APPROVED, "import/sim-signed/new.pdf", null,
                List.of(), null);
        when(engine.approveWithSignedFile(target, REF, "import/sim-signed/new.pdf", TX, "SERIAL-1")).thenReturn(outcome);
        doc.setCurrentFileKey("import/sim-signed/new.pdf");

        SimSignSaved saved = flow.complete(12L, REF, "import/sim-signed/new.pdf", TX, "SERIAL-1");

        assertThat(saved.maGiaoDich()).isEqualTo(TX);
        assertThat(saved.trangThai()).isEqualTo("APPROVED");
        assertThat(saved.fileKey()).isEqualTo("import/sim-signed/new.pdf");
        verify(adapter).apply(doc, outcome);
        verify(stock).sync(doc);
        verify(repo).save(doc);
        assertThat(doc.getUpdatedAt()).isNotNull();
    }

    @Test
    void complete_extRefDaCo_traBanDaLuu_khongKyLanHai() {
        when(store.hasExtRef("DOC_HEADER", 12L, TX)).thenReturn(true);
        doc.setApprovalStatus(AppConstants.ApprovalStatus.APPROVED);

        SimSignSaved saved = flow.complete(12L, REF, "k/second.pdf", TX, null);

        assertThat(saved.trangThai()).isEqualTo("APPROVED");
        assertThat(saved.fileKey()).isEqualTo("import/f.pdf");
        verify(engine, never()).approveWithSignedFile(any(), any(), any(), any(), any());
        verify(repo, never()).save(any());
    }

    @Test
    void complete_vanBanDoiHoacBuocChuyen_engine409DocumentChanged_khongApDungKhongLuu() {
        when(engine.approveWithSignedFile(target, REF, "k.pdf", TX, null)).thenThrow(
                new SimSignException(HttpStatus.CONFLICT, "SIM_DOCUMENT_CHANGED", "approval.sim.documentChanged"));

        assertThat(thrown(() -> flow.complete(12L, REF, "k.pdf", TX, null)).code()).isEqualTo("SIM_DOCUMENT_CHANGED");
        verify(adapter, never()).apply(any(), any());
        verify(repo, never()).save(any());
    }

    @Test
    void complete_khongConChoDuyet_409() {
        doc.setApprovalStatus(AppConstants.ApprovalStatus.APPROVED);

        assertThat(thrown(() -> flow.complete(12L, REF, "k.pdf", TX, null)).status()).isEqualTo(HttpStatus.CONFLICT);
        verify(engine, never()).approveWithSignedFile(any(), any(), any(), any(), any());
    }

    @Test
    void complete_dongDangBiKhoaQuaLau_409() {
        when(repo.findByIdForUpdate(12L)).thenThrow(new CannotAcquireLockException("timeout"));

        assertThat(thrown(() -> flow.complete(12L, REF, "k.pdf", TX, null)).code()).isEqualTo("SIM_LOCKED");
    }

    @Test
    void current_traTrangThaiHienTai() {
        assertThat(flow.current(12L, TX).trangThai()).isEqualTo("PENDING");
        assertThatThrownBy(() -> flow.current(99L, TX)).isInstanceOf(SimSignException.class);
    }

    @Test
    void prepareVaComplete_simKhongThuocDanhSachCuaChungTu_400_khongKy() {
        doThrow(ApprovalMethodPolicy.methodNotAllowed()).when(methods)
                .requireMethod(doc, DocApprovalMethodService.SIM);

        assertThat(thrown(() -> flow.prepare(12L)).code()).isEqualTo("APPROVAL_METHOD_NOT_ALLOWED");
        assertThat(thrown(() -> flow.complete(12L, REF, "signed/s.pdf", TX, null)).status()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(engine, never()).approveWithSignedFile(any(), any(), any(), any(), any());
    }
}
