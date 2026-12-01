package com.fis.approval.sim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.approval.model.ApprovalTarget;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** ĐT §7.4 do BE dựng: PDF lấy từ hồ sơ (không từ FE), luật PIN/Idempotency-Key, quyền, chuyển nguyên phản hồi. */
class SimSignTransactionsTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String TEMPLATE_ID = "2cbf858c-6f0e-4b8e-9d5a-3b8f1f0d2a11";
    private static final String KEY = "0b0b2f5e-6d8c-4d3e-8d0e-1f3b2a9c7e10";

    private HttpServer server;
    private final AtomicInteger hits = new AtomicInteger();
    private final AtomicReference<byte[]> seenBody = new AtomicReference<>();
    private final AtomicReference<com.sun.net.httpserver.Headers> seenHeaders = new AtomicReference<>();
    private volatile int replyStatus = 201;
    private volatile String replyBody = "{\"transactionId\":\"cda84e76-44e8-4030-84ea-f3673e40bb78\",\"status\":\"WAITING_CONFIRM\"}";
    private volatile String replyType = "application/json";

    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final SimSignFiles files = mock(SimSignFiles.class);
    private final SimSignFlow flow = mock(SimSignFlow.class);
    private byte[] storedPdf;
    private SimSignContext ctx;
    private SimSignTransactions transactions;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/sign/transactions", ex -> {
            hits.incrementAndGet();
            seenHeaders.set(ex.getRequestHeaders());
            seenBody.set(ex.getRequestBody().readAllBytes());
            reply(ex);
        });
        server.start();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer user-token");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        storedPdf = ("%PDF-1.7\n% noi dung DUOC LUU trong he thong é\n%%EOF\n").getBytes(StandardCharsets.ISO_8859_1);
        ApprovalTarget target = ApprovalTarget.builder().ownerTable("DOC_HEADER").ownerId(12L).fileKey("f/current.pdf")
                .displayCode("BB/2026/001").displayName("Biên bản kiểm nghiệm").build();
        ctx = new SimSignContext(target, "KEEPER", "Thu kho");
        when(flow.prepare(12L)).thenReturn(ctx);
        when(files.read("f/current.pdf")).thenReturn(storedPdf);
        configure(1, "{\"X-Sim-Pin\":\"${pin}\"}");
    }

    @AfterEach
    void stop() {
        server.stop(0);
        RequestContextHolder.resetRequestAttributes();
    }

    @SuppressWarnings("unchecked")
    private void configure(int active, String headerTemplate) {
        when(jdbc.query(anyString(), anyMap(), any(RowMapper.class))).thenAnswer(inv -> {
            ResultSet rs = mock(ResultSet.class);
            when(rs.getInt("ACTIVE")).thenReturn(active);
            when(rs.getString("BASE_URL")).thenReturn("http://127.0.0.1:" + server.getAddress().getPort() + "/sign");
            when(rs.getString("HEADER_TEMPLATE")).thenReturn(headerTemplate);
            return List.of(((RowMapper<Object>) inv.getArgument(2)).mapRow(rs, 0));
        });
        SimSignEndpoint endpoint = new SimSignEndpoint(jdbc, "SIGN_SIM", "DTNN");
        transactions = new SimSignTransactions(endpoint, new SimSignClient(endpoint), files);
    }

    private void reply(HttpExchange ex) throws IOException {
        byte[] bytes = replyBody.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", replyType);
        ex.sendResponseHeaders(replyStatus, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }

    private static SimSignCreateRequest body() {
        return new SimSignCreateRequest(2, List.of(360d, 60d, 560d, 116d), TEMPLATE_ID, null);
    }

    private static SimSignException failure(Runnable call) {
        try {
            call.run();
        } catch (SimSignException e) {
            return e;
        }
        throw new AssertionError("không ném SimSignException");
    }

    private String sentBody() {
        return new String(seenBody.get(), StandardCharsets.ISO_8859_1);
    }

    private JsonNode sentRequestJson() throws IOException {
        Matcher m = Pattern.compile("name=\"request\"\r\nContent-Type: application/json\r\n\r\n(.*?)\r\n--",
                Pattern.DOTALL).matcher(new String(seenBody.get(), StandardCharsets.UTF_8));
        assertThat(m.find()).isTrue();
        return JSON.readTree(m.group(1));
    }

    @Test
    void create_guiPdfCuaHeThong_khongPhaiCuaFe_vaDungHopDong7_4() throws IOException {
        SimSignCreateRequest feBody = new SimSignCreateRequest(2, List.of(360d, 60d, 560d, 116d), TEMPLATE_ID,
                "../hack<script>.pdf");

        SimSignClient.Upstream res = transactions.create(flow, 12L, feBody, KEY, "1234");

        assertThat(res.status()).isEqualTo(201);
        assertThat(sentBody()).contains(new String(storedPdf, StandardCharsets.ISO_8859_1));
        JsonNode req = sentRequestJson();
        assertThat(req.path("provider").asText()).isEqualTo("VGCA_SIM");
        assertThat(req.path("sourceSystem").asText()).isEqualTo("DTNN");
        assertThat(req.path("sourceRef").asText()).isEqualTo(ctx.sourceRef());
        assertThat(req.path("description").asText()).isEqualTo("Ký Biên bản kiểm nghiệm BB/2026/001");
        assertThat(req.path("documents")).hasSize(1);
        JsonNode doc = req.path("documents").path(0);
        assertThat(doc.path("fileName").asText()).isEqualTo("BB-2026-001.pdf");
        assertThat(doc.path("appearance").path("visible").asBoolean()).isTrue();
        assertThat(doc.path("appearance").path("page").asInt()).isEqualTo(2);
        assertThat(doc.path("appearance").path("rect")).hasSize(4);
        assertThat(doc.path("appearance").path("rect").path(0).asDouble()).isEqualTo(360d);
        assertThat(doc.path("appearance").path("templateId").asText()).isEqualTo(TEMPLATE_ID);
        assertThat(sentBody()).contains("name=\"files\"; filename=\"BB-2026-001.pdf\"").doesNotContain("hack");
    }

    @Test
    void create_chuyenIdempotencyKey_tokenNguoiDung_vaContentTypeMultipart() {
        transactions.create(flow, 12L, body(), KEY, "1234");

        assertThat(seenHeaders.get().getFirst("Idempotency-Key")).isEqualTo(KEY);
        assertThat(seenHeaders.get().getFirst("Authorization")).isEqualTo("Bearer user-token");
        assertThat(seenHeaders.get().getFirst("Content-Type")).startsWith("multipart/form-data; boundary=");
        assertThat(seenHeaders.get().getFirst("X-Sim-Pin")).isEqualTo("1234");
    }

    @Test
    void create_traNguyenStatusVaBodyCuaSignService_ke_ca_loiNghiepVu() {
        replyStatus = 200;
        assertThat(transactions.create(flow, 12L, body(), KEY, "1234").status()).isEqualTo(200);

        replyStatus = 400;
        replyType = "application/problem+json";
        replyBody = "{\"errorCode\":\"SIGN_INVALID_APPEARANCE\",\"detail\":\"Bạn chưa chọn chữ ký số\"}";
        SimSignClient.Upstream res = transactions.create(flow, 12L, body(), KEY, "1234");

        assertThat(res.status()).isEqualTo(400);
        assertThat(res.contentType()).isEqualTo("application/problem+json");
        assertThat(new String(res.body(), StandardCharsets.UTF_8)).contains("SIGN_INVALID_APPEARANCE");
    }

    @Test
    void create_signService401_thanh502_khongDeFeDangXuat() {
        replyStatus = 401;

        assertThat(transactions.create(flow, 12L, body(), KEY, "1234").status()).isEqualTo(502);
    }

    @Test
    void pin_pinOnWebBat_thieuHoacRong_400_khongGoiSignService() {
        for (String pin : new String[] {null, "", "  "}) {
            SimSignException e = failure(() -> transactions.create(flow, 12L, body(), KEY, pin));
            assertThat(e.status()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.code()).isEqualTo("SIM_PIN_REQUIRED");
        }
        assertThat(hits.get()).isZero();
    }

    @Test
    void pin_pinOnWebBat_saiDang_400_vaDungDu4Den8ChuSo() {
        for (String pin : new String[] {"123", "123456789", "12a4", "1234\r\nX: y"}) {
            assertThat(failure(() -> transactions.create(flow, 12L, body(), KEY, pin)).code())
                    .as(pin).isEqualTo("SIM_PIN_INVALID");
        }
        assertThat(hits.get()).isZero();
        transactions.create(flow, 12L, body(), KEY, "12345678");
        assertThat(hits.get()).isEqualTo(1);
    }

    @Test
    void pin_pinOnWebTat_boPinCuaFe_khongChuyenTiep_vaKhongBatBuoc() {
        configure(1, null);

        transactions.create(flow, 12L, body(), KEY, "9999");
        transactions.create(flow, 12L, body(), KEY, null);

        assertThat(hits.get()).isEqualTo(2);
        assertThat(seenHeaders.get().getFirst("X-Sim-Pin")).isNull();
        assertThat(sentBody()).doesNotContain("9999");
    }

    @Test
    void quyen_saiNguoiKyHoacHinhThucKhongChoPhep_khongDocFileKhongGoiMang() {
        doThrow(new SimSignException(HttpStatus.FORBIDDEN, "SIM_NOT_ASSIGNEE", "k")).when(flow).prepare(12L);
        assertThat(failure(() -> transactions.create(flow, 12L, body(), KEY, "1234")).status())
                .isEqualTo(HttpStatus.FORBIDDEN);

        doThrow(new SimSignException(HttpStatus.CONFLICT, "METHOD_NOT_ALLOWED", "k")).when(flow).prepare(12L);
        assertThat(failure(() -> transactions.create(flow, 12L, body(), KEY, "1234")).status())
                .isEqualTo(HttpStatus.CONFLICT);

        verifyNoInteractions(files);
        assertThat(hits.get()).isZero();
    }

    @Test
    void simTat_404_khongKiemQuyenKhongGoiMang() {
        configure(0, null);

        assertThat(failure(() -> transactions.create(flow, 12L, body(), KEY, "1234")).status())
                .isEqualTo(HttpStatus.NOT_FOUND);
        verifyNoInteractions(flow, files);
    }

    @Test
    void idempotencyKey_thieuHoacSaiDinhDang_400() {
        String tooLong = "a".repeat(101);
        for (String key : new String[] {null, "", "short", "has space in key", "bad/key/with/slash", tooLong}) {
            SimSignException e = failure(() -> transactions.create(flow, 12L, body(), key, "1234"));
            assertThat(e.status()).as(String.valueOf(key)).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.code()).isEqualTo("SIM_BAD_IDEMPOTENCY_KEY");
        }
        assertThat(hits.get()).isZero();
    }

    @Test
    void khungChuKy_sai_400_khongGoiMang() {
        List<SimSignCreateRequest> bad = List.of(
                new SimSignCreateRequest(0, List.of(1d, 2d, 3d, 4d), TEMPLATE_ID, null),
                new SimSignCreateRequest(null, List.of(1d, 2d, 3d, 4d), TEMPLATE_ID, null),
                new SimSignCreateRequest(1, List.of(1d, 2d, 3d), TEMPLATE_ID, null),
                new SimSignCreateRequest(1, null, TEMPLATE_ID, null),
                new SimSignCreateRequest(1, List.of(1d, 2d, Double.NaN, 4d), TEMPLATE_ID, null),
                new SimSignCreateRequest(1, List.of(1d, 2d, Double.POSITIVE_INFINITY, 4d), TEMPLATE_ID, null),
                new SimSignCreateRequest(1, java.util.Arrays.asList(1d, null, 3d, 4d), TEMPLATE_ID, null),
                new SimSignCreateRequest(1, List.of(1d, 2d, 3d, 4d), "not-a-uuid", null),
                new SimSignCreateRequest(1, List.of(1d, 2d, 3d, 4d), null, null));
        for (SimSignCreateRequest r : bad) {
            assertThat(failure(() -> transactions.create(flow, 12L, r, KEY, "1234")).code())
                    .as(r.toString()).isEqualTo("SIM_BAD_APPEARANCE");
        }
        assertThat(failure(() -> transactions.create(flow, 12L, null, KEY, "1234")).code()).isEqualTo("SIM_BAD_APPEARANCE");
        assertThat(hits.get()).isZero();
    }

    @Test
    void hoSoKhongCoFileHoacKhongPhaiPdf_409_khongGoiMang() {
        when(files.read("f/current.pdf")).thenReturn("<html></html>".getBytes(StandardCharsets.UTF_8));

        assertThat(failure(() -> transactions.create(flow, 12L, body(), KEY, "1234")).code()).isEqualTo("SIM_NOT_PDF");
        assertThat(hits.get()).isZero();
    }
}
