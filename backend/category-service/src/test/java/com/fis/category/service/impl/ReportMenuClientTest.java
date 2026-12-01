package com.fis.category.service.impl;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** Gọi report-service thật qua HTTP (server nhúng của JDK): đọc vỏ ApiResponse, chuyển tiếp token, lỗi trả rỗng. */
class ReportMenuClientTest {

    private HttpServer server;

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
        if (server != null) {
            server.stop(0);
        }
    }

    private String startServer(int status, String json, AtomicReference<String> seenAuth) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(ReportMenuClient.MENU_ALL_PATH, exchange -> {
            seenAuth.set(exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION));
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add(HttpHeaders.CONTENT_TYPE, "application/json");
            exchange.sendResponseHeaders(status, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @Test
    @DisplayName("Đọc data trong vỏ ApiResponse và chuyển tiếp Authorization của request đang xử lý")
    void docCayVaChuyenTiepToken() throws IOException {
        AtomicReference<String> seenAuth = new AtomicReference<>();
        String json = """
                {"data":[{"type":"GROUP","code":"G1","name":"Nhóm","children":[{"type":"REPORT","code":"BC1","name":"BC 1"}]}],
                 "message":"OK","meta":null}
                """;
        String baseUrl = startServer(200, json, seenAuth);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer abc");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        List<ReportMenuClient.ReportNode> nodes =
                new ReportMenuClient(RestClient.builder(), baseUrl, Duration.ofSeconds(2)).fetchAll();

        assertThat(nodes).extracting(ReportMenuClient.ReportNode::code).containsExactly("G1");
        assertThat(nodes.get(0).children()).extracting(ReportMenuClient.ReportNode::code).containsExactly("BC1");
        assertThat(seenAuth.get()).isEqualTo("Bearer abc");
    }

    @Test
    @DisplayName("report-service trả 500 ⇒ cây rỗng, không ném lỗi")
    void loi500_traRong() throws IOException {
        String baseUrl = startServer(500, "{\"message\":\"boom\"}", new AtomicReference<>());

        assertThat(new ReportMenuClient(RestClient.builder(), baseUrl, Duration.ofSeconds(2)).fetchAll()).isEmpty();
    }

    @Test
    @DisplayName("report-service không chạy (từ chối kết nối) ⇒ cây rỗng")
    void khongKetNoiDuoc_traRong() throws IOException {
        // Lấy 1 cổng trống rồi đóng ngay để chắc chắn không có ai nghe.
        String baseUrl = startServer(200, "{}", new AtomicReference<>());
        server.stop(0);
        server = null;

        assertThat(new ReportMenuClient(RestClient.builder(), baseUrl, Duration.ofSeconds(1)).fetchAll()).isEmpty();
    }
}
