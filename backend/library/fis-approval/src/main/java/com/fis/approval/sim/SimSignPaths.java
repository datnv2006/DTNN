package com.fis.approval.sim;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;

/**
 * Danh sách đường được proxy sang sign-service (ĐT §7): {@code signer-profile}, {@code signature-templates},
 * {@code transactions}, {@code verify}, {@code admin/signer-profiles}. Đường lấy NGUYÊN VĂN (chưa giải mã %) từ request
 * nên chặn kỹ các mánh thoát khỏi tiền tố: {@code ..}, {@code %2e}, {@code %2f}, {@code \}, {@code //}, {@code ;}.
 * Luồng SSE {@code .../events} không hỗ trợ (proxy đệm cả phản hồi, FE hỏi định kỳ theo ĐT §7.5).
 */
public final class SimSignPaths {

    private static final Set<String> ROOTS = Set.of("signer-profile", "signature-templates", "transactions", "verify");
    private static final List<String> FORBIDDEN_ENCODED = List.of("%2e", "%2f", "%5c", "%00", "%0d", "%0a");
    private static final int MAX_QUERY = 2000;

    private SimSignPaths() {
    }

    /**
     * @param rawPath  phần sau {@code /sim-sign/proxy/}, chưa giải mã
     * @param rawQuery query string thô, có thể null
     * @return {@code /seg/seg?query} sẵn sàng nối vào BASE_URL
     */
    public static String validate(String rawPath, String rawQuery) {
        if (rawPath == null || rawPath.isBlank() || hasUnsafeChars(rawPath)) {
            throw denied();
        }
        String[] segments = rawPath.split("/", -1);
        for (String s : segments) {
            if (s.isEmpty() || ".".equals(s) || "..".equals(s)) {
                throw denied();
            }
        }
        boolean admin = "admin".equals(segments[0]) && segments.length >= 2 && "signer-profiles".equals(segments[1]);
        if (!admin && !ROOTS.contains(segments[0])) {
            throw denied();
        }
        if ("events".equals(segments[segments.length - 1])) {
            throw denied();
        }
        if (rawQuery != null && !rawQuery.isEmpty()) {
            if (rawQuery.length() > MAX_QUERY || hasUnsafeChars(rawQuery) || rawQuery.indexOf('#') >= 0) {
                throw denied();
            }
            return "/" + rawPath + "?" + rawQuery;
        }
        return "/" + rawPath;
    }

    private static boolean hasUnsafeChars(String s) {
        String lower = s.toLowerCase(Locale.ROOT);
        for (String bad : FORBIDDEN_ENCODED) {
            if (lower.contains(bad)) {
                return true;
            }
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x20 || c == 0x7f || c == '\\' || c == ';') {
                return true;
            }
        }
        return s.contains("//");
    }

    private static SimSignException denied() {
        return new SimSignException(HttpStatus.NOT_FOUND, "SIM_PATH_DENIED", "approval.sim.pathDenied");
    }
}
