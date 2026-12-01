package com.business.common.service.support;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

/**
 * Đọc danh mục {@code AP_DOMAIN} theo {@code TYPE} (chỉ dòng STATUS = 1, theo thứ tự ID) cho các luật nhập/xuất thay
 * cho hằng mã trong code — cùng khuôn DocBranchKinds của config-engine: JDBC thuần (không qua EntityManager, không dính phạm vi
 * quyền dữ liệu) và bộ nhớ đệm {@value #CACHE_SECONDS}s nên sửa danh mục có hiệu lực không cần khởi động lại.
 * Lỗi truy vấn lần đầu (chưa có snapshot) thì ném ra — không nhớ kết quả rỗng giả, tránh âm thầm tắt luật; đã có snapshot thì giữ
 * snapshot cũ + log ERROR, thử lại sau {@value #RETRY_SECONDS}s.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApDomainCatalog {

    public static final long CACHE_SECONDS = 60;
    static final long RETRY_SECONDS = 30;
    private static final String SQL = "SELECT CODE, NAME, VALUE FROM AP_DOMAIN WHERE TYPE = ? AND STATUS = 1 ORDER BY ID";

    /** Một dòng danh mục; {@code name}, {@code value} có thể null. */
    public record Entry(String code, String name, String value) {

        /** {@code VALUE} tách theo dấu phẩy, bỏ phần rỗng (giữ chữ hoa/thường như đã khai). */
        public List<String> values() {
            return value == null ? List.of() : Arrays.stream(value.split(","))
                    .map(String::trim).filter(v -> !v.isEmpty()).toList();
        }
    }

    private record Cached(List<Entry> entries, long loadedAt) { }

    private final JdbcTemplate jdbc;
    /** Đồng hồ nano — test đặt tay để ép hết hạn đệm. */
    LongSupplier clock = System::nanoTime;
    private final ConcurrentHashMap<String, Cached> cache = new ConcurrentHashMap<>();

    /** Các dòng đang hiệu lực của {@code type}; chưa khai thì rỗng. Dòng CODE rỗng bị bỏ. */
    public List<Entry> entries(String type) {
        Cached hit = cache.get(type);
        if (hit != null && clock.getAsLong() - hit.loadedAt() < TimeUnit.SECONDS.toNanos(CACHE_SECONDS)) {
            return hit.entries();
        }
        List<Entry> loaded;
        try {
            loaded = jdbc.query(SQL, (rs, n) -> new Entry(rs.getString(1), rs.getString(2), rs.getString(3)), type)
                    .stream().filter(e -> e.code() != null && !e.code().isBlank())
                    .map(e -> new Entry(e.code().trim(), e.name(), e.value())).toList();
        } catch (RuntimeException e) {
            if (hit == null) {
                throw e;
            }
            // Lỗi DB thoáng qua: giữ snapshot cũ (cùng instance — DocExecutionConfig so theo tham chiếu), thử lại sau RETRY_SECONDS.
            log.error("Nạp lại AP_DOMAIN TYPE={} lỗi, giữ danh mục đã nạp trước đó: {}", type, e.getMessage());
            long retryAt = clock.getAsLong() - TimeUnit.SECONDS.toNanos(CACHE_SECONDS - RETRY_SECONDS);
            cache.put(type, new Cached(hit.entries(), retryAt));
            return hit.entries();
        }
        cache.put(type, new Cached(loaded, clock.getAsLong()));
        return loaded;
    }

    /** Tập CODE (chữ HOA) của {@code type}. */
    public Set<String> codes(String type) {
        return entries(type).stream().map(e -> e.code().toUpperCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
    }

    /** Hợp mọi {@code VALUE} (tách phẩy) của {@code type}. */
    public Set<String> values(String type) {
        return entries(type).stream().flatMap(e -> e.values().stream()).collect(Collectors.toUnmodifiableSet());
    }
}
