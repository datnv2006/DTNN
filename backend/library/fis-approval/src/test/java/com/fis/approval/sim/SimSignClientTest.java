package com.fis.approval.sim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Lời gọi sign-service: token người dùng, không follow redirect, 401/403/5xx → 502, giới hạn dung lượng. */
class SimSignClientTest {

    private static final String TX = "cda84e76-44e8-4030-84ea-f3673e40bb78";

    private HttpServer server;
    private SimSignClient client;
    private final AtomicReference<String> seenAuth = new AtomicReference<>();
    private final AtomicReference<String> seenPin = new AtomicReference<>();
    private final AtomicReference<String> seenBody = new AtomicReference<>();
    private final AtomicReference<String> seenContentType = new AtomicReference<>();
    private final AtomicInteger secretHits = new AtomicInteger();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/sign/transactions/" + TX, ex -> reply(ex, 200, "application/json",
                "{\"status\":\"COMPLETED\",\"sourceSystem\":\"DTNN\"}"));
        server.createContext("/sign/redir", ex -> {
            ex.getResponseHeaders().add("Location", "/sign/secret");
            reply(ex, 302, "text/plain", "moved");
        });
        server.createContext("/sign/secret", ex -> {
            secretHits.incrementAndGet();
            reply(ex, 200, "text/plain", "secret");
        });
        server.createContext("/sign/unauth", ex -> reply(ex, 401, "application/problem+json", "{\"detail\":\"token hết hạn\"}"));
        server.createContext("/sign/forbidden", ex -> reply(ex, 403, "application/problem+json", "{\"detail\":\"cấm\"}"));
        server.createContext("/sign/boom", ex -> reply(ex, 500, "text/plain", "NullPointerException at secret.Class"));
        server.createContext("/sign/missing", ex -> reply(ex, 404, "application/problem+json", "{\"detail\":\"khong co\"}"));
        server.createContext("/sign/conflict", ex -> reply(ex, 409, "application/problem+json",
                "{\"detail\":\"Văn bản đang có giao dịch chờ\",\"errorCode\":\"SIGN_ALREADY_PENDING\"}"));
        server.createContext("/sign/transactions/401", ex -> reply(ex, 401, "application/problem+json", "{}"));
        server.createContext("/sign/transactions/403", ex -> reply(ex, 403, "application/problem+json", "{}"));
        server.createContext("/sign/transactions/500", ex -> reply(ex, 500, "text/plain", "stacktrace"));
        server.createContext("/sign/transactions/404", ex -> reply(ex, 404, "application/problem+json", "{}"));
        server.createContext("/sign/transactions/409", ex -> reply(ex, 409, "application/problem+json",
                "{\"detail\":\"Văn bản đang có giao dịch chờ\"}"));
        server.createContext("/sign/big", ex -> reply(ex, 200, "application/pdf", "x".repeat(5000)));
        server.createContext("/sign/echo", ex -> {
            seenPin.set(ex.getRequestHeaders().getFirst("X-Sim-Pin"));
            seenContentType.set(ex.getRequestHeaders().getFirst("Content-Type"));
            seenBody.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            reply(ex, 201, "application/json", "{\"ok\":true}");
        });
        server.start();

        SimSignEndpoint endpoint = mock(SimSignEndpoint.class);
        when(endpoint.baseUrl()).thenReturn("http://127.0.0.1:" + server.getAddress().getPort() + "/sign");
        client = new SimSignClient(endpoint);
        login("Bearer user-token");
    }

    @AfterEach
    void stop() {
        server.stop(0);
        RequestContextHolder.resetRequestAttributes();
    }

    private void login(String authorization) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private void reply(HttpExchange ex, int status, String contentType, String body) throws IOException {
        seenAuth.set(ex.getRequestHeaders().getFirst("Authorization"));
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", contentType);
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }

    private static SimSignException failure(Runnable call) {
        try {
            call.run();
        } catch (SimSignException e) {
            return e;
        }
        throw new AssertionError("không ném SimSignException");
    }

    @Test
    void chuyenTiepDungTokenCuaNguoiDung_vaDocGiaoDich() {
        assertThat(client.getTransaction(TX).path("status").asText()).isEqualTo("COMPLETED");
        assertThat(seenAuth.get()).isEqualTo("Bearer user-token");
    }

    @Test
    void khongCoToken_401TaiCho_khongGoiMang() {
        login(null);
        seenAuth.set(null);

        SimSignException e = failure(() -> client.getTransaction(TX));

        assertThat(e.status()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(seenAuth.get()).isNull();
    }

    @Test
    void khongFollowRedirect_3xxThanh502() {
        SimSignClient.Upstream r = client.forward("GET", "/redir", Map.of(), null, 1024);

        assertThat(r.status()).isEqualTo(502);
        assertThat(secretHits.get()).isZero();
    }

    @Test
    void proxy_401_403_5xx_thanh502_giuBodyChoFeDocDetail() {
        assertThat(client.forward("GET", "/unauth", Map.of(), null, 1024).status()).isEqualTo(502);
        assertThat(new String(client.forward("GET", "/unauth", Map.of(), null, 1024).body(), StandardCharsets.UTF_8))
                .contains("token hết hạn");
        assertThat(client.forward("GET", "/forbidden", Map.of(), null, 1024).status()).isEqualTo(502);
        assertThat(client.forward("GET", "/boom", Map.of(), null, 1024).status()).isEqualTo(502);
    }

    @Test
    void proxy_4xxNghiepVu_giuNguyenMaVaBody() {
        SimSignClient.Upstream r = client.forward("GET", "/conflict", Map.of(), null, 4096);

        assertThat(r.status()).isEqualTo(409);
        assertThat(r.contentType()).isEqualTo("application/problem+json");
        assertThat(new String(r.body(), StandardCharsets.UTF_8)).contains("SIGN_ALREADY_PENDING");
        assertThat(client.forward("GET", "/missing", Map.of(), null, 4096).status()).isEqualTo(404);
    }

    @Test
    void proxy_postGuiBodyVaHeaderChoPhep() {
        SimSignClient.Upstream r = client.forward("POST", "/echo", Map.of("Content-Type", "multipart/form-data; boundary=zz",
                "X-Sim-Pin", "654321"), "--zz\r\nbody".getBytes(StandardCharsets.UTF_8), 4096);

        assertThat(r.status()).isEqualTo(201);
        assertThat(seenBody.get()).isEqualTo("--zz\r\nbody");
        assertThat(seenContentType.get()).isEqualTo("multipart/form-data; boundary=zz");
        assertThat(seenPin.get()).isEqualTo("654321");
    }

    @Test
    void getTransaction_401_403_5xx_thanh502_khongDeFeDangXuat() {
        for (String id : new String[] {"401", "403", "500"}) {
            SimSignException e = failure(() -> client.getTransaction(id));
            assertThat(e.status()).as("sign-service " + id).isEqualTo(HttpStatus.BAD_GATEWAY);
        }
    }

    @Test
    void getTransaction_404giuNguyen_409mangDetailCuaSignService() {
        assertThat(failure(() -> client.getTransaction("404")).status()).isEqualTo(HttpStatus.NOT_FOUND);

        SimSignException e = failure(() -> client.getTransaction("409"));
        assertThat(e.status()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(e.args()).containsExactly("Văn bản đang có giao dịch chờ");
    }

    @Test
    void vuotGioiHanDungLuong_502_vaKhongDocHet() {
        SimSignException e = failure(() -> client.forward("GET", "/big", Map.of(), null, 1000));

        assertThat(e.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(e.code()).isEqualTo("SIM_TOO_LARGE");
    }

    @Test
    void khongKetNoiDuoc_502() {
        server.stop(0);

        SimSignException e = failure(() -> client.forward("GET", "/transactions/x", Map.of(), null, 1024));

        assertThat(e.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(e.code()).isEqualTo("SIM_UNREACHABLE");
        assertThatThrownBy(() -> client.getTransaction(TX)).isInstanceOf(SimSignException.class);
    }
}
