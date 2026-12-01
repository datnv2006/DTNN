package com.fis.logging.filter;

import com.fis.core.config.properties.BackendProperties;
import com.fis.core.constants.CoreHttpHeader;
import com.fis.core.constants.RequestLoggingConstants;
import com.fis.logging.config.properties.LoggingProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.zalando.logbook.autoconfigure.LogbookProperties;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm các khoá MDC mà log JSON theo chuẩn liên danh phụ thuộc vào.
 *
 * <p>Sai ở đây KHÔNG làm build đỏ và KHÔNG làm request lỗi — chỉ làm log thiếu field, hoặc tệ hơn là
 * traceId của request trước dính sang request sau. Cả hai đều chỉ phát hiện được khi đã lên môi
 * trường và đọc log, nên phải chặn bằng test.
 */
class LoggingFilterMdcTest {

    private final LoggingFilter filter = new LoggingFilter(
            new LoggingProperties(), new BackendProperties(), new LogbookProperties());

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    @DisplayName("Điền đủ khoá MDC cho log JSON, traceId trùng requestId")
    void bindsAllMdcKeys() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/category/api/ap-domain/search");
        request.addHeader("User-Agent", "curl/8.7.1");
        request.setRemoteAddr("10.15.24.72");

        Map<String, String> captured = runFilterAndCaptureMdc(request);

        assertThat(captured)
                .containsKeys(
                        RequestLoggingConstants.TRACE_ID,
                        RequestLoggingConstants.SPAN_ID,
                        RequestLoggingConstants.HTTP_METHOD,
                        RequestLoggingConstants.REQUEST_URI,
                        RequestLoggingConstants.CLIENT_IP,
                        RequestLoggingConstants.USER_AGENT)
                .containsEntry(RequestLoggingConstants.HTTP_METHOD, "POST")
                .containsEntry(RequestLoggingConstants.REQUEST_URI, "/category/api/ap-domain/search")
                .containsEntry(RequestLoggingConstants.USER_AGENT, "curl/8.7.1")
                .containsEntry(RequestLoggingConstants.CLIENT_IP, "10.15.24.72")
                // traceId phải là chính requestId — hệ log tập trung gộp theo traceId, lệch giá trị là
                // không nối được các dòng của cùng một request.
                .containsEntry(RequestLoggingConstants.TRACE_ID, captured.get(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE));
    }

    @Test
    @DisplayName("Giữ traceId của bên gọi, nhưng spanId luôn sinh mới")
    void keepsIncomingTraceIdButAlwaysNewSpanId() throws Exception {
        String incomingTraceId = "11111111-2222-3333-4444-555555555555";

        MockHttpServletRequest first = new MockHttpServletRequest("GET", "/api/a");
        first.addHeader(CoreHttpHeader.REQUEST_ID, incomingTraceId);
        MockHttpServletRequest second = new MockHttpServletRequest("GET", "/api/b");
        second.addHeader(CoreHttpHeader.REQUEST_ID, incomingTraceId);

        Map<String, String> hop1 = runFilterAndCaptureMdc(first);
        Map<String, String> hop2 = runFilterAndCaptureMdc(second);

        // traceId đi xuyên các chặng -> nối được cả chuỗi gọi
        assertThat(hop1).containsEntry(RequestLoggingConstants.TRACE_ID, incomingTraceId);
        assertThat(hop2).containsEntry(RequestLoggingConstants.TRACE_ID, incomingTraceId);

        // spanId phải khác nhau -> mới biết chặng nào chậm
        assertThat(hop1.get(RequestLoggingConstants.SPAN_ID))
                .isNotBlank()
                .isNotEqualTo(hop2.get(RequestLoggingConstants.SPAN_ID));
    }

    @Test
    @DisplayName("Lấy IP client từ X-Forwarded-For, không lấy IP của gateway")
    void resolvesClientIpFromForwardedHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/a");
        request.addHeader("X-Forwarded-For", "203.0.113.9, 10.15.24.72, 10.0.0.1");
        request.setRemoteAddr("10.15.24.72");

        Map<String, String> captured = runFilterAndCaptureMdc(request);

        assertThat(captured).containsEntry(RequestLoggingConstants.CLIENT_IP, "203.0.113.9");
    }

    @Test
    @DisplayName("Dọn sạch MDC sau khi request kết thúc")
    void clearsMdcAfterRequest() throws Exception {
        runFilterAndCaptureMdc(new MockHttpServletRequest("GET", "/api/a"));

        // Thread pool tái dùng thread: còn sót khoá nào là request sau mang traceId của request trước.
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    /**
     * Chụp MDC ngay TRONG chuỗi filter. Không chụp được sau khi trả về vì {@code LoggingFilter}
     * gọi {@code MDC.clear()} ở khối finally.
     */
    private Map<String, String> runFilterAndCaptureMdc(MockHttpServletRequest request) throws Exception {
        Map<String, String> captured = new HashMap<>();
        filter.doFilterInternal(request, new MockHttpServletResponse(),
                (req, res) -> {
                    Map<String, String> snapshot = MDC.getCopyOfContextMap();
                    if (snapshot != null) {
                        captured.putAll(snapshot);
                    }
                });
        return captured;
    }
}
