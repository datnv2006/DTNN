package com.fis.report.service.execution;

import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import com.fis.report.utils.PasswordEncrypter;
import com.fis.report.entity.ReportConnection;
import com.fis.report.repository.ReportConnectionRepository;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Quản lý pool kết nối ĐỘNG theo REPORT_CONNECTION để thực thi báo cáo.
 * Mỗi kết nối = 1 HikariDataSource cache lại (dùng lại giữa các lần chạy), giải mã password (AES-GCM),
 * áp cấu hình pool dạng "key==value" (giữ quy ước bộ tham khảo).
 *
 * <p><b>Vòng đời & reload cấu hình:</b>
 * <ul>
 *   <li>Node xử lý sửa/xóa connection gọi {@link #evict(Long)} (sau commit) → cập nhật TỨC THÌ tại node đó.</li>
 *   <li>Các node khác (active-active): {@link #refreshStalePools()} định kỳ gỡ pool đã sống quá TTL
 *       (tuổi &gt; {@code report.dynamic-pool.refresh-interval-ms}) để lần dùng kế tiếp dựng lại theo cấu hình mới
 *       → hội tụ eventual (≤ ~2× TTL). Pool đang có kết nối active thì HOÃN sang lượt sau (không giết query đang chạy).</li>
 *   <li>Connection idle do Hikari tự nhả ({@code minimumIdle=0} + {@code idleTimeout}); tuổi connection giới hạn bởi {@code maxLifetime}.</li>
 * </ul>
 * Việc đóng pool có một cửa sổ race rất nhỏ với {@link #getConnection(Long)} (không thể triệt tiêu hoàn toàn nếu không
 * đếm tham chiếu); {@code getConnection} tự dựng lại pool khi gặp pool vừa bị gỡ nên race này vô hại về mặt kết quả.
 */
@Slf4j
@Component
public class DynamicDataSourceManager {

    private final ReportConnectionRepository connectionRepository;
    private final PasswordEncrypter encrypter;
    private final MessageHelper messageHelper;
    private final Map<Long, PooledSource> pools = new ConcurrentHashMap<>();

    private final int maximumPoolSize;
    private final int minimumIdle;
    private final long connectionTimeoutMs;
    private final long idleTimeoutMs;
    private final long maxLifetimeMs;
    private final long refreshIntervalMs;

    /**
     * Công tắc tắt việc chạy nền — xem ghi chú cùng tên ở {@code ReportOfflineService}:
     * {@code fis-core} bật {@code @EnableScheduling} vô điều kiện nên phải chặn trong phương thức.
     */
    private final boolean scheduleEnabled;

    public DynamicDataSourceManager(
            ReportConnectionRepository connectionRepository,
            PasswordEncrypter encrypter,
            MessageHelper messageHelper,
            @Value("${report.dynamic-pool.maximum-pool-size:10}") int maximumPoolSize,
            @Value("${report.dynamic-pool.minimum-idle:0}") int minimumIdle,
            @Value("${report.dynamic-pool.connection-timeout-ms:30000}") long connectionTimeoutMs,
            @Value("${report.dynamic-pool.idle-timeout-ms:600000}") long idleTimeoutMs,
            @Value("${report.dynamic-pool.max-lifetime-ms:1800000}") long maxLifetimeMs,
            @Value("${report.dynamic-pool.refresh-interval-ms:600000}") long refreshIntervalMs,
            @Value("${schedule.enabled:true}") boolean scheduleEnabled) {
        this.connectionRepository = connectionRepository;
        this.encrypter = encrypter;
        this.messageHelper = messageHelper;
        this.maximumPoolSize = maximumPoolSize;
        this.minimumIdle = minimumIdle;
        this.connectionTimeoutMs = connectionTimeoutMs;
        this.idleTimeoutMs = idleTimeoutMs;
        this.maxLifetimeMs = maxLifetimeMs;
        this.refreshIntervalMs = refreshIntervalMs;
        this.scheduleEnabled = scheduleEnabled;
    }

    /** Cache 1 pool + mốc thời điểm dựng (ms) để {@link #refreshStalePools()} tính tuổi. */
    private record PooledSource(HikariDataSource ds, long builtAtMs) {
    }

    /** Lấy connection từ pool của một REPORT_CONNECTION (tạo pool nếu chưa có). */
    public Connection getConnection(Long reportConnectionId) {
        if (reportConnectionId == null) {
            throw new ValidationException(messageHelper.getMessage("reportExecution.connection.missing"));
        }
        // 2 lượt: nếu pool bị evict xen giữa (đã close) thì dọn khỏi cache và dựng lại → race khi refresh vô hại.
        for (int attempt = 0; attempt < 2; attempt++) {
            Connection conn = tryConnect(reportConnectionId, acquire(reportConnectionId), attempt);
            if (conn != null) {
                return conn;
            }
        }
        throw new ValidationException(messageHelper.getMessage("reportExecution.connection.poolRefreshed"));
    }

    /** Trả connection, hoặc {@code null} nếu pool đã bị đóng xen giữa và cần thử lại với pool mới. */
    private Connection tryConnect(Long reportConnectionId, PooledSource p, int attempt) {
        if (p.ds().isClosed()) {
            pools.remove(reportConnectionId, p);
            return null;
        }
        try {
            return p.ds().getConnection();
        } catch (SQLException e) {
            if (p.ds().isClosed() && attempt == 0) {
                pools.remove(reportConnectionId, p);
                return null;
            }
            throw new ValidationException(
                    messageHelper.getMessage("reportExecution.connection.failed", rootMessage(e)));
        }
    }

    /**
     * Lấy pool trong cache hoặc dựng mới. Double-check thay cho computeIfAbsent: {@link #build(Long)} làm I/O
     * (query DB + tạo pool) nên chạy NGOÀI lock bucket của ConcurrentHashMap. Nếu 2 thread cùng build, kẻ thua
     * putIfAbsent tự đóng pool thừa.
     */
    private PooledSource acquire(Long reportConnectionId) {
        PooledSource p = pools.get(reportConnectionId);
        if (p != null) {
            return p;
        }
        PooledSource created = new PooledSource(build(reportConnectionId), System.currentTimeMillis());
        PooledSource existing = pools.putIfAbsent(reportConnectionId, created);
        if (existing != null) {
            created.ds().close();
            return existing;
        }
        return created;
    }

    /** Bỏ pool khỏi cache (gọi SAU commit khi kết nối bị cập nhật/xóa để lần sau tạo lại với cấu hình mới). */
    public void evict(Long reportConnectionId) {
        PooledSource p = pools.remove(reportConnectionId);
        if (p != null) {
            log.info("Gỡ pool báo cáo cho connection [{}] (sẽ dựng lại khi cần).", reportConnectionId);
            p.ds().close();
        }
    }

    /**
     * Định kỳ gỡ pool đã sống quá TTL để node dựng lại theo cấu hình REPORT_CONNECTION mới nhất
     * (hội tụ eventual cho triển khai active-active — node không trực tiếp nhận {@link #evict(Long)}).
     * <p>HOÃN pool đang có kết nối active sang lượt sau (best-effort, tránh giết báo cáo đang chạy — KHÔNG phải
     * đảm bảo tuyệt đối; {@link #getConnection(Long)} đã tự phục hồi nếu vẫn dính race).
     */
    @Scheduled(fixedDelayString = "${report.dynamic-pool.refresh-interval-ms:600000}")
    public void refreshStalePools() {
        if (!scheduleEnabled) {
            return;
        }
        long now = System.currentTimeMillis();
        int closed = 0;
        for (Map.Entry<Long, PooledSource> e : pools.entrySet()) {
            if (closeIfStale(e.getKey(), e.getValue(), now)) {
                closed++;
            }
        }
        if (closed > 0) {
            log.info("Làm mới pool báo cáo: đã gỡ {} pool quá tuổi (sẽ dựng lại khi cần).", closed);
        }
    }

    /** @return {@code true} nếu pool đã được gỡ khỏi cache và đóng. */
    private boolean closeIfStale(Long key, PooledSource p, long now) {
        if (now - p.builtAtMs() < refreshIntervalMs) {
            return false; // pool còn "trẻ" — chưa cần làm mới
        }
        try {
            if (!p.ds().isClosed() && p.ds().getHikariPoolMXBean() != null
                    && p.ds().getHikariPoolMXBean().getActiveConnections() > 0) {
                return false; // đang phục vụ báo cáo → hoãn sang lượt sau
            }
            if (pools.remove(key, p)) {
                p.ds().close();
                return true;
            }
        } catch (Exception ex) {
            log.warn("Bỏ qua làm mới pool [{}]: {}", key, ex.getMessage());
        }
        return false;
    }

    private HikariDataSource build(Long reportConnectionId) {
        ReportConnection c = connectionRepository.findById(reportConnectionId)
                .orElseThrow(() -> new NotFoundException(
                        messageHelper.getMessage("reportConnection.notFound", reportConnectionId)));
        try {
            Class.forName(c.getDriver());
        } catch (ClassNotFoundException e) {
            throw new ValidationException(
                    messageHelper.getMessage("reportExecution.connection.driverNotFound", c.getDriver()));
        }
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(c.getUrl());
        cfg.setUsername(c.getUsername());
        cfg.setPassword(isBlank(c.getPassword()) ? null : encrypter.decrypt(c.getPassword()));
        cfg.setDriverClassName(c.getDriver());
        cfg.setPoolName("rpt-" + c.getCode());
        cfg.setMaximumPoolSize(maximumPoolSize);
        cfg.setMinimumIdle(minimumIdle);
        cfg.setConnectionTimeout(connectionTimeoutMs);
        cfg.setIdleTimeout(idleTimeoutMs);
        cfg.setMaxLifetime(maxLifetimeMs);
        applyProperties(cfg, c.getProperties());
        log.info("Khởi tạo pool báo cáo cho connection [{}] {}", c.getCode(), c.getUrl());
        return new HikariDataSource(cfg);
    }

    /** Áp cấu hình pool dạng nhiều dòng "key==value" (giữ nguyên quy ước bộ tham khảo). */
    private void applyProperties(HikariConfig cfg, String properties) {
        if (isBlank(properties)) {
            return;
        }
        for (String rawLine : properties.split("\\r?\\n")) {
            String line = rawLine.trim();
            int sep = line.indexOf("==");
            String key = sep < 0 ? "" : line.substring(0, sep).trim();
            String value = sep < 0 ? "" : line.substring(sep + 2).trim();
            if (!key.isEmpty() && !value.isEmpty()) {
                applyProperty(cfg, line, key, value);
            }
        }
    }

    private void applyProperty(HikariConfig cfg, String line, String key, String value) {
        try {
            switch (key) {
                case "minConnectionsPerPartition" -> cfg.setMinimumIdle(Integer.parseInt(value));
                case "maxConnectionsPerPartition" -> cfg.setMaximumPoolSize(Integer.parseInt(value));
                case "idleConnectionTestPeriodInSeconds" -> cfg.setIdleTimeout(Integer.parseInt(value) * 1000L);
                case "idleMaxAgeInMinutes" -> cfg.setMaxLifetime(Integer.parseInt(value) * 60L * 1000L);
                case "connectionTestStatement" -> cfg.setConnectionTestQuery(value);
                case "connectionTimeoutInMs" -> cfg.setConnectionTimeout(Integer.parseInt(value));
                default -> { /* bỏ qua key không nhận diện */ }
            }
        } catch (NumberFormatException ex) {
            log.warn("Bỏ qua property pool không hợp lệ: {}", line);
        }
    }

    @PreDestroy
    public void closeAll() {
        pools.values().forEach(p -> {
            try {
                p.ds().close();
            } catch (Exception ignored) {
                // ignore
            }
        });
        pools.clear();
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static String rootMessage(Throwable e) {
        Throwable cur = e;
        while (cur.getCause() != null && cur.getCause() != cur) {
            cur = cur.getCause();
        }
        return cur.getMessage() != null ? cur.getMessage() : cur.toString();
    }
}
