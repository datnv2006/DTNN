package com.fis.notify.service.impl;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.util.StringUtils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.auth.oauth2.ServiceAccountCredentials;

import jakarta.validation.ValidationException;

/**
 * Luật nhập liệu của {@code NTF_CLIENT_APP}, tách khỏi service để đọc/kiểm thử riêng. Mọi lỗi ném
 * {@link ValidationException} với message tiếng Việt (→ HTTP 400) thay vì để Oracle ném lỗi ràng buộc thô.
 *
 * <p>Cố ý KHÔNG đưa nội dung credential vào message lỗi: lỗi phân tích JSON của Jackson trích đoạn
 * nguồn, mà nguồn ở đây là khoá bí mật.
 *
 * @since 2026-10-13
 */
final class NtfClientAppInputRules {

    static final String CHANNEL_WEB = "WEB";
    static final String CHANNEL_MOBILE = "MOBILE";
    static final int MAX_BASE_URL = 500;
    /** File service account thật ~2.4KB; chặn trên để không ai nhồi rác vào CLOB. */
    static final int MAX_CREDENTIAL_CHARS = 20_000;

    private static final Pattern APP_CODE = Pattern.compile("^[A-Z0-9_]{2,50}$");
    private static final Pattern MODULE_CODE = Pattern.compile("^[A-Z0-9_]{1,50}$");
    private static final Pattern SCHEME = Pattern.compile("^[a-z][a-z0-9+.-]*$");
    private static final Set<String> FORBIDDEN_SCHEMES = Set.of("http", "https", "javascript", "data", "file",
            "vbscript", "blob", "intent");
    private static final ObjectMapper JSON = new ObjectMapper();

    private NtfClientAppInputRules() {
    }

    /** Kết quả kiểm credential: project Firebase và nội dung JSON gốc (CHƯA mã hoá). */
    record Credential(String projectId, String json) {
    }

    static String appCode(String raw) {
        String v = raw == null ? null : raw.trim();
        if (v == null || !APP_CODE.matcher(v).matches()) {
            throw new ValidationException("Mã ứng dụng (appCode) chỉ gồm chữ HOA, số, dấu gạch dưới, dài 2-50 ký tự");
        }
        return v;
    }

    static String appName(String raw) {
        String v = raw == null ? null : raw.trim();
        if (!StringUtils.hasText(v)) {
            throw new ValidationException("Tên ứng dụng là bắt buộc");
        }
        if (v.length() > 200) {
            throw new ValidationException("Tên ứng dụng dài tối đa 200 ký tự");
        }
        return v;
    }

    static String channel(String raw) {
        String v = raw == null ? null : raw.trim().toUpperCase(Locale.ROOT);
        if (!CHANNEL_WEB.equals(v) && !CHANNEL_MOBILE.equals(v)) {
            throw new ValidationException("Kênh phải là WEB hoặc MOBILE");
        }
        return v;
    }

    static List<String> moduleCodes(List<String> raw) {
        Set<String> out = new LinkedHashSet<>();
        if (raw != null) {
            for (String m : raw) {
                if (!StringUtils.hasText(m)) {
                    continue;
                }
                String v = m.trim().toUpperCase(Locale.ROOT);
                if (!MODULE_CODE.matcher(v).matches()) {
                    throw new ValidationException("Mã phân hệ '" + clip(v) + "' không hợp lệ (chữ HOA, số, gạch dưới, tối đa 50 ký tự)");
                }
                out.add(v);
            }
        }
        if (out.isEmpty()) {
            throw new ValidationException("Phải chọn ít nhất một phân hệ");
        }
        return new ArrayList<>(out);
    }

    static Integer status(Integer raw) {
        if (raw != null && raw != 0 && raw != 1) {
            throw new ValidationException("Trạng thái phải là 1 (đang dùng) hoặc 0 (ngừng)");
        }
        return raw;
    }

    /** @return base URL đã chuẩn hoá; {@code null} nếu WEB để trống */
    static String baseUrl(String channel, String raw) {
        String v = raw == null ? null : raw.trim();
        if (!StringUtils.hasText(v)) {
            if (CHANNEL_MOBILE.equals(channel)) {
                throw new ValidationException("Kênh MOBILE bắt buộc khai Base URL dạng <scheme>:// (vd dtnn://)");
            }
            return null;
        }
        if (v.length() > MAX_BASE_URL) {
            throw new ValidationException("Base URL dài tối đa " + MAX_BASE_URL + " ký tự");
        }
        return CHANNEL_WEB.equals(channel) ? webBaseUrl(v) : mobileBaseUrl(v);
    }

    private static String webBaseUrl(String v) {
        String bad = "Base URL kênh WEB phải dạng http(s)://host[:port][/path], không có query/fragment, "
                + "không kết thúc bằng '/'";
        if (v.endsWith("/") || !(v.regionMatches(true, 0, "http://", 0, 7) || v.regionMatches(true, 0, "https://", 0, 8))) {
            throw new ValidationException(bad);
        }
        try {
            URI u = new URI(v);
            if (u.getHost() == null || u.getUserInfo() != null || u.getRawQuery() != null
                    || u.getRawFragment() != null || v.indexOf('\\') >= 0) {
                throw new ValidationException(bad);
            }
        } catch (URISyntaxException ex) {
            throw new ValidationException(bad);
        }
        return v;
    }

    private static String mobileBaseUrl(String v) {
        String bad = "Base URL kênh MOBILE phải dạng <scheme>:// (có thể kèm tiền tố đường dẫn, không kết thúc bằng '/')";
        int idx = v.indexOf("://");
        if (idx <= 0) {
            throw new ValidationException(bad);
        }
        String scheme = v.substring(0, idx).toLowerCase(Locale.ROOT);
        if (!SCHEME.matcher(scheme).matches()) {
            throw new ValidationException(bad);
        }
        if (FORBIDDEN_SCHEMES.contains(scheme)) {
            throw new ValidationException("Base URL: scheme '" + scheme + "' không được dùng cho deep link app di động");
        }
        String rest = v.substring(idx + 3);
        boolean badRest = rest.chars().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c)
                || c == '\\' || c == '?' || c == '#')
                || (!rest.isEmpty() && (rest.startsWith("/") || rest.endsWith("/")));
        if (badRest) {
            throw new ValidationException(bad);
        }
        return scheme + "://" + rest;
    }

    /**
     * Kiểm file JSON service account: đúng {@code type=service_account} và có {@code project_id},
     * {@code client_email}, {@code private_key}; rồi dựng thử {@link ServiceAccountCredentials} (cùng
     * đường code lúc gửi) để khoá hỏng bị bắt NGAY lúc lưu, không đợi tới lúc có thông báo thật.
     */
    static Credential credential(String json) {
        if (json.length() > MAX_CREDENTIAL_CHARS) {
            throw new ValidationException("File credential quá lớn (tối đa " + MAX_CREDENTIAL_CHARS + " ký tự)");
        }
        JsonNode n;
        try {
            n = JSON.readTree(json);
        } catch (JsonProcessingException ex) {
            throw new ValidationException("Credential không phải JSON hợp lệ");
        }
        if (n == null || !n.isObject() || !"service_account".equals(n.path("type").asText(null))) {
            throw new ValidationException("Credential phải là file service account Firebase (type = service_account)");
        }
        for (String f : List.of("project_id", "client_email", "private_key")) {
            if (!StringUtils.hasText(n.path(f).asText(null))) {
                throw new ValidationException("Credential thiếu trường '" + f + "'");
            }
        }
        String projectId = n.path("project_id").asText().trim();
        if (projectId.length() > 100) {
            throw new ValidationException("project_id dài quá 100 ký tự");
        }
        try {
            ServiceAccountCredentials.fromStream(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
        } catch (IOException | RuntimeException ex) {
            throw new ValidationException("Credential không đọc được: thiếu client_id/private_key_id "
                    + "hoặc private_key sai định dạng");
        }
        return new Credential(projectId, json);
    }

    private static String clip(String s) {
        return s.length() <= 50 ? s : s.substring(0, 50) + "…";
    }
}
