package com.fis.core.config.http;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/** Server trả 503/429: client dùng chung chỉ được gọi ĐÚNG 1 lần (gửi lại là việc của tầng trên). */
class HttpClientNoStatusRetryTest {

    private HttpServer server;
    private final AtomicInteger hits = new AtomicInteger();
    private volatile int status = 503;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            hits.incrementAndGet();
            ex.getRequestBody().readAllBytes();
            ex.getResponseHeaders().add("Retry-After", "1");
            ex.sendResponseHeaders(status, -1);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/sms";
    }

    @Test
    void post_503_chi_goi_mot_lan() throws Exception {
        try (CloseableHttpClient c = HttpClients.custom().setRetryStrategy(HttpClientConfig.NO_STATUS_RETRY).build()) {
            HttpPost post = new HttpPost(url());
            post.setEntity(new StringEntity("{\"to\":\"0912349999\"}"));
            int code = c.execute(post, r -> {
                EntityUtils.consume(r.getEntity());
                return r.getCode();
            });
            assertThat(code).isEqualTo(503);
        }
        assertThat(hits.get()).isEqualTo(1);
    }

    @Test
    void get_429_chi_goi_mot_lan() throws Exception {
        status = 429;
        try (CloseableHttpClient c = HttpClients.custom().setRetryStrategy(HttpClientConfig.NO_STATUS_RETRY).build()) {
            c.execute(new HttpGet(url()), r -> r.getCode());
        }
        assertThat(hits.get()).isEqualTo(1);
    }

    @Test
    void doi_chung_mac_dinh_httpclient_goi_hai_lan() throws Exception {
        // Ghim hành vi gây ra lỗi: bỏ setRetryStrategy là quay lại gọi 2 lần.
        try (CloseableHttpClient c = HttpClients.custom().build()) {
            HttpPost post = new HttpPost(url());
            post.setEntity(new StringEntity("{}"));
            c.execute(post, r -> r.getCode());
        }
        assertThat(hits.get()).isEqualTo(2);
    }
}
