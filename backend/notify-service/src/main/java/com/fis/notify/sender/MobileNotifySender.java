package com.fis.notify.sender;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

import com.fis.notify.document.NotifyDeviceToken;
import com.fis.notify.service.MobileDeviceTokenService;
import com.fis.notify.service.NotifyClientAppRouter;
import com.fis.notify.service.NotifyClientAppRouter.Route;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Kênh MOBILE — push FCM HTTP v1 tới các thiết bị người nhận đã đăng ký ({@code notify_device_token}),
 * ĐỊNH TUYẾN THEO APP.
 *
 * <p><b>Định tuyến:</b> template thuộc phân hệ M ⇒ chỉ các app MOBILE đang dùng phục vụ M
 * ({@code NTF_CLIENT_APP}) được nhận; máy của người nhận chỉ được gửi khi {@code appCode} của máy thuộc
 * tập đó. Mỗi máy gửi bằng credential Firebase CỦA APP MÌNH và nhận {@code data.link} = {@code BASE_URL}
 * của app + đường dẫn tương đối của template (mỗi app có scheme riêng). Máy cũ chưa có {@code appCode}
 * không khớp app nào nên bị bỏ qua — đăng ký lại là xong.
 *
 * <p><b>Một dòng log gửi cho một NGƯỜI, không phải một máy</b> — giữ độ hạt của
 * {@code notify_send_log}. Gửi được ít nhất một máy là {@code SENT}; kết quả từng máy nằm ở
 * {@code providerResponse}. App chưa có credential ⇒ máy của app đó thất bại kèm lý do rõ, không ném.
 *
 * <p>Chỉ nhận {@code recipientType=USERNAME} — token đăng ký theo {@code preferred_username},
 * cùng khoá với hộp thư kênh WEB.
 *
 * @since 2026-09-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MobileNotifySender implements NotifySender {

    public static final String CHANNEL = "MOBILE";

    private static final String RECIPIENT_TYPE_USERNAME = "USERNAME";

    private final FcmClient fcmClient;
    private final MobileDeviceTokenService deviceTokenService;
    private final NotifyClientAppRouter appRouter;

    @Override
    public String channelCode() {
        return CHANNEL;
    }

    @Override
    public SendOutcome send(SendContext ctx) {
        if (ctx.getRecipientType() != null && !RECIPIENT_TYPE_USERNAME.equalsIgnoreCase(ctx.getRecipientType())) {
            return SendOutcome.noAddress("Kênh MOBILE chỉ nhận recipientType=USERNAME, nhận được "
                    + ctx.getRecipientType());
        }
        String module = ctx.getTemplate() == null ? null : ctx.getTemplate().getModuleCode();
        List<Route> apps = appRouter.activeApps(CHANNEL, module);
        if (apps.isEmpty()) {
            return SendOutcome.noAddress("Phân hệ " + module + " chưa khai app MOBILE nào (NTF_CLIENT_APP)");
        }
        Map<String, Route> appByCode = new LinkedHashMap<>();
        apps.forEach(a -> appByCode.put(a.appCode(), a));

        List<NotifyDeviceToken> devices = findDevices(ctx, appByCode);
        if (devices.isEmpty()) {
            return SendOutcome.noAddress("Người nhận '" + ctx.getRecipient() + "' chưa đăng ký thiết bị nào"
                    + " cho app của phân hệ " + module + " (" + String.join(", ", appByCode.keySet())
                    + "); app gọi POST /inbox/device-tokens {token, appCode}");
        }

        String body = plainText(ctx.getBody(), ctx.getContentType());
        int ok = 0;
        boolean transientFailure = false;
        List<String> perDevice = new ArrayList<>();
        for (NotifyDeviceToken d : devices) {
            Route app = appByCode.get(d.getAppCode());
            FcmClient.Result r = fcmClient.send(app, d.getToken(), ctx.getTitle(), body, data(ctx, app));
            if (r.success()) {
                ok++;
            } else if (r.invalidToken()) {
                removeQuietly(d.getToken());
            } else if (isTransient(r)) {
                transientFailure = true;
            }
            perDevice.add(app.appCode() + " " + tail(d.getToken()) + " " + outcomeLabel(r) + " | " + r.raw());
        }
        String summary = String.join("\n", perDevice);
        if (ok > 0) {
            return SendOutcome.sentViaProvider(summary);
        }
        String reason = "FCM không nhận cho máy nào trong " + devices.size() + " máy của " + ctx.getRecipient();
        return transientFailure
                ? SendOutcome.failedTransientViaProvider(reason, summary)
                : SendOutcome.failedViaProvider(reason, summary);
    }

    /** Máy của người nhận thuộc một trong các app đã định tuyến; rỗng nếu thiếu người nhận. */
    private List<NotifyDeviceToken> findDevices(SendContext ctx, Map<String, Route> appByCode) {
        if (!StringUtils.hasText(ctx.getRecipient())) {
            return List.of();
        }
        return deviceTokenService.findByUsername(ctx.getRecipient()).stream()
                .filter(d -> d.getAppCode() != null && appByCode.containsKey(d.getAppCode()))
                .toList();
    }

    private static String outcomeLabel(FcmClient.Result r) {
        if (r.success()) {
            return "OK";
        }
        String label = r.httpStatus() + " " + r.errorCode();
        return r.invalidToken() ? label + " (đã xoá token)" : label;
    }

    /**
     * Lỗi FCM nên gửi lại: không gọi tới được (httpStatus 0: mạng, circuit đang ngắt), 429 hoặc 5xx.
     * Thiếu/sai credential cũng là httpStatus 0 nhưng là lỗi cấu hình — loại ra.
     */
    static boolean isTransient(FcmClient.Result r) {
        int s = r.httpStatus();
        if (s == 0) {
            return "CALL_FAILED".equals(r.errorCode()) || "CIRCUIT_OPEN".equals(r.errorCode());
        }
        return s == 429 || s >= 500;
    }

    /** Xoá token chết; lỗi Mongo ở đây KHÔNG được làm mất kết quả các máy đã gửi xong. */
    private void removeQuietly(String token) {
        try {
            deviceTokenService.removeInvalid(token);
        } catch (RuntimeException ex) {
            log.error("Không xoá được token thiết bị chết …{}: {}", tail(token), ex.getMessage());
        }
    }

    /**
     * FCM data chỉ nhận chuỗi; lấy giá trị đơn của {@code extra}, bỏ object lồng và khoá FCM cấm
     * ({@code from}, {@code message_type}, {@code google.*}, {@code gcm.*}) — dính một khoá là 400 cho MỌI máy.
     * Cũng bỏ {@code link}/{@code appCode}/{@code correlationId}: chúng do engine đặt (link đã qua
     * {@code NotifyLinkPolicy}); để {@code extra} đè được thì bên phát sự kiện đẩy link tuỳ ý tới app.
     */
    private static Map<String, String> data(SendContext ctx, Route app) {
        Map<String, String> data = new LinkedHashMap<>();
        if (ctx.getExtra() != null) {
            ctx.getExtra().forEach((k, v) -> {
                if (k != null && !isReservedKey(k)
                        && (v instanceof CharSequence || v instanceof Number || v instanceof Boolean)) {
                    data.put(k, v.toString());
                }
            });
        }
        // Link template là đường dẫn tương đối; mỗi app một scheme nên ghép theo APP của máy nhận.
        if (StringUtils.hasText(ctx.getLink())) {
            data.put("link", app.link(ctx.getLink()));
        }
        // Đặt SAU extra: bên phát sự kiện không giả được app đích.
        data.put("appCode", app.appCode());
        if (StringUtils.hasText(ctx.getCorrelationId())) {
            data.put("correlationId", ctx.getCorrelationId());
        }
        return data;
    }

    static boolean isReservedKey(String key) {
        String k = key.toLowerCase(java.util.Locale.ROOT);
        return k.equals("link") || k.equals("appcode") || k.equals("correlationid") || k.equals("from") || k.equals("message_type") || k.equals("notification")
                || k.startsWith("google.") || k.startsWith("gcm.");
    }

    /** Thông báo hệ điều hành không hiển thị HTML — bỏ thẻ, giải mã thực thể. */
    static String plainText(String body, String contentType) {
        if (body == null || !"HTML".equalsIgnoreCase(contentType)) {
            return body;
        }
        String text = body.replaceAll("(?i)<br\\s*/?>|</p>|</div>|</li>", "\n").replaceAll("<[^>]+>", "");
        return collapseLineBreaks(HtmlUtils.htmlUnescape(text).replaceAll("[ \\t]+", " ")).trim();
    }

    /**
     * Mỗi dãy khoảng trắng liền nhau có chứa xuống dòng thu về đúng một {@code \n} — cùng kết quả với
     * {@code replaceAll("\\s*\\n\\s*", "\n")} nhưng duyệt tuyến tính, không lùi (backtracking) như regex.
     */
    static String collapseLineBreaks(String s) {
        StringBuilder out = new StringBuilder(s.length());
        int i = 0;
        while (i < s.length()) {
            int end = i;
            boolean hasNewline = false;
            while (end < s.length() && isRegexSpace(s.charAt(end))) {
                hasNewline |= s.charAt(end) == '\n';
                end++;
            }
            if (end == i) {
                out.append(s.charAt(i));
                i++;
            } else {
                out.append(hasNewline ? "\n" : s.substring(i, end));
                i = end;
            }
        }
        return out.toString();
    }

    /** Đúng tập ký tự {@code \s} của java.util.regex mặc định: space, \t, \n, VT (0x0B), \f, \r. */
    private static boolean isRegexSpace(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == 0x0B || c == '\f' || c == '\r';
    }

    private static String tail(String token) {
        return token.length() <= 8 ? token : "…" + token.substring(token.length() - 8);
    }
}
