package com.fis.notify.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.fis.notify.entity.NtfClientApp;
import com.fis.notify.entity.NtfClientAppModule;
import com.fis.notify.repository.jpa.NtfClientAppModuleRepository;
import com.fis.notify.repository.jpa.NtfClientAppRepository;

import lombok.RequiredArgsConstructor;

/**
 * Tra "(kênh × phân hệ) gửi tới app nào" cho engine gửi.
 *
 * <p><b>Cache ngắn trong bộ nhớ ({@value #TTL_MS} ms)</b> thay vì truy vấn mỗi người nhận: kênh MOBILE
 * hỏi một lần cho mỗi người nhận (tới 500/message). Cache xoá ngay khi CRUD app ({@link #evictAll()});
 * TTL chỉ để gói bớt độ trễ nếu có nhiều pod (pod kia hết hạn sau tối đa chừng này).
 *
 * <p>Trả {@link Route} (bản chụp bất biến), không trả entity — dùng được ngoài transaction và không
 * lộ entity ra bộ gửi.
 *
 * @since 2026-10-13
 */
@Component
@RequiredArgsConstructor
public class NotifyClientAppRouter {

    static final long TTL_MS = 30_000;

    private final NtfClientAppRepository repository;
    private final NtfClientAppModuleRepository moduleRepository;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();
    private final Map<String, CachedWeb> webCache = new ConcurrentHashMap<>();

    /**
     * Bản chụp một app để gửi. {@code credentialEnc} còn MÃ HOÁ — chỉ {@code FcmClient} giải mã, khi
     * thật sự cần ký. {@code toString} cố ý bỏ nó để không rò vào log.
     */
    public record Route(String appCode, String appName, String channelCode, String baseUrl,
                        String fcmProjectId, String credentialEnc) {

        static Route of(NtfClientApp a) {
            return new Route(a.getAppCode(), a.getAppName(), a.getChannelCode(), a.getBaseUrl(),
                    a.getFcmProjectId(), a.getFcmCredentialEnc());
        }

        public boolean hasCredential() {
            return StringUtils.hasText(credentialEnc);
        }

        /** Ghép {@link #baseUrl} trước đường dẫn tương đối; xem {@link #join}. */
        public String link(String path) {
            return join(baseUrl, path);
        }

        @Override
        public String toString() {
            return "Route[" + channelCode + " " + appCode + "]";
        }
    }

    private record Cached(List<Route> routes, long expiresAt) {
    }

    /**
     * Một app WEB đang dùng + các phân hệ nó phục vụ — hộp thư của web đó CHỈ hiện thông báo thuộc các phân
     * hệ này (14/10/2026: mỗi web một hộp thư, lọc lúc đọc nên sửa khai báo phân hệ áp cả thông báo cũ).
     */
    public record WebApp(Route route, Set<String> modules) {

        /** Link lưu trong log là đường dẫn TƯƠNG ĐỐI; mỗi web ghép địa chỉ gốc của CHÍNH nó khi đọc. */
        public String link(String stored) {
            return stored != null && stored.startsWith("/") ? route.link(stored) : stored;
        }
    }

    private record CachedWeb(Optional<WebApp> app, long expiresAt) {
    }

    /**
     * App WEB ĐANG DÙNG có mã {@code appCode}; rỗng nếu không có, đã ngừng, hoặc không phải kênh WEB.
     * Cache {@value #TTL_MS}ms như {@link #activeApps}.
     */
    public Optional<WebApp> activeWebApp(String appCode) {
        if (!StringUtils.hasText(appCode)) {
            return Optional.empty();
        }
        String code = appCode.trim();
        long now = System.currentTimeMillis();
        CachedWeb hit = webCache.get(code);
        if (hit != null && hit.expiresAt() > now) {
            return hit.app();
        }
        Optional<WebApp> app = repository.findByAppCode(code)
                .filter(a -> Integer.valueOf(1).equals(a.getStatus()) && "WEB".equals(a.getChannelCode()))
                .map(a -> new WebApp(Route.of(a), moduleRepository.findByClientAppId(a.getId()).stream()
                        .map(NtfClientAppModule::getModuleCode).collect(Collectors.toUnmodifiableSet())));
        webCache.put(code, new CachedWeb(app, now + TTL_MS));
        return app;
    }

    /** App đang dùng của {@code channel} phục vụ {@code module} (rỗng nếu chưa khai). */
    public List<Route> activeApps(String channel, String module) {
        if (!StringUtils.hasText(channel) || !StringUtils.hasText(module)) {
            return List.of();
        }
        String ch = channel.trim().toUpperCase(Locale.ROOT);
        String mod = module.trim().toUpperCase(Locale.ROOT);
        String key = ch + '|' + mod;
        long now = System.currentTimeMillis();
        Cached hit = cache.get(key);
        if (hit != null && hit.expiresAt() > now) {
            return hit.routes();
        }
        List<Route> routes = repository.findActiveByChannelAndModule(ch, mod).stream().map(Route::of).toList();
        cache.put(key, new Cached(routes, now + TTL_MS));
        return routes;
    }

    /** Gọi sau mỗi lần thêm/sửa/ngừng app. */
    public void evictAll() {
        cache.clear();
        webCache.clear();
    }

    /**
     * Ghép {@code baseUrl} + đường dẫn tương đối {@code path} ({@code /...}).
     * Không có base ⇒ giữ nguyên path. Base kết thúc {@code ://} (deep link app: {@code dtnn://}) thì
     * bỏ {@code /} đầu của path, không thì ra {@code dtnn:///doc/1} — app mở không đúng màn.
     */
    public static String join(String baseUrl, String path) {
        if (!StringUtils.hasText(path)) {
            return null;
        }
        if (!StringUtils.hasText(baseUrl)) {
            return path;
        }
        return baseUrl.endsWith("://") && path.startsWith("/") ? baseUrl + path.substring(1) : baseUrl + path;
    }
}
