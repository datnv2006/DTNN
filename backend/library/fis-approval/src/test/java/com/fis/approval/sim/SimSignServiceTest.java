package com.fis.approval.sim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.store.SignatureStore;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;

/** ĐT §8.1 cấp tài liệu và §8.2 lưu bản đã ký — đúng thứ tự (a)-(e), lỗi đúng mã. */
class SimSignServiceTest {

    private static final String TX = "cda84e76-44e8-4030-84ea-f3673e40bb78";
    private static String SOURCE_REF;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final SimSignEndpoint endpoint = mock(SimSignEndpoint.class);
    private final SimSignClient client = mock(SimSignClient.class);
    private final SimSignFiles files = mock(SimSignFiles.class);
    private final SignatureStore store = mock(SignatureStore.class);
    private final SimSignFlow flow = mock(SimSignFlow.class);
    private final SimSignService service = new SimSignService(endpoint, client, files, store);

    private byte[] sourcePdf;
    private ApprovalTarget target;

    @BeforeEach
    void setUp() throws IOException {
        when(endpoint.sourceSystem()).thenReturn("DTNN");
        when(flow.ownerTable()).thenReturn("DOC_HEADER");
        sourcePdf = pdf("Thu kho");
        target = target("BB/2026/001", "f/current.pdf");
        SOURCE_REF = SimSignContext.sourceRefOf(target, "KEEPER");
        when(flow.prepare(12L)).thenReturn(new SimSignContext(target, "KEEPER", "Thu kho"));
        // file hệ thống đang giữ: bản ký phải nối tiếp đúng các byte này (R-H1)
        when(files.read("f/current.pdf")).thenReturn(sourcePdf);
    }

    private static ApprovalTarget target(String code, String fileKey) {
        return ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(12L).fileKey(fileKey).displayCode(code)
                .displayName("Biên bản kiểm nghiệm").build();
    }

    private static byte[] pdf(String text) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(PDType1Font.HELVETICA, 12);
                cs.newLineAtOffset(100, 300);
                cs.showText(text);
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] signed(byte[] pdf) {
        return SignedPdfs.sign(pdf);
    }

    private static com.fasterxml.jackson.databind.JsonNode tx(String status, String sourceSystem, String sourceRef,
                                                              String docCode) throws IOException {
        return JSON.readTree("{\"transactionId\":\"" + TX + "\",\"status\":\"" + status + "\",\"sourceSystem\":\""
                + sourceSystem + "\",\"sourceRef\":\"" + sourceRef + "\",\"certSerial\":\"SERIAL-1\","
                + "\"documents\":[{\"docCode\":\"" + docCode + "\"}]}");
    }

    private static SimSignException thrown(Runnable call) {
        try {
            call.run();
        } catch (SimSignException e) {
            return e;
        }
        throw new AssertionError("không ném SimSignException");
    }

    // ------------------------------------------------------------------ §8.1

    @Test
    void document_dungHopDongTrangThai8_1() {
        when(files.read("f/current.pdf")).thenReturn(sourcePdf);

        SimSignDocument d = service.document(flow, 12L);

        assertThat(d.tenFile()).isEqualTo("BB-2026-001.pdf");
        assertThat(Base64.getDecoder().decode(d.pdfBase64())).isEqualTo(sourcePdf);
        assertThat(d.sourceSystem()).isEqualTo("DTNN");
        assertThat(d.sourceRef()).isEqualTo(SOURCE_REF);
        assertThat(d.lyDo()).isEqualTo("Ký Thu kho");
        assertThat(d.moTa()).isEqualTo("Ký Biên bản kiểm nghiệm BB/2026/001");
        assertThat(d.kyNoiTiep()).isFalse();
        assertThat(d.viTri().trang()).isEqualTo(1);
        assertThat(d.viTri().x2() - d.viTri().x1()).isEqualTo(200);
        assertThat(d.viTri().y2() - d.viTri().y1()).isEqualTo(56);
        assertThat(d.viTri().y2()).isEqualTo(296);
    }

    @Test
    void document_sourceRefGanPhienBanFile_vaDoiKhiFileDoi() {
        when(files.read(anyString())).thenReturn(sourcePdf);

        String ref = service.document(flow, 12L).sourceRef();

        assertThat(ref).matches("DOC_HEADER:12:KEEPER:v[0-9a-f]{12}").hasSizeLessThanOrEqualTo(200);
        when(flow.prepare(12L)).thenReturn(new SimSignContext(target("BB/2026/001", "f/other.pdf"), "KEEPER", "Thu kho"));
        assertThat(service.document(flow, 12L).sourceRef()).startsWith("DOC_HEADER:12:KEEPER:v").isNotEqualTo(ref);
    }

    @Test
    void sourceRef_stepKeyRatDai_catVeToiDa200KyTu_giuNguyenDuoiPhienBan() {
        String ref = SimSignContext.sourceRefOf(target("BB/1", "f/a.pdf"), "S".repeat(500));

        assertThat(ref).hasSize(200).matches(".*:v[0-9a-f]{12}");
    }

    @Test
    void document_daCoChuKy_kyNoiTiepTrue() {
        when(files.read("f/current.pdf")).thenReturn(signed(sourcePdf));

        assertThat(service.document(flow, 12L).kyNoiTiep()).isTrue();
    }

    @Test
    void document_tenTepDaDauVaKhongQua84KyTu_khongChuaTenNguoi() {
        ApprovalTarget longCode = target("Số: BB/NK/" + "Đ".repeat(200), "f/current.pdf");
        when(flow.prepare(12L)).thenReturn(new SimSignContext(longCode, "KEEPER", "Thu kho"));
        when(files.read("f/current.pdf")).thenReturn(sourcePdf);

        String name = service.document(flow, 12L).tenFile();

        assertThat(name).hasSizeLessThanOrEqualTo(84).endsWith(".pdf").matches("[A-Za-z0-9._-]+");
    }

    @Test
    void document_khongCoFile_409() {
        when(flow.prepare(12L)).thenReturn(new SimSignContext(target("BB/1", null), "KEEPER", "Thu kho"));

        SimSignException e = thrown(() -> service.document(flow, 12L));

        assertThat(e.status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(e.code()).isEqualTo("SIM_NO_FILE");
    }

    @Test
    void document_khongPhaiPdf_409() {
        when(files.read("f/current.pdf")).thenReturn("<html></html>".getBytes(StandardCharsets.UTF_8));

        assertThat(thrown(() -> service.document(flow, 12L)).code()).isEqualTo("SIM_NOT_PDF");
    }

    @Test
    void document_saiNguoiKy403_chuyenNguyenTuFlow() {
        when(flow.prepare(12L)).thenThrow(new SimSignException(HttpStatus.FORBIDDEN, "SIM_NOT_ASSIGNEE", "k"));

        assertThat(thrown(() -> service.document(flow, 12L)).status()).isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(files);
    }

    @Test
    void document_simTat_404_khongDocGi() {
        doThrow(new SimSignException(HttpStatus.NOT_FOUND, "SIM_DISABLED", "k")).when(endpoint).requireEnabled();

        assertThat(thrown(() -> service.document(flow, 12L)).status()).isEqualTo(HttpStatus.NOT_FOUND);
        verifyNoInteractions(flow, files);
    }

    // ------------------------------------------------------------------ §8.2

    @Test
    void save_completedDung_ghiObjectMoiRoiHoanThanhBuocTheoDungThuTu() throws IOException {
        byte[] signedPdf = signed(sourcePdf);
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "DTNN", SOURCE_REF, "DTN-V246-01"));
        when(client.downloadSigned(TX, "DTN-V246-01")).thenReturn(signedPdf);
        when(files.writeNew("DOC_HEADER", 12L, signedPdf)).thenReturn("import/sim-signed/new.pdf");
        SimSignSaved done = new SimSignSaved(TX, "APPROVED", null, "import/sim-signed/new.pdf");
        when(flow.complete(12L, SOURCE_REF, "import/sim-signed/new.pdf", TX, "SERIAL-1")).thenReturn(done);

        SimSignSaved result = service.save(flow, 12L, TX);

        assertThat(result).isSameAs(done);
        InOrder order = inOrder(store, flow, client, files);
        order.verify(store).ownersOfExtRef(TX);
        order.verify(flow).prepare(12L);
        order.verify(client).getTransaction(TX);
        order.verify(client).downloadSigned(TX, "DTN-V246-01");
        order.verify(files).writeNew("DOC_HEADER", 12L, signedPdf);
        order.verify(flow).complete(12L, SOURCE_REF, "import/sim-signed/new.pdf", TX, "SERIAL-1");
        verify(files, never()).deleteQuietly(anyString());
    }

    @Test
    void save_sourceRefLech_409_khongTaiKhongGhi() throws IOException {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "DTNN", SimSignContext.sourceRefOf(target("BB/9", "f/current.pdf").toBuilder().ownerId(99L).build(), "KEEPER"), "DTN-1"));

        SimSignException e = thrown(() -> service.save(flow, 12L, TX));

        assertThat(e.status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(e.code()).isEqualTo("SIM_SOURCE_MISMATCH");
        verify(client, never()).downloadSigned(anyString(), anyString());
        verifyNoInteractions(files);
        verify(flow, never()).complete(any(), any(), any(), any(), any());
    }

    @Test
    void save_buocKhacCuaCungVanBan_409() throws IOException {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "DTNN", SimSignContext.sourceRefOf(target, "CHIEF"), "DTN-1"));

        assertThat(thrown(() -> service.save(flow, 12L, TX)).code()).isEqualTo("SIM_SOURCE_MISMATCH");
    }

    @Test
    void save_phanHeLech_409() throws IOException {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "QUAN_LY_TAI_SAN", SOURCE_REF, "DTN-1"));

        assertThat(thrown(() -> service.save(flow, 12L, TX)).code()).isEqualTo("SIM_SOURCE_MISMATCH");
    }

    @Test
    void save_trangThaiKhacCompleted_409() throws IOException {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        for (String status : new String[] {"WAITING_CONFIRM", "PREPARED", "SIGNATURE_RECEIVED", "FAILED", "EXPIRED", "CANCELLED"}) {
            when(client.getTransaction(TX)).thenReturn(tx(status, "DTNN", SOURCE_REF, "DTN-1"));

            SimSignException e = thrown(() -> service.save(flow, 12L, TX));

            assertThat(e.status()).as(status).isEqualTo(HttpStatus.CONFLICT);
            assertThat(e.code()).as(status).isEqualTo("SIM_NOT_COMPLETED");
        }
        verify(client, never()).downloadSigned(anyString(), anyString());
    }

    @Test
    void save_signServiceTraLoi401_thanh502_vaKhongGhiGi() {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenThrow(new SimSignException(HttpStatus.BAD_GATEWAY, "SIM_AUTH_FAILED", "k"));

        SimSignException e = thrown(() -> service.save(flow, 12L, TX));

        assertThat(e.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
        verifyNoInteractions(files);
        verify(flow, never()).complete(any(), any(), any(), any(), any());
    }

    @Test
    void save_extRefDaLuuChoCungVanBan_traKetQuaCu_khongGoiMang() {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of(new SignatureStore.ExtRefOwner("DOC_HEADER", 12L)));
        SimSignSaved prior = new SimSignSaved(TX, "PENDING", null, "f/x.pdf");
        when(flow.current(12L, TX)).thenReturn(prior);
        when(store.extRefSignedBy(eq("DOC_HEADER"), eq(12L), eq(TX), any())).thenReturn(true);

        assertThat(service.save(flow, 12L, TX)).isSameAs(prior);
        verifyNoInteractions(client, files);
        verify(flow, never()).prepare(any());
        verify(flow, never()).complete(any(), any(), any(), any(), any());
    }

    @Test
    void save_extRefDaLuu_nguoiGoiKhongPhaiNguoiKy_403ChungChung_khongTraKetQua() {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of(new SignatureStore.ExtRefOwner("DOC_HEADER", 12L)));
        when(flow.current(12L, TX)).thenReturn(new SimSignSaved(TX, "PENDING", null, "f/x.pdf"));
        when(store.extRefSignedBy(eq("DOC_HEADER"), eq(12L), eq(TX), any())).thenReturn(false);

        SimSignException e = thrown(() -> service.save(flow, 12L, TX));

        assertThat(e.status()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(e.code()).isEqualTo("SIM_NOT_ASSIGNEE");
        assertThat(e.messageKey()).isEqualTo("approval.sim.notAssignee");
        assertThat(e.args()).isEmpty();
        verifyNoInteractions(client, files);
    }

    @Test
    void save_extRefDaLuu_khongXemDuocVanBan_404TuFlow_khongLoKetQua() {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of(new SignatureStore.ExtRefOwner("DOC_HEADER", 12L)));
        when(flow.current(12L, TX)).thenThrow(new SimSignException(HttpStatus.NOT_FOUND, "NOT_FOUND", "k"));

        assertThat(thrown(() -> service.save(flow, 12L, TX)).status()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(store, never()).extRefSignedBy(any(), any(), any(), any());
    }

    @Test
    void save_extRefDaLuuChoVanBanKhac_409() {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of(new SignatureStore.ExtRefOwner("DOC_HEADER", 77L)));

        SimSignException e = thrown(() -> service.save(flow, 12L, TX));

        assertThat(e.status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(e.code()).isEqualTo("SIM_TRANSACTION_USED");
        verifyNoInteractions(client, files);
    }

    @Test
    void save_extRefCuaBangKhacCungId_van409() {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of(new SignatureStore.ExtRefOwner("REPORT_INSTANCE", 12L)));

        assertThat(thrown(() -> service.save(flow, 12L, TX)).code()).isEqualTo("SIM_TRANSACTION_USED");
    }

    @Test
    void save_giaoDichHoanTatQuaLau_409_khongTaiKhongGhi() throws IOException {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        String old = java.time.Instant.now().minus(java.time.Duration.ofHours(3)).toString();
        when(client.getTransaction(TX)).thenReturn(JSON.readTree("{\"status\":\"COMPLETED\",\"sourceSystem\":\"DTNN\","
                + "\"sourceRef\":\"" + SOURCE_REF + "\",\"finishedAt\":\"" + old + "\",\"documents\":[{\"docCode\":\"DTN-1\"}]}"));

        assertThat(thrown(() -> service.save(flow, 12L, TX)).code()).isEqualTo("SIM_TRANSACTION_STALE");
        verify(client, never()).downloadSigned(anyString(), anyString());
        verifyNoInteractions(files);
    }

    @Test
    void save_giaoDichVuaHoanTat_vanDuocChapNhan() throws IOException {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        String recent = java.time.Instant.now().minusSeconds(20).toString();
        byte[] signedPdf = signed(sourcePdf);
        when(client.getTransaction(TX)).thenReturn(JSON.readTree("{\"status\":\"COMPLETED\",\"sourceSystem\":\"DTNN\","
                + "\"sourceRef\":\"" + SOURCE_REF + "\",\"finishedAt\":\"" + recent + "\",\"documents\":[{\"docCode\":\"DTN-1\"}]}"));
        when(client.downloadSigned(TX, "DTN-1")).thenReturn(signedPdf);
        when(files.writeNew(eq("DOC_HEADER"), eq(12L), any())).thenReturn("k/new.pdf");
        when(flow.complete(12L, SOURCE_REF, "k/new.pdf", TX, null)).thenReturn(new SimSignSaved(TX, "PENDING", null, "k/new.pdf"));

        assertThat(service.save(flow, 12L, TX).trangThai()).isEqualTo("PENDING");
    }

    @Test
    void save_tepTaiVeKhongCoChuKy_409_khongGhi() throws IOException {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "DTNN", SOURCE_REF, "DTN-1"));
        when(client.downloadSigned(TX, "DTN-1")).thenReturn(sourcePdf);

        assertThat(thrown(() -> service.save(flow, 12L, TX)).code()).isEqualTo("SIM_NOT_SIGNED");
        verifyNoInteractions(files);
    }

    @Test
    void save_tepTaiVeCoChuKyNhungBiNoiThemSauKhiKy_409_khongGhi() throws IOException {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "DTNN", SOURCE_REF, "DTN-1"));
        when(client.downloadSigned(TX, "DTN-1")).thenReturn(SignedPdfs.appendAfterSignature(signed(sourcePdf)));

        assertThat(thrown(() -> service.save(flow, 12L, TX)).code()).isEqualTo("SIM_NOT_SIGNED");
        verifyNoInteractions(files);
    }

    @Test
    void save_tepTaiVeChiCoChuByteRangeTrongChuThich_409() throws IOException {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "DTNN", SOURCE_REF, "DTN-1"));
        byte[] fake = (new String(sourcePdf, StandardCharsets.ISO_8859_1) + "\n%/ByteRange [0 10 20 30]\n")
                .getBytes(StandardCharsets.ISO_8859_1);
        when(client.downloadSigned(TX, "DTN-1")).thenReturn(fake);

        assertThat(thrown(() -> service.save(flow, 12L, TX)).code()).isEqualTo("SIM_NOT_SIGNED");
        verifyNoInteractions(files);
    }

    @Test
    void save_tepTaiVeKyNoiTiepHaiLan_chapNhan() throws IOException {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "DTNN", SOURCE_REF, "DTN-1"));
        byte[] twice = signed(signed(sourcePdf));
        when(client.downloadSigned(TX, "DTN-1")).thenReturn(twice);
        when(files.writeNew("DOC_HEADER", 12L, twice)).thenReturn("k/new.pdf");
        when(flow.complete(12L, SOURCE_REF, "k/new.pdf", TX, "SERIAL-1"))
                .thenReturn(new SimSignSaved(TX, "PENDING", null, "k/new.pdf"));

        assertThat(service.save(flow, 12L, TX).trangThai()).isEqualTo("PENDING");
    }

    @Test
    void save_banKyKhongBatDauBangFileHeThong_409DocumentMismatch_khongGhi() throws IOException {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "DTNN", SOURCE_REF, "DTN-1"));
        // PDF khác hẳn (do người dùng đẩy văn bản khác lên ký) nhưng có chữ ký hợp lệ về cấu trúc
        when(client.downloadSigned(TX, "DTN-1")).thenReturn(signed(pdf("Van ban khac hoan toan")));

        SimSignException e = thrown(() -> service.save(flow, 12L, TX));

        assertThat(e.status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(e.code()).isEqualTo("SIM_DOCUMENT_MISMATCH");
        assertThat(e.messageKey()).isEqualTo("approval.sim.documentMismatch");
        verify(files, never()).writeNew(anyString(), any(), any());
        verify(flow, never()).complete(any(), any(), any(), any(), any());
    }

    @Test
    void save_banKyChiLaChinFileHeThongKhongCoPhanNoiThem_409DocumentMismatch() throws IOException {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "DTNN", SOURCE_REF, "DTN-1"));
        // file hệ thống đang là bản đã ký; sign-service trả lại đúng nó (không ký thêm) ⇒ không phải bản mới
        byte[] current = signed(sourcePdf);
        when(files.read("f/current.pdf")).thenReturn(current);
        when(client.downloadSigned(TX, "DTN-1")).thenReturn(current);

        assertThat(thrown(() -> service.save(flow, 12L, TX)).code()).isEqualTo("SIM_DOCUMENT_MISMATCH");
    }

    @Test
    void save_kyNoiTiepTrenBanDaKyCuaHeThong_chapNhan() throws IOException {
        byte[] current = signed(sourcePdf);
        byte[] second = signed(current);
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "DTNN", SOURCE_REF, "DTN-1"));
        when(files.read("f/current.pdf")).thenReturn(current);
        when(client.downloadSigned(TX, "DTN-1")).thenReturn(second);
        when(files.writeNew("DOC_HEADER", 12L, second)).thenReturn("k/new.pdf");
        when(flow.complete(12L, SOURCE_REF, "k/new.pdf", TX, "SERIAL-1"))
                .thenReturn(new SimSignSaved(TX, "PENDING", null, "k/new.pdf"));

        assertThat(service.save(flow, 12L, TX).fileKey()).isEqualTo("k/new.pdf");
        assertThat(second).startsWith(current);
    }

    @Test
    void save_tepTaiVeKhongPhaiPdf_409() throws IOException {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "DTNN", SOURCE_REF, "DTN-1"));
        when(client.downloadSigned(TX, "DTN-1")).thenReturn("<html>/ByteRange</html>".getBytes(StandardCharsets.UTF_8));

        assertThat(thrown(() -> service.save(flow, 12L, TX)).code()).isEqualTo("SIM_NOT_SIGNED");
    }

    @Test
    void save_maGiaoDichSaiDinhDang_400_khongGoiGi() {
        for (String bad : new String[] {null, "", "../../admin", TX + "/x", "not-a-uuid"}) {
            SimSignException e = thrown(() -> service.save(flow, 12L, bad));
            assertThat(e.status()).as(String.valueOf(bad)).isEqualTo(HttpStatus.BAD_REQUEST);
        }
        verifyNoInteractions(client, files, store);
    }

    @Test
    void save_docCodeLa_409_khongGoiTai() throws IOException {
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "DTNN", SOURCE_REF, "../x"));

        assertThat(thrown(() -> service.save(flow, 12L, TX)).code()).isEqualTo("SIM_BAD_DOCUMENT");
        verify(client, never()).downloadSigned(anyString(), anyString());
    }

    @Test
    void save_hoanThanhBuocLoi_donObjectMoCoi_vaNemLaiLoi() throws IOException {
        byte[] signedPdf = signed(sourcePdf);
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "DTNN", SOURCE_REF, "DTN-1"));
        when(client.downloadSigned(TX, "DTN-1")).thenReturn(signedPdf);
        when(files.writeNew(eq("DOC_HEADER"), eq(12L), any())).thenReturn("k/new.pdf");
        when(flow.complete(12L, SOURCE_REF, "k/new.pdf", TX, "SERIAL-1")).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> service.save(flow, 12L, TX)).isInstanceOf(IllegalStateException.class);
        verify(files).deleteQuietly("k/new.pdf");
    }

    @Test
    void save_haiRequestDongThoi_requestSauNhanBanDaLuu_fileCuaNoBiDon() throws IOException {
        byte[] signedPdf = signed(sourcePdf);
        when(store.ownersOfExtRef(TX)).thenReturn(List.of());
        when(client.getTransaction(TX)).thenReturn(tx("COMPLETED", "DTNN", SOURCE_REF, "DTN-1"));
        when(client.downloadSigned(TX, "DTN-1")).thenReturn(signedPdf);
        when(files.writeNew(eq("DOC_HEADER"), eq(12L), any())).thenReturn("k/second.pdf");
        // sau khi khoá dòng, flow thấy EXT_REF của request trước ⇒ trả bản trước với file của request trước
        when(flow.complete(12L, SOURCE_REF, "k/second.pdf", TX, "SERIAL-1"))
                .thenReturn(new SimSignSaved(TX, "APPROVED", null, "k/first.pdf"));

        SimSignSaved result = service.save(flow, 12L, TX);

        assertThat(result.fileKey()).isEqualTo("k/first.pdf");
        verify(files).deleteQuietly("k/second.pdf");
    }
}
