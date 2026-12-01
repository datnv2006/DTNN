package com.fis.configengine.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.servlet.http.HttpServletRequest;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.multipart.support.StandardServletMultipartResolver;

/** Multipart của proxy phải tới controller còn nguyên: DispatcherServlet không được coi nó là multipart. */
class SimSignRawBodyFilterTest {

    private final SimSignRawBodyFilter filter = new SimSignRawBodyFilter();
    private static final String MULTIPART = "multipart/form-data; boundary=zz";

    private HttpServletRequest run(MockHttpServletRequest request) throws Exception {
        AtomicReference<HttpServletRequest> seen = new AtomicReference<>();
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain(new jakarta.servlet.http.HttpServlet() {
            @Override
            protected void service(HttpServletRequest req, jakarta.servlet.http.HttpServletResponse res) {
                seen.set(req);
            }
        }));
        return seen.get();
    }

    private static MockHttpServletRequest proxyPost(String uri, String contentType) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", uri);
        request.setRequestURI(uri);
        request.setContentType(contentType);
        return request;
    }

    @Test
    void multipartCuaProxy_bonGiauKieu_controllerLayDuocKieuThat() throws Exception {
        MockHttpServletRequest original = proxyPost("/api/sim-sign/proxy/transactions", MULTIPART);

        HttpServletRequest seen = run(original);

        assertThat(seen.getContentType()).isEqualTo("application/octet-stream");
        assertThat(seen.getHeader("Content-Type")).isEqualTo("application/octet-stream");
        assertThat(java.util.Collections.list(seen.getHeaders("content-type"))).containsExactly("application/octet-stream");
        assertThat(seen.getAttribute(SimSignRawBodyFilter.REAL_CONTENT_TYPE)).isEqualTo(MULTIPART);
        assertThat(new StandardServletMultipartResolver().isMultipart(seen)).isFalse();
    }

    @Test
    void duongKhacHoacKhongPhaiMultipart_khongDong() throws Exception {
        MockHttpServletRequest other = proxyPost("/api/business-minutes/1/sim-sign/save", MULTIPART);
        assertThat(run(other)).isSameAs(other);

        MockHttpServletRequest json = proxyPost("/api/sim-sign/proxy/transactions", "application/json");
        assertThat(run(json)).isSameAs(json);
        assertThat(json.getAttribute(SimSignRawBodyFilter.REAL_CONTENT_TYPE)).isNull();

        MockHttpServletRequest noType = proxyPost("/api/sim-sign/proxy/signer-profile/me", null);
        assertThat(run(noType)).isSameAs(noType);
    }
}
