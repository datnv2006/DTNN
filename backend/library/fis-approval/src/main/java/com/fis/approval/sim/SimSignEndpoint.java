package com.fis.approval.sim;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Cấu hình ký số SIM = MỘT dòng {@code ITG_ENDPOINT} (mã {@code approval.sim.endpoint-code}, mặc định {@code SIGN_SIM}):
 * {@code BASE_URL} = gốc API ký số, {@code HEADER_TEMPLATE} = JSON map header mở rộng, {@code ACTIVE=1} = bật luồng SIM.
 * Chuyển từ sign-service giả sang bên thứ 3 = sửa dòng này, không deploy lại (hanx 26/10).
 *
 * <p>{@code HEADER_TEMPLATE} chứa {@code ${pin}} (vd {@code {"X-Sim-Pin":"${pin}"}}) ⇒ {@link #pinOnWeb()}: người dùng gõ
 * PIN trên web và PIN đi sang sign-service qua header đó (chỉ bản giả hiểu). Để NULL (bên thứ 3): PIN nhập trên điện
 * thoại, web không bao giờ thấy PIN. Dòng cấu hình đọc lại sau tối đa {@value #CACHE_MS} ms.</p>
 */
@Slf4j
@Component
public class SimSignEndpoint {

    static final long CACHE_MS = 30_000;
    private static final String PIN_TOKEN = "${pin}";
    private static final Pattern HEADER_NAME = Pattern.compile("[A-Za-z0-9-]{1,60}");
    /** PIN web: 4-8 chữ số (khớp PIN SIM). */
    private static final Pattern PIN_VALUE = Pattern.compile("\\d{4,8}");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final TypeReference<Map<String, String>> STRING_MAP = new TypeReference<>() { };

    private final NamedParameterJdbcTemplate jdbc;
    private final String endpointCode;
    private final String sourceSystem;

    private final AtomicReference<Snapshot> cached = new AtomicReference<>();

    public SimSignEndpoint(NamedParameterJdbcTemplate jdbc,
                           @Value("${approval.sim.endpoint-code:SIGN_SIM}") String endpointCode,
                           @Value("${approval.sim.source-system:DTNN}") String sourceSystem) {
        this.jdbc = jdbc;
        this.endpointCode = endpointCode;
        this.sourceSystem = sourceSystem;
    }

    /** Dòng cấu hình đã đọc: {@code active=false} khi không có dòng hoặc {@code ACTIVE != 1}. */
    record Snapshot(long loadedAt, boolean active, String baseUrl, String headerTemplate) {
    }

    public String sourceSystem() {
        return sourceSystem;
    }

    /** Luồng ký SIM đang bật (có dòng {@code ITG_ENDPOINT} {@code ACTIVE=1} và có {@code BASE_URL}). */
    public boolean enabled() {
        Snapshot s = snapshot();
        return s.active() && s.baseUrl() != null && !s.baseUrl().isBlank();
    }

    /** Chặn đường Phê duyệt cũ (PIN/giả lập) khi ký SIM bật: 409, người dùng phải ký qua màn Ký số SIM. */
    public void requireLegacyApproveAllowed() {
        if (enabled()) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_ENABLED", "approval.sim.legacyBlocked");
        }
    }

    /** SIM tắt ⇒ 404: các API ký SIM coi như không tồn tại. */
    public void requireEnabled() {
        if (!enabled()) {
            throw new SimSignException(HttpStatus.NOT_FOUND, "SIM_DISABLED", "approval.sim.disabled");
        }
    }

    /** Gốc API ký số, không có dấu {@code /} cuối. Ném 404 khi SIM tắt. */
    public String baseUrl() {
        requireEnabled();
        String url = snapshot().baseUrl().trim();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** Người dùng gõ PIN trên web (bản giả sign-service): {@code HEADER_TEMPLATE} chứa {@code ${pin}}. */
    public boolean pinOnWeb() {
        String template = snapshot().headerTemplate();
        return enabled() && template != null && template.contains(PIN_TOKEN);
    }

    /**
     * Tạo giao dịch ký khi PIN nhập trên web: PIN bắt buộc, đúng 4-8 chữ số — thiếu/rỗng ⇒ 400 {@code SIM_PIN_REQUIRED}
     * (không chuyển gì sang sign-service: bản giả tự xác nhận giao dịch không PIN sau vài giây), sai dạng ⇒ 400
     * {@code SIM_PIN_INVALID}. Không {@link #pinOnWeb()} thì không kiểm gì (PIN nhập trên điện thoại).
     */
    public void requirePinIfOnWeb(String pin) {
        if (!pinOnWeb()) {
            return;
        }
        if (pin == null || pin.isBlank()) {
            throw new SimSignException(HttpStatus.BAD_REQUEST, "SIM_PIN_REQUIRED", "approval.sim.pinRequired");
        }
        if (!PIN_VALUE.matcher(pin).matches()) {
            throw invalidPin();
        }
    }

    private static SimSignException invalidPin() {
        return new SimSignException(HttpStatus.BAD_REQUEST, "SIM_PIN_INVALID", "approval.sim.invalidPin");
    }

    /**
     * Header mở rộng gửi kèm lời gọi tạo giao dịch. Giá trị chứa {@code ${pin}} chỉ được thêm khi có PIN hợp lệ;
     * không {@link #pinOnWeb()} thì không có header nào mang PIN (PIN từ FE bị bỏ).
     */
    public Map<String, String> extraHeaders(String pin) {
        String template = snapshot().headerTemplate();
        Map<String, String> out = new LinkedHashMap<>();
        if (template == null || template.isBlank()) {
            return out;
        }
        Map<String, String> raw;
        try {
            raw = JSON.readValue(template, STRING_MAP);
        } catch (Exception e) {
            log.error("HEADER_TEMPLATE của ITG_ENDPOINT {} không phải JSON map chuỗi: {}", endpointCode, e.getMessage());
            throw new SimSignException(HttpStatus.BAD_GATEWAY, "SIM_BAD_CONFIG",
                    "approval.sim.badConfig");
        }
        // PIN chỉ có nghĩa khi template khai ${pin}; không thì PIN từ FE bị bỏ, không kiểm gì.
        boolean hasPin = template.contains(PIN_TOKEN) && pin != null && !pin.isBlank();
        if (hasPin && !PIN_VALUE.matcher(pin).matches()) {
            throw invalidPin();
        }
        for (Map.Entry<String, String> e : raw.entrySet()) {
            String value = headerValue(e.getKey(), e.getValue(), hasPin ? pin : null);
            if (value != null) {
                out.put(e.getKey(), value);
            }
        }
        return out;
    }

    /** Giá trị header cuối cùng, hoặc null khi phải bỏ: tên sai, không giá trị, cần PIN mà chưa có, hoặc chứa CR/LF. */
    private static String headerValue(String name, String template, String pin) {
        if (!HEADER_NAME.matcher(name).matches() || template == null) {
            return null;
        }
        String value = template;
        if (value.contains(PIN_TOKEN)) {
            if (pin == null) {
                return null;
            }
            value = value.replace(PIN_TOKEN, pin);
        }
        return value.indexOf('\r') < 0 && value.indexOf('\n') < 0 ? value : null;
    }

    private Snapshot snapshot() {
        Snapshot s = cached.get();
        long now = System.currentTimeMillis();
        if (s != null && now - s.loadedAt() < CACHE_MS) {
            return s;
        }
        Snapshot fresh = load(now);
        if (fresh == null) {
            // Lỗi đọc DB: giữ bản đọc được gần nhất (SIM đang bật thì không tự "tắt" làm mở đường Phê duyệt cũ);
            // chưa có bản nào thì coi như tắt nhưng báo ERROR. Cả hai đều thử lại sau CACHE_MS, không đập DB mỗi request.
            fresh = s == null
                    ? new Snapshot(now, false, null, null)
                    : new Snapshot(now, s.active(), s.baseUrl(), s.headerTemplate());
            if (s == null) {
                log.error("Không đọc được ITG_ENDPOINT {} và chưa có bản đã đọc: coi như ký SIM TẮT", endpointCode);
            }
        }
        cached.set(fresh);
        return fresh;
    }

    /** Đọc dòng cấu hình; lỗi DB ⇒ {@code null} (người gọi quyết giữ bản cũ). */
    private Snapshot load(long now) {
        try {
            List<Snapshot> rows = jdbc.query(
                    "SELECT BASE_URL, HEADER_TEMPLATE, ACTIVE FROM ITG_ENDPOINT WHERE CODE = :code",
                    Map.of("code", endpointCode),
                    (rs, i) -> new Snapshot(now, rs.getInt("ACTIVE") == 1, rs.getString("BASE_URL"),
                            rs.getString("HEADER_TEMPLATE")));
            return rows.isEmpty() ? new Snapshot(now, false, null, null) : rows.get(0);
        } catch (DataAccessException e) {
            log.warn("Không đọc được ITG_ENDPOINT {}: {}", endpointCode, e.getMessage());
            return null;
        }
    }
}
