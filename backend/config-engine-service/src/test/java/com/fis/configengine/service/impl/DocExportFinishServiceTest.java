package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocFinishCheckDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.Goods;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.GoodsRepository;
import com.fis.configengine.repository.StockPostingRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Spy;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Checklist xuất hàng 2.2 — Kết thúc xuất hàng đối chiếu SL giao trên QĐ Chi cục với SL thực xuất trên PXK Đã duyệt, theo
 * mặt hàng + ĐVT (quyet-dinh-xuat-giao-nhiem-vu.md §5.3, §6.3).
 */
@ExtendWith(MockitoExtension.class)
class DocExportFinishServiceTest {
    @Spy private TestExecConfig exec = new TestExecConfig();

    @Mock private DocAttrRepository docAttrRepository;
    @Mock private DocAttrService docAttrService;
    @Mock private GoodsRepository goodsRepository;
    @Mock private DocWorkflowSupport workflow;
    @Mock private DocExecutionStatusService executionStatus;
    @Mock private MessageHelper messageHelper;
    @Mock private DocReplacementResolver replacement;
    @Mock private DocHeaderRepository docHeaderRepository;
    @Mock private StockPostingRepository stockRepository;

    @InjectMocks private DocExportFinishService service;

    private final DocHeader qd = header(100L, "QDXH", AppConstants.ApprovalStatus.APPROVED, AppConstants.Direction.EXPORT);

    @BeforeEach
    void setUp() {
        exec.set("export-goods-grid-keys", "GOODS");
        exec.set("export-issue-doc-types", "PXK");
        exec.set("export-serial-doc-types", "");
        lenient().when(executionStatus.appliesTo("QDXH")).thenReturn(true);
        lenient().when(goodsRepository.findAllById(any())).thenReturn(List.of(goods(1L, "Gạo tẻ"), goods(2L, "Muối iốt")));
        lenient().when(messageHelper.getMessage(anyString(), any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private static DocHeader header(Long id, String code, String approval, String direction) {
        DocHeader h = new DocHeader();
        h.setDocHeaderId(id);
        h.setDocTypeCode(code);
        h.setApprovalStatus(approval);
        h.setDirection(direction);
        return h;
    }

    private static Goods goods(Long id, String name) {
        Goods g = new Goods();
        g.setGoodsId(id);
        g.setGoodsName(name);
        return g;
    }

    private static Map<String, String> line(String goodsId, String uom, String qtyCol, String qty) {
        return Map.of("GOODS_ID", goodsId, "UOM", uom, qtyCol, qty);
    }

    @SafeVarargs
    private void assigned(Map<String, String>... rows) {
        when(workflow.getGridAttrs(100L)).thenReturn(Map.of("GOODS", List.of(rows)));
    }

    private void children(Long parentId, DocHeader... docs) {
        when(replacement.decisionChildren(parentId)).thenReturn(List.of(docs));
    }

    @SafeVarargs
    private DocHeader pxk(Long id, String approval, Map<String, String>... rows) {
        DocHeader h = header(id, "PXK", approval, AppConstants.Direction.EXPORT);
        lenient().when(workflow.getGridAttrs(id)).thenReturn(Map.of("GOODS", List.of(rows)));
        return h;
    }

    private DocHeader serialDoc(Long id, String approval, String voucherNo, String goodsId, int serials) {
        DocHeader h = header(id, "XHTT", approval, AppConstants.Direction.EXPORT);
        h.setVoucherNo(voucherNo);
        lenient().when(docAttrRepository.findByDocHeaderIdAndFieldKey(id, "GOODS_ID"))
                .thenReturn(goodsId == null ? null : DocAttr.builder().docHeaderId(id).fieldKey("GOODS_ID").value(goodsId).build());
        lenient().when(stockRepository.serialGridValues(id))
                .thenReturn(java.util.stream.IntStream.range(0, serials).mapToObj(i -> "SN-" + id + "-" + i).toList());
        return h;
    }

    @Test
    void vatTu_soDaXuatLaSoSerialDaDuyet_khongLaySlThucXuat() {
        // quyet-dinh-xuat-giao-nhiem-vu.md §6.3 + xuat-hang-theo-serial.md BR9: Vật tư lấy số serial Đã duyệt
        exec.set("export-serial-doc-types", "XHTT");
        assigned(line("1", "Bộ", "DOC_QTY", "5"));
        DocHeader voucher = pxk(201L, "DaDuyet", line("1", "Bộ", "ACTUAL_QTY", "5"));
        voucher.setDocNo("PXK-VT-1");
        children(100L, voucher);
        List<DocHeader> serialDocs = List.of(serialDoc(301L, "DaDuyet", "PXK-VT-1", "1", 3),
                serialDoc(302L, "ChoDuyet", "PXK-VT-1", "1", 2));
        when(docHeaderRepository.findByDocTypeCodeInAndVoucherNoAndStatus(any(), org.mockito.ArgumentMatchers.eq("PXK-VT-1"),
                org.mockito.ArgumentMatchers.eq(1))).thenReturn(serialDocs);

        List<DocFinishCheckDto.Line> lines = service.check(qd).getShortfalls();

        // 3 serial Đã duyệt (bản Chờ duyệt không tính) — SL thực xuất 5 trên phiếu không được cộng
        assertThat(lines).hasSize(1);
        assertThat(lines.get(0).getImported()).isEqualByComparingTo("3");
        assertThat(lines.get(0).getMissing()).isEqualByComparingTo("2");
    }

    @Test
    void vatTuChuaCoChungTuSerial_theoLuatTonKho_tinh0() {
        exec.set("export-serial-doc-types", "XHTT");
        assigned(line("1", "Bộ", "DOC_QTY", "5"), line("2", "kg", "DOC_QTY", "10"));
        DocHeader voucher = pxk(201L, "DaDuyet", line("1", "Bộ", "ACTUAL_QTY", "5"), line("2", "kg", "ACTUAL_QTY", "10"));
        voucher.setDocNo("PXK-VT-2");
        children(100L, voucher);
        when(docHeaderRepository.findByDocTypeCodeInAndVoucherNoAndStatus(any(), any(), any())).thenReturn(List.of());
        when(stockRepository.serialTracked(any(), org.mockito.ArgumentMatchers.eq(1L))).thenReturn(true);

        List<DocFinishCheckDto.Line> lines = service.check(qd).getShortfalls();

        // Mặt hàng 1 quản lý theo serial mà chưa có serial Đã duyệt ⇒ 0; mặt hàng 2 (rời) vẫn lấy SL thực xuất
        assertThat(lines).hasSize(1);
        assertThat(lines.get(0).getGoodsId()).isEqualTo(1L);
        assertThat(lines.get(0).getImported()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void khoaSerialRong_giuNguyenSlThucXuat() {
        assigned(line("1", "Bộ", "DOC_QTY", "5"));
        children(100L, pxk(201L, "DaDuyet", line("1", "Bộ", "ACTUAL_QTY", "5")));

        assertThat(service.check(qd).getShortfalls()).isEmpty();
        verifyNoInteractions(stockRepository, docHeaderRepository);
    }

    @Test
    void khop_theoTungMatHang_khongCoDongLech() {
        assigned(line("1", "kg", "DOC_QTY", "1000"), line("2", "bao", "DOC_QTY", "50"));
        children(100L, pxk(201L, "DaDuyet", line("1", "kg", "ACTUAL_QTY", "600"), line("2", "bao", "ACTUAL_QTY", "50")),
                pxk(202L, "DaDuyet", line("1", "kg", "ACTUAL_QTY", "400")));

        assertThat(service.check(qd).getShortfalls()).isEmpty();
    }

    @Test
    void dvtKhacHoaThuong_vanGhepCungDong_hienDvtCuaQd() {
        assigned(line("1", "KG", "DOC_QTY", "30"));
        children(100L, pxk(201L, "DaDuyet", line("1", "kg ", "ACTUAL_QTY", "20")),
                pxk(202L, "DaDuyet", line("1", "Kg", "ACTUAL_QTY", "10")));

        assertThat(service.check(qd).getShortfalls()).isEmpty();

        children(100L, pxk(201L, "DaDuyet", line("1", "kg", "ACTUAL_QTY", "25")));
        List<DocFinishCheckDto.Line> lines = service.check(qd).getShortfalls();
        assertThat(lines).hasSize(1);
        assertThat(lines.get(0).getUom()).isEqualTo("KG");
        assertThat(lines.get(0).getMissing()).isEqualByComparingTo("5");
    }

    @Test
    void lech_thieuVaThua_tachTheoDvt_khongCongGopKhacDvt() {
        assigned(line("1", "kg", "DOC_QTY", "1000"), line("2", "bao", "DOC_QTY", "50"));
        children(100L, pxk(201L, "DaDuyet", line("1", "kg", "ACTUAL_QTY", "800"), line("2", "bao", "ACTUAL_QTY", "50"),
                line("1", "bao", "ACTUAL_QTY", "10")));

        List<DocFinishCheckDto.Line> lines = service.check(qd).getShortfalls();

        assertThat(lines).hasSize(2);
        DocFinishCheckDto.Line short1 = lines.get(0);
        assertThat(short1.getGoodsName()).isEqualTo("Gạo tẻ");
        assertThat(short1.getUom()).isEqualTo("kg");
        assertThat(short1.getQuota()).isEqualByComparingTo("1000");
        assertThat(short1.getImported()).isEqualByComparingTo("800");
        assertThat(short1.getMissing()).isEqualByComparingTo("200");
        DocFinishCheckDto.Line extra = lines.get(1);
        assertThat(extra.getUom()).isEqualTo("bao");
        assertThat(extra.getQuota()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(extra.getMissing()).isEqualByComparingTo("-10");
    }

    @Test
    void chiTinhPhieuXuatKhoDaDuyet_boQuaDuThaoVaPhieuHaoHut() {
        assigned(line("1", "kg", "DOC_QTY", "1000"));
        DocHeader draft = pxk(201L, "DuThao", line("1", "kg", "ACTUAL_QTY", "1000"));
        DocHeader loss = header(202L, "PHH", "DaDuyet", AppConstants.Direction.EXPORT);
        children(100L, draft, loss);

        List<DocFinishCheckDto.Line> lines = service.check(qd).getShortfalls();

        assertThat(lines).hasSize(1);
        assertThat(lines.get(0).getImported()).isEqualByComparingTo(BigDecimal.ZERO);
        verify(workflow, never()).getGridAttrs(202L);
    }

    @Test
    void qdKhongKhaiHangGiao_hoacQdNhap_khongDoiChieu() {
        when(workflow.getGridAttrs(100L)).thenReturn(Map.of());
        assertThat(service.check(qd).getShortfalls()).isEmpty();

        DocHeader importQd = header(300L, "QDNH", "DaDuyet", AppConstants.Direction.IMPORT);
        assertThat(service.check(importQd).getShortfalls()).isEmpty();
        service.requireReasonIfDifferent(importQd, null);
        verifyNoInteractions(docAttrService);
    }

    @Test
    void ketThuc_lechMaThieuLyDo_chan_coLyDo_ghiVaoQd() {
        assigned(line("1", "kg", "DOC_QTY", "1000"));
        children(100L, pxk(201L, "DaDuyet", line("1", "kg", "ACTUAL_QTY", "900")));

        assertThatThrownBy(() -> service.requireReasonIfDifferent(qd, "  "))
                .isInstanceOf(ValidationException.class)
                .hasMessage("businessMinutes.execution.finish.exportDiffReasonRequired");
        verify(docAttrService, never()).upsertAttrs(anyLong(), any());

        service.requireReasonIfDifferent(qd, "  Hao hụt khi vận chuyển  ");
        verify(docAttrService).upsertAttrs(100L, Map.of(DocExportFinishService.DIFF_REASON_ATTR, "Hao hụt khi vận chuyển"));
    }

    @Test
    void ketThuc_khop_boQuaLyDo_khongGhi() {
        assigned(line("1", "kg", "DOC_QTY", "1000"));
        children(100L, pxk(201L, "DaDuyet", line("1", "kg", "ACTUAL_QTY", "1000")));

        service.requireReasonIfDifferent(qd, null);

        verify(docAttrService, never()).upsertAttrs(anyLong(), any());
    }
}
