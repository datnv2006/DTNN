package com.fis.audit.service;

import com.fis.audit.entity.AuditClientApp;
import com.fis.audit.repository.jpa.AuditClientAppRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Bộ đệm trong bộ nhớ của {@code AUDIT_CLIENT_APP} để consumer kiểm {@code appCode} mà không phải
 * query Oracle cho từng bản tin (lưu cấu hình hàng loạt sinh hàng nghìn sự kiện trong vài giây).
 *
 * <p><b>Hai đường làm mới:</b></p>
 * <ul>
 *   <li>Hết hạn {@link #TTL} thì nạp lại ở lần tra kế tiếp — app bị NGỪNG có hiệu lực chậm nhất sau TTL.</li>
 *   <li>Gặp mã CHƯA CÓ thì nạp lại ngay (giãn tối thiểu {@link #MISS_RELOAD_GAP}) — app vừa tạo không
 *       bị đẩy DLQ oan trong khoảng TTL. API tạo/sửa ở service khác (category-service cũng mở API) không
 *       gọi được {@link #invalidate()} của log-service, nên đường này là bắt buộc chứ không phải tối ưu.</li>
 * </ul>
 *
 * <p>Nạp lỗi (Oracle mất kết nối) mà đã có bản cũ thì dùng tiếp bản cũ; chưa từng nạp được thì ném
 * lỗi để consumer chuyển bản tin sang DLQ (phát lại được), không đoán bừa là hợp lệ. Lần nạp lỗi đó được
 * nhớ {@link #MISS_RELOAD_GAP}: trong khoảng này ném ngay, không gọi Oracle lại cho TỪNG bản tin (mỗi lần
 * chờ tới timeout của pool ⇒ một lô vài trăm bản tin vượt {@code max.poll.interval}, consumer bị đá khỏi group).</p>
 *
 * @since 16/10/2026
 */
@Slf4j
@Component
public class AuditClientAppRegistry {

    /** Kết quả kiểm một mã ứng dụng. */
    public enum Verdict { ACTIVE, INACTIVE, UNKNOWN }

    static final Duration TTL = Duration.ofSeconds(60);
    static final Duration MISS_RELOAD_GAP = Duration.ofSeconds(5);

    private final AuditClientAppRepository repository;
    private final Clock clock;

    /** appCode (HOA) → STATUS. Thay nguyên map mỗi lần nạp nên đọc không cần khoá. */
    private final AtomicReference<Map<String, Integer>> snapshot = new AtomicReference<>();
    private volatile Instant loadedAt = Instant.EPOCH;
    /** Lần nạp lỗi gần nhất khi CHƯA có bản nào (null = chưa lỗi / đã nạp được). */
    private volatile Instant firstLoadFailedAt;
    private final AtomicReference<RuntimeException> firstLoadError = new AtomicReference<>();

    @Autowired
    public AuditClientAppRegistry(AuditClientAppRepository repository) {
        this(repository, Clock.systemDefaultZone());
    }

    AuditClientAppRegistry(AuditClientAppRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * @param appCode mã trong bản tin (không phân biệt hoa thường)
     * @return trạng thái của mã; {@code UNKNOWN} nếu rỗng hoặc không có trong bảng
     */
    public Verdict check(String appCode) {
        if (appCode == null || appCode.isBlank()) {
            return Verdict.UNKNOWN;
        }
        String key = normalize(appCode);
        Instant now = clock.instant();
        if (snapshot.get() == null || now.isAfter(loadedAt.plus(TTL))) {
            reload(now);
        }
        Integer status = snapshot.get().get(key);
        if (status == null && now.isAfter(loadedAt.plus(MISS_RELOAD_GAP))) {
            reload(now);
            status = snapshot.get().get(key);
        }
        if (status == null) {
            return Verdict.UNKNOWN;
        }
        return status == AuditClientApp.STATUS_ACTIVE ? Verdict.ACTIVE : Verdict.INACTIVE;
    }

    /** Bỏ bộ đệm — lần tra sau nạp lại. Gọi sau mỗi lần tạo/sửa/xoá app trong cùng service. */
    public void invalidate() {
        loadedAt = Instant.EPOCH;
    }

    /** Chuẩn hoá mã: bỏ khoảng trắng, viết HOA (luật chung của APP_CODE). */
    public static String normalize(String appCode) {
        return appCode == null ? null : appCode.trim().toUpperCase(Locale.ROOT);
    }

    private synchronized void reload(Instant now) {
        if (snapshot.get() != null && !loadedAt.isBefore(now)) {
            return; // luồng khác vừa nạp xong
        }
        if (snapshot.get() == null && firstLoadFailedAt != null && !now.isAfter(firstLoadFailedAt.plus(MISS_RELOAD_GAP))) {
            throw firstLoadError.get(); // vừa lỗi xong — đừng dồn thêm truy vấn vào Oracle đang chết
        }
        try {
            List<AuditClientApp> apps = repository.findAllByOrderByAppCodeAsc();
            Map<String, Integer> next = HashMap.newHashMap(apps.size());
            for (AuditClientApp app : apps) {
                next.put(normalize(app.getAppCode()), app.getStatus() == null
                        ? AuditClientApp.STATUS_ACTIVE : app.getStatus());
            }
            snapshot.set(next);
            loadedAt = now;
            firstLoadFailedAt = null;
            firstLoadError.set(null);
        } catch (RuntimeException ex) {
            Map<String, Integer> previous = snapshot.get();
            if (previous == null) {
                firstLoadFailedAt = now;
                firstLoadError.set(ex);
                throw ex;
            }
            log.warn("Không nạp lại được AUDIT_CLIENT_APP, dùng tiếp bản cũ ({} app): {}",
                    previous.size(), ex.getMessage());
            loadedAt = now;
        }
    }
}
