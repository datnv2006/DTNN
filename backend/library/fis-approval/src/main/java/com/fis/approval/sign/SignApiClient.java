package com.fis.approval.sign;

import com.fis.integration.model.IntegrationResult;
import com.fis.integration.service.IntegrationService;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

/**
 * Gọi API ký số PDF theo cấu hình <b>{@code ITG_ENDPOINT}</b> (mã {@code approval.sign.endpoint-code}, mặc định
 * {@value #DEFAULT_CODE}) qua {@code fis-integration} — URL, method, body (FreeMarker), trích kết quả (JsonPath), xác
 * thực, thử lại đều nằm ở dòng cấu hình đó. Đổi từ {@code fake-sign-service} sang API ký thật = sửa dòng
 * {@code ITG_ENDPOINT}, không deploy lại (hanx 08/10).
 *
 * <p>Biến {@code input} truyền sang template: {@code fileKey, username, signerName, position, anchorText, signOrder,
 * signRole, ownerTable, ownerId, displayCode}. {@code RESPONSE_EXTRACT} phải trích ra {@value #RESULT_KEY} = khoá object
 * ĐẦY ĐỦ của bản đã ký.</p>
 */
@Slf4j
@Component
public class SignApiClient {

    static final String DEFAULT_CODE = "SIGN_PDF";
    static final String RESULT_KEY = "signedFileKey";
    static final long CACHE_MS = 15_000;

    private final IntegrationService integrationService;
    private final NamedParameterJdbcTemplate jdbc;
    private final String endpointCode;
    private final AtomicReference<Cached> cached = new AtomicReference<>();

    private record Cached(long at, boolean configured) { }

    public SignApiClient(IntegrationService integrationService, NamedParameterJdbcTemplate jdbc,
                         @Value("${approval.sign.endpoint-code:" + DEFAULT_CODE + "}") String endpointCode) {
        this.integrationService = integrationService;
        this.jdbc = jdbc;
        this.endpointCode = endpointCode;
    }

    public String endpointCode() {
        return endpointCode;
    }

    /**
     * Có dòng {@code ITG_ENDPOINT} đang hoạt động ({@code ACTIVE=1}) cho mã ký số không. Kết quả nhớ {@value #CACHE_MS} ms
     * (không đập DB mỗi request). Lỗi đọc DB ⇒ coi là KHÔNG khả dụng + log, không ném 500; lỗi không được nhớ lâu hơn lần thử sau.
     */
    public boolean isConfigured() {
        long now = System.currentTimeMillis();
        Cached c = cached.get();
        if (c != null && now - c.at() < CACHE_MS) {
            return c.configured();
        }
        try {
            boolean configured = isConfiguredStrict();
            cached.set(new Cached(now, configured));
            return configured;
        } catch (DataAccessException e) {
            log.error("Không đọc được ITG_ENDPOINT {}: coi như ký phía máy chủ (REMOTE) không khả dụng: {}",
                    endpointCode, e.getMessage());
            return false;
        }
    }

    /**
     * Đọc thẳng DB, KHÔNG nhớ, lỗi DB thì ném. Dùng ở đường KÝ THẬT ({@code DocumentSignerRegistry}): lỗi đọc cấu hình
     * phải dừng việc ký chứ không được lặng lẽ rơi về bộ ký cục bộ.
     */
    public boolean isConfiguredStrict() {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM ITG_ENDPOINT WHERE CODE = :code AND ACTIVE = 1",
                Map.of("code", endpointCode), Integer.class);
        return n != null && n > 0;
    }

    /** @return khoá object ĐẦY ĐỦ của bản đã ký */
    public String sign(SignRequest request) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("fileKey", request.getObjectKey());
        input.put("username", request.getUsername());
        input.put("signerName", request.getSignerName() == null ? request.getUsername() : request.getSignerName());
        input.put("position", request.getPosition());
        input.put("anchorText", request.getAnchorText());
        input.put("signOrder", request.getSignOrder());
        input.put("signRole", request.getSignRole());
        input.put("ownerTable", request.getOwnerTable());
        input.put("ownerId", request.getOwnerId());
        input.put("displayCode", request.getDisplayCode());

        IntegrationResult result = integrationService.execute(endpointCode, input);
        if (result == null || !result.isSuccess()) {
            throw new IllegalStateException("Ký số qua ITG_ENDPOINT " + endpointCode + " lỗi: "
                    + (result == null ? "không có kết quả" : result.getErrorCode() + " - " + result.getErrorMessage()));
        }
        Object key = result.getData() == null ? null : result.getData().get(RESULT_KEY);
        if (key == null || key.toString().isBlank()) {
            throw new IllegalStateException("Ký số qua ITG_ENDPOINT " + endpointCode + " không trả " + RESULT_KEY
                    + " (kiểm RESPONSE_EXTRACT)");
        }
        log.info("Ký số qua {}: {} bước {} — {} -> {}", endpointCode, request.getDisplayCode(),
                request.getSignOrder(), request.getObjectKey(), key);
        return key.toString();
    }
}
