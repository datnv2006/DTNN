package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Trạng thái duyệt đọc từ AP_DOMAIN: mã mang vai trò Hết hiệu lực và tên hiển thị — sửa danh mục không cần deploy. */
@Component
@RequiredArgsConstructor
public class DocApprovalStatusCatalog {

    /** Đọc lại AP_DOMAIN sau khoảng này — sửa danh mục có hiệu lực không cần khởi động lại. */
    private static final long CACHE_NANOS = TimeUnit.SECONDS.toNanos(60);
    private static final String ROLE_CODES = "SELECT CODE FROM AP_DOMAIN WHERE TYPE = ? AND VALUE = ? AND STATUS = 1";
    private static final String STATUS_NAMES = "SELECT CODE, NAME FROM AP_DOMAIN WHERE TYPE = ? AND STATUS = 1";
    private static final String STATUS_DOMAIN_TYPE = "APPROVE_STATUS";

    private final JdbcTemplate jdbc;
    private final AtomicReference<Catalog> cache = new AtomicReference<>();

    /** Mã trạng thái mang vai trò Hết hiệu lực và tên hiển thị của mọi mã trạng thái duyệt. */
    public record Catalog(Set<String> expired, Map<String, String> names, long loadedAt) {
        public boolean isExpired(String approvalStatus) {
            return approvalStatus != null && expired.contains(approvalStatus);
        }

        public String nameOf(String approvalStatus) {
            return approvalStatus == null ? null : names.get(approvalStatus);
        }
    }

    public Catalog get() {
        Catalog current = cache.get();
        if (current == null || System.nanoTime() - current.loadedAt() > CACHE_NANOS) {
            current = load();
            cache.set(current);
        }
        return current;
    }

    private Catalog load() {
        Set<String> expired = new HashSet<>();
        jdbc.queryForList(ROLE_CODES, String.class, AppConstants.ApprovalStatus.ROLE_DOMAIN_TYPE,
                AppConstants.ApprovalStatus.ROLE_EXPIRED).stream().filter(Objects::nonNull).forEach(expired::add);
        Map<String, String> names = new HashMap<>();
        for (String[] row : jdbc.query(STATUS_NAMES, (rs, n) -> new String[]{rs.getString(1), rs.getString(2)},
                STATUS_DOMAIN_TYPE)) {
            if (row[0] != null && row[1] != null) {
                names.putIfAbsent(row[0], row[1]);
            }
        }
        return new Catalog(Set.copyOf(expired), Map.copyOf(names), System.nanoTime());
    }
}
