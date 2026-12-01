package com.fis.inventory.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.sim.SimSignContext;
import com.fis.approval.sim.SimSignException;
import com.fis.approval.sim.SimSignSaved;
import com.fis.approval.store.SignatureStore;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.repository.PreservationBookRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Sổ theo dõi bảo quản: chỉ sổ Chờ duyệt ký TRONG hệ thống mới ký SIM; sổ trình trước 17/10 bị chặn 409. */
class PreservationBookSimSignFlowTest {

    private static final String TX = "cda84e76-44e8-4030-84ea-f3673e40bb78";
    private static final String REF = "ref:v0123456789ab";

    private final PreservationBookRepository repo = mock(PreservationBookRepository.class);
    private final PreservationApprovalAdapter adapter = mock(PreservationApprovalAdapter.class);
    private final ApprovalEngine engine = mock(ApprovalEngine.class);
    private final SignatureStore store = mock(SignatureStore.class);
    private final PreservationBookSimSignFlow flow = new PreservationBookSimSignFlow(repo, adapter, engine, store);

    private PreservationBook book;
    private final ApprovalTarget target = ApprovalTarget.builder().ownerTable("PRESERVATION_BOOK").ownerId(5L)
            .fileKey("import/book.pdf").displayCode("SBQ-001").build();

    @BeforeEach
    void setUp() {
        book = PreservationBook.builder().bookId(5L).approvalStatus("ChoDuyet").signSubmitMode("INTERNAL")
                .currentFileKey("import/book.pdf").build();
        when(repo.findById(5L)).thenReturn(Optional.of(book));
        when(repo.findByIdForUpdate(5L)).thenReturn(Optional.of(book));
        when(adapter.target(book)).thenReturn(target);
    }

    private static SimSignException thrown(Runnable call) {
        try {
            call.run();
        } catch (SimSignException e) {
            return e;
        }
        throw new AssertionError("không ném SimSignException");
    }

    @Test
    void prepare_soChoDuyetInternal_traBuoc() {
        when(engine.currentStep(target)).thenReturn(new ApprovalEngine.Step("t1", "thuKho", "Thủ kho"));

        SimSignContext ctx = flow.prepare(5L);

        assertThat(ctx.sourceRef()).matches("PRESERVATION_BOOK:5:thuKho:v[0-9a-f]{12}");
        assertThat(ctx.stepName()).isEqualTo("Thủ kho");
    }

    @Test
    void prepare_soTrinhTruoc17_10KhongCoFileKy_409() {
        book.setCurrentFileKey(null);

        assertThat(thrown(() -> flow.prepare(5L)).status()).isEqualTo(HttpStatus.CONFLICT);
        verify(engine, never()).currentStep(any());
    }

    @Test
    void prepare_duyetBenNgoaiHoacDaDuyet_409() {
        book.setSignSubmitMode("EXTERNAL");
        assertThat(thrown(() -> flow.prepare(5L)).status()).isEqualTo(HttpStatus.CONFLICT);
        book.setSignSubmitMode("INTERNAL");
        book.setApprovalStatus("DaDuyet");
        assertThat(thrown(() -> flow.prepare(5L)).status()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void prepare_khongCoSo_404() {
        when(repo.findById(9L)).thenReturn(Optional.empty());

        assertThat(thrown(() -> flow.prepare(9L)).status()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void complete_diCungDuongPheDuyet_apDungKetQuaVaLuu() {
        ApprovalOutcome outcome = new ApprovalOutcome(ApprovalOutcome.State.PENDING, "import/sim.pdf", null, List.of(),
                "cảnh báo");
        when(engine.approveWithSignedFile(target, REF, "import/sim.pdf", TX, "S1")).thenReturn(outcome);
        book.setCurrentFileKey("import/sim.pdf");

        SimSignSaved saved = flow.complete(5L, REF, "import/sim.pdf", TX, "S1");

        assertThat(saved.trangThai()).isEqualTo("PENDING");
        assertThat(saved.canhBao()).isEqualTo("cảnh báo");
        verify(adapter).apply(book, outcome);
        verify(repo).save(book);
        assertThat(book.getUpdatedAt()).isNotNull();
    }

    @Test
    void complete_extRefDaCo_traBanDaLuu() {
        when(store.hasExtRef("PRESERVATION_BOOK", 5L, TX)).thenReturn(true);
        book.setApprovalStatus("DaDuyet");

        SimSignSaved saved = flow.complete(5L, REF, "import/second.pdf", TX, null);

        assertThat(saved.trangThai()).isEqualTo("APPROVED");
        assertThat(saved.fileKey()).isEqualTo("import/book.pdf");
        verify(engine, never()).approveWithSignedFile(any(), any(), any(), any(), any());
        verify(repo, never()).save(any());
    }
}
