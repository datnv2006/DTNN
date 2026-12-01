package com.fis.bpm.client.interceptor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.lang.NonNull;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.IOException;

/**
 * Chuyển tiếp header {@code Authorization} của request đang xử lý sang lời gọi ra bpm-service,
 * để bpm nhận đúng danh tính NGƯỜI DÙNG chứ không phải danh tính máy.
 *
 * <p><b>Vì sao cần:</b> bpm-service tự xác thực JWT (nó phải biết "tôi" là ai cho các endpoint
 * kiểu {@code tasks/mine}, và nó gọi được trực tiếp từ trong mạng Docker nên không thể dựa vào
 * biên giới mạng). Trước đây {@code bpm.client.auth-mode=NONE} khiến lời gọi đi ra không có
 * header nào, bpm trả 401 "Full authentication is required" sau ~2ms.</p>
 *
 * <p><b>Khác {@code AuthMode.BEARER}</b> ({@code ClientCredentialsBearerAuthInterceptor}): chế độ
 * đó lấy token máy-với-máy qua client-credentials, bpm sẽ thấy service chứ không thấy người dùng
 * cuối — không dùng được cho các endpoint lọc theo người dùng.</p>
 *
 * <p><b>KHÔNG ĐỔI TÊN LỚP THÀNH CHỨA "Bearer" HAY "BasicAuth".</b>
 * {@code BpmClientUtils.isAuthHeaderSetter()} nhận diện interceptor auth bằng heuristic trên tên
 * lớp viết thường (chứa {@code "bearer"} hoặc {@code "basicauth"}), và
 * {@code BpmRestClientConfig.applyAuth()} chạy SAU {@code applyCustomInterceptors()} rồi gọi
 * {@code removeAuthIfPresent()}. Đặt tên chứa hai chuỗi đó thì interceptor này bị gỡ khỏi chuỗi
 * một cách IM LẶNG — cấu hình trông vẫn đúng mà token vẫn không được truyền đi.</p>
 *
 * <p>Chỉ đặt header khi nó CHƯA có, giống {@link ClientBasicAuthInterceptor}, để không đè lên
 * Authorization do thành phần khác chủ động gắn.</p>
 *
 * <p>Khai báo qua cấu hình, không cần sửa code:</p>
 * <pre>
 * bpm:
 *   client:
 *     auth-mode: NONE
 *     interceptors:
 *       - com.fis.bpm.client.interceptor.ClientTokenRelayInterceptor
 * </pre>
 */
@Slf4j
public class ClientTokenRelayInterceptor implements ClientHttpRequestInterceptor {

    @Override
    @NonNull
    public ClientHttpResponse intercept(@NonNull HttpRequest request,
                                        @NonNull byte[] body,
                                        @NonNull ClientHttpRequestExecution execution) throws IOException {
        HttpHeaders headers = request.getHeaders();
        if (!headers.containsKey(HttpHeaders.AUTHORIZATION)) {
            String authorization = currentAuthorizationHeader();
            if (StringUtils.hasText(authorization)) {
                headers.set(HttpHeaders.AUTHORIZATION, authorization);
            } else {
                // Không có request context: luồng @Async/@Scheduled, hoặc gọi lúc khởi động.
                // Giữ nguyên hành vi cũ (không header) thay vì ném lỗi — bpm sẽ trả 401 và
                // dòng log này là manh mối để lần ra.
                log.debug("Khong tim thay Authorization cua request hien tai, goi bpm khong kem token. uri={}",
                        request.getURI());
            }
        }
        return execution.execute(request, body);
    }

    /** Header Authorization của request servlet đang xử lý, hoặc {@code null} nếu ngoài request. */
    private static String currentAuthorizationHeader() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            return servletAttributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
        }
        return null;
    }
}
