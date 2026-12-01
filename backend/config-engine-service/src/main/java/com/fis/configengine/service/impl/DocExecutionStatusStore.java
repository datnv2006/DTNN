package com.fis.configengine.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Đệm Trạng thái thực hiện dùng chung GIỮA các request (P6) — lọc danh sách / xuất Excel QĐ tính trạng thái của ~200 QĐ
 * (nạp ~3 000 chứng từ) mỗi lần. Trạng thái tính KHÔNG theo phạm vi quyền ({@code runUnscoped}) nên một kết quả dùng được
 * cho mọi user.
 *
 * <p><b>Đúng-sai kiểm soát được:</b> mỗi lượt đọc hỏi DB một <i>dấu thay đổi</i> = {@code MAX(ORA_ROWSCN)} của mọi bảng
 * mà phép tính đọc ({@link #TABLES}), qua {@code RESULT_CACHE} (trúng đệm ≈ 2 ms; Oracle bỏ đệm khi bảng có commit, lần
 * sau tính lại — {@code ORA_ROWSCN} của khối vừa ghi là SCN commit mới ⇒ dấu tăng). Dấu khác ⇒ bỏ cả đệm. Nhờ vậy mọi ghi
 * (config-engine, inventory-service, script SQL, instance khác) đều làm đệm mất hiệu lực ngay ở request kế tiếp — không
 * dựa vào việc bắt sự kiện trong code. Lưới an toàn: đệm sống tối đa {@code ttl-seconds} (mặc định 60 s = chu kỳ nạp lại
 * {@code ApDomainCatalog} của DOC_EXECUTION_CONFIG — cấu hình đọc qua đệm trong tiến trình, không qua dấu DB).</p>
 *
 * <p>Không dùng trong giao dịch ghi (phiên có thay đổi chưa commit mà dấu chưa phản ánh) và khi đọc dấu lỗi ⇒ tính như
 * cũ. Nhiều instance: mỗi instance một đệm, cùng dấu DB ⇒ không cần đồng bộ. Tắt:
 * {@code config-engine.execution-status.cross-request=false}.</p>
 */
@Slf4j
@Component
public class DocExecutionStatusStore {

    /** Bảng mà phép tính Trạng thái thực hiện đọc (đo log SQL khi tính toàn bộ QĐ, 02/11). */
    static final List<String> TABLES = List.of("DOC_HEADER", "DOC_ATTR", "DOC_CONTENT", "DOC_GRID_ATTR", "DOC_CROSS_REF",
            "DOC_TYPE", "AP_DOMAIN", "WAREHOUSE");

    /** Dấu thay đổi của đúng các bảng {@link #TABLES} — viết hằng (không ghép động) để công cụ quét không báo S2077. */
    static final String TOKEN_SQL = "SELECT /*+ RESULT_CACHE */ GREATEST("
            + "NVL((SELECT MAX(ORA_ROWSCN) FROM DOC_HEADER), 0), NVL((SELECT MAX(ORA_ROWSCN) FROM DOC_ATTR), 0), "
            + "NVL((SELECT MAX(ORA_ROWSCN) FROM DOC_CONTENT), 0), NVL((SELECT MAX(ORA_ROWSCN) FROM DOC_GRID_ATTR), 0), "
            + "NVL((SELECT MAX(ORA_ROWSCN) FROM DOC_CROSS_REF), 0), NVL((SELECT MAX(ORA_ROWSCN) FROM DOC_TYPE), 0), "
            + "NVL((SELECT MAX(ORA_ROWSCN) FROM AP_DOMAIN), 0), NVL((SELECT MAX(ORA_ROWSCN) FROM WAREHOUSE), 0)"
            + ") FROM DUAL";

    private record Generation(long token, long bornNanos, Map<Long, Object> values) {
    }

    private final JdbcTemplate jdbc;
    private final boolean enabled;
    private final long ttlNanos;
    private final java.util.concurrent.atomic.AtomicReference<Generation> current = new java.util.concurrent.atomic.AtomicReference<>();

    public DocExecutionStatusStore(JdbcTemplate jdbc,
                                   @Value("${config-engine.execution-status.cross-request:true}") boolean enabled,
                                   @Value("${config-engine.execution-status.cross-request-ttl-seconds:60}") long ttlSeconds) {
        this.jdbc = jdbc;
        this.enabled = enabled;
        this.ttlNanos = java.util.concurrent.TimeUnit.SECONDS.toNanos(Math.max(1, ttlSeconds));
    }

    /**
     * Bản đồ trạng thái dùng chung cho lượt đọc hiện tại (an toàn đa luồng); {@code Optional.empty()} = không dùng (tắt,
     * trong giao dịch ghi, đọc dấu lỗi) ⇒ người gọi tính riêng trong lượt như cũ.
     */
    @SuppressWarnings("unchecked")
    public <V> java.util.Optional<Map<Long, V>> shared() {
        if (!enabled || inWriteTransaction()) {
            return java.util.Optional.empty();
        }
        Long token;
        try {
            token = jdbc.queryForObject(TOKEN_SQL, Long.class);
        } catch (RuntimeException e) {
            log.warn("Không đọc được dấu thay đổi cho đệm Trạng thái thực hiện (tính như cũ): {}", e.getMessage());
            return java.util.Optional.empty();
        }
        if (token == null) {
            return java.util.Optional.empty();
        }
        long now = System.nanoTime();
        Generation g = current.get();
        if (g == null || g.token() != token || now - g.bornNanos() > ttlNanos) {
            g = new Generation(token, now, new ConcurrentHashMap<>());
            current.set(g);
        }
        return java.util.Optional.of((Map<Long, V>) (Map<Long, ?>) g.values());
    }

    /** Bỏ đệm ngay (cho phép gọi sau thao tác ghi của chính instance này). */
    public void clear() {
        current.set(null);
    }

    private static boolean inWriteTransaction() {
        return TransactionSynchronizationManager.isActualTransactionActive()
                && !TransactionSynchronizationManager.isCurrentTransactionReadOnly();
    }
}
