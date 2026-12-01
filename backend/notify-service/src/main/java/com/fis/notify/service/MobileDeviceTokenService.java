package com.fis.notify.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.fis.notify.document.NotifyDeviceToken;
import com.fis.notify.entity.NtfClientApp;
import com.fis.notify.repository.jpa.NtfClientAppRepository;
import com.fis.notify.repository.mongo.NotifyDeviceTokenRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Đăng ký / gỡ thiết bị nhận push kênh MOBILE.
 *
 * @since 2026-10-12
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MobileDeviceTokenService {

    /** FCM token thật dài ~150–200 ký tự; chặn trên để không ai nhồi rác vào Mongo. */
    static final int MAX_TOKEN_LENGTH = 4096;
    static final int MAX_META_LENGTH = 100;
    /**
     * Số máy giữ lại mỗi (người × app), mới nhất theo {@code lastSeenAt}. Mỗi máy là 1 lượt gọi FCM tuần tự
     * trên thread listener — không chặn thì một người đăng ký bừa N token làm chậm cả lô.
     */
    static final int MAX_DEVICES_PER_USER = 5;

    private static final String CHANNEL_MOBILE = "MOBILE";

    private final NotifyDeviceTokenRepository repository;
    private final NtfClientAppRepository clientAppRepository;

    /**
     * Ghi token cho {@code username}. Token đã có (kể cả của người khác) thì CHUYỂN sang người này
     * — xem javadoc {@link NotifyDeviceToken}.
     *
     * @param appCode {@code NTF_CLIENT_APP.APP_CODE} — phải là app MOBILE đang dùng: nhận token của app
     *                không khai báo là nhận thứ không bao giờ gửi được
     * @throws IllegalArgumentException token rỗng/quá dài hoặc appCode không hợp lệ
     */
    public NotifyDeviceToken register(String username, String token, String platform, String appCode) {
        String t = token == null ? null : token.trim();
        if (!StringUtils.hasText(t) || t.length() > MAX_TOKEN_LENGTH) {
            throw new IllegalArgumentException("token rỗng hoặc dài quá " + MAX_TOKEN_LENGTH + " ký tự");
        }
        String code = requireMobileApp(appCode);
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        NotifyDeviceToken saved;
        try {
            saved = repository.save(apply(repository.findByToken(t)
                    .orElseGet(() -> NotifyDeviceToken.builder().token(t).createdAt(now).build()),
                    username, platform, code, now));
        } catch (DuplicateKeyException ex) {
            // Hai lượt đăng ký cùng token chạy song song — lượt kia đã chèn trước, cập nhật lại.
            NotifyDeviceToken existing = repository.findByToken(t).orElseThrow(() -> ex);
            saved = repository.save(apply(existing, username, platform, code, now));
        }
        trimOldDevices(username, code);
        return saved;
    }

    /** @return {@code true} nếu đã gỡ được (token có và là của người này) */
    public boolean unregister(String username, String token) {
        return StringUtils.hasText(token) && repository.deleteByTokenAndUsername(token.trim(), username) > 0;
    }

    public List<NotifyDeviceToken> findByUsername(String username) {
        return repository.findByUsername(username);
    }

    public void removeInvalid(String token) {
        repository.deleteByToken(token);
    }

    /** @return appCode đã trim + viết HOA (khớp {@code APP_CODE}), của một app MOBILE đang dùng */
    private String requireMobileApp(String appCode) {
        if (!StringUtils.hasText(appCode)) {
            throw new IllegalArgumentException("appCode là bắt buộc");
        }
        String code = appCode.trim().toUpperCase(java.util.Locale.ROOT);
        NtfClientApp app = clientAppRepository.findByAppCode(code)
                .orElseThrow(() -> new IllegalArgumentException("appCode '" + clip(code, false)
                        + "' chưa được khai báo (NTF_CLIENT_APP)"));
        if (!Integer.valueOf(1).equals(app.getStatus())) {
            throw new IllegalArgumentException("App '" + code + "' đã ngừng sử dụng");
        }
        if (!CHANNEL_MOBILE.equalsIgnoreCase(app.getChannelCode())) {
            throw new IllegalArgumentException("App '" + code + "' không phải app MOBILE");
        }
        return code;
    }

    private static NotifyDeviceToken apply(NotifyDeviceToken doc, String username, String platform, String appCode,
                                           LocalDateTime now) {
        if (doc.getUsername() != null && !doc.getUsername().equals(username)) {
            log.info("Token thiết bị chuyển từ {} sang {}", doc.getUsername(), username);
        }
        doc.setUsername(username);
        doc.setPlatform(clip(platform, true));
        doc.setAppCode(appCode);
        doc.setLastSeenAt(now);
        return doc;
    }

    private void trimOldDevices(String username, String appCode) {
        List<NotifyDeviceToken> all = repository.findByUsernameAndAppCodeOrderByLastSeenAtDesc(username, appCode);
        if (all.size() > MAX_DEVICES_PER_USER) {
            List<NotifyDeviceToken> old = all.subList(MAX_DEVICES_PER_USER, all.size());
            log.info("{} có {} máy của app {}, bỏ {} máy cũ nhất", username, all.size(), appCode, old.size());
            repository.deleteAll(old);
        }
    }

    private static String clip(String s, boolean upper) {
        if (!StringUtils.hasText(s)) {
            return null;
        }
        String v = s.trim();
        v = v.length() > MAX_META_LENGTH ? v.substring(0, MAX_META_LENGTH) : v;
        return upper ? v.toUpperCase() : v;
    }
}
