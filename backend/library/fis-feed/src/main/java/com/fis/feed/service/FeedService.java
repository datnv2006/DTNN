package com.fis.feed.service;

import com.fis.feed.config.FeedBeansConfig;
import com.fis.feed.config.FeedProperties;
import com.fis.feed.model.FeedChange;
import com.fis.feed.model.FeedConfigException;
import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedKeyQuery;
import com.fis.feed.model.FeedKind;
import com.fis.feed.model.SourceRecord;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Executor;

/**
 * Cửa vào duy nhất của feed. Listener Hibernate và các điểm đẩy tường minh (ghi sổ kho, báo cáo, xoá mềm) đều gọi
 * {@link #publish}/{@link #enqueue}: thay đổi được GOM vào Set theo transaction (1 chứng từ sửa N dòng attr ⇒ 1 khoá
 * ⇒ 1 bản tin), hoãn tới {@code afterCommit}, rồi chạy trên executor riêng: đọc lại nguồn theo lô → ráp → đẩy.
 * Rollback ⇒ không đẩy gì. Lỗi feed KHÔNG BAO GIỜ ném ra luồng nghiệp vụ.
 *
 * <p>{@code feed.enabled=false} (mặc định) ⇒ {@code publish}/{@code enqueue} là no-op; {@link #preview} và
 * {@link #publishKeys} (nạp lần đầu) vẫn chạy.</p>
 */
@Slf4j
@Service
public class FeedService {

    /** Số khoá mỗi lần đọc nguồn — chừa biên dưới trần 1000 phần tử của IN trong Oracle. */
    static final int CHUNK = 500;

    private final FeedProperties properties;
    private final FeedConfigCache cache;
    private final FeedRecordReader reader;
    private final FeedRecordBuilder builder;
    private final FeedPublisher publisher;
    private final Executor executor;
    private final FeedSourceMetadata metadata;

    public FeedService(FeedProperties properties, FeedConfigCache cache, FeedRecordReader reader,
                       FeedRecordBuilder builder, FeedPublisher publisher,
                       @Qualifier(FeedBeansConfig.EXECUTOR) Executor executor, FeedSourceMetadata metadata) {
        this.properties = properties;
        this.cache = cache;
        this.reader = reader;
        this.builder = builder;
        this.publisher = publisher;
        this.executor = executor;
        this.metadata = metadata;
    }

    /** Đẩy lại các bản ghi nguồn {@code kind} (DOC/REPORT) theo khoá (DOC_HEADER_ID / REPORT_INSTANCE_ID). */
    public void publish(String kind, Collection<?> keys) {
        publish(kind, null, keys);
    }

    /** Đẩy lại các dòng của bảng thường {@code table} (chỉ có tác dụng nếu bảng có cấu hình TABLE đang bật). */
    public void publishTable(String table, Collection<?> keys) {
        publish(FeedKind.TABLE, table, keys);
    }

    /**
     * Như {@link #publishTable} nhưng cho dòng bị XOÁ CỨNG: dòng không còn ở bảng thì bản tin chỉ có envelope +
     * {@code da_xoa=true}. (Còn dòng thì đọc bình thường.)
     */
    public void publishTableDeleted(String table, Collection<?> keys) {
        publish(FeedKind.TABLE, table, keys, true);
    }

    private void publish(String kind, String ref, Collection<?> keys) {
        publish(kind, ref, keys, false);
    }

    private void publish(String kind, String ref, Collection<?> keys, boolean deleted) {
        if (keys == null || keys.isEmpty()) {
            return;
        }
        List<FeedChange> changes = new ArrayList<>(keys.size());
        for (Object k : keys) {
            if (k != null) {
                changes.add(new FeedChange(kind, ref, String.valueOf(k), deleted));
            }
        }
        enqueue(changes);
    }

    /** Có cấu hình nào đang bật cần quan tâm tới thay đổi này không (nhánh rẻ để listener bỏ qua sớm). */
    public boolean interested(String kind, String table) {
        if (!properties.isEnabled()) {
            return false;
        }
        return FeedKind.TABLE.equals(kind) ? cache.hasTable(table) : cache.hasKind(kind);
    }

    public void enqueue(Collection<FeedChange> changes) {
        if (!properties.isEnabled() || changes == null || changes.isEmpty()) {
            return;
        }
        try {
            List<FeedChange> relevant = changes.stream()
                    .filter(c -> interested(c.kind(), c.ref())).toList();
            if (relevant.isEmpty()) {
                return;
            }
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                addToTransaction(relevant);
            } else {
                submit(new LinkedHashSet<>(relevant), List.of());
            }
        } catch (RuntimeException ex) {
            log.warn("Feed: không xếp hàng được {} thay đổi: {}", changes.size(), ex.getMessage());
        }
    }

    /**
     * Điểm đẩy cho thao tác ghi HÀNG LOẠT không biết trước khoá (đổi số dư, dời số dư...). TRONG transaction chỉ ghi nhận
     * (MÃ câu + tham số bind), KHÔNG chạy SQL nào (C2: không làm hỏng/đánh dấu rollback-only transaction nghiệp vụ); SAU commit,
     * trên executor feed, mới chạy câu SELECT khoá (trần {@code feed.max-resolved-keys}, vượt ⇒ WARN + fallback cần backfill).
     * Nơi gọi KHÔNG truyền SQL: chỉ chọn câu trong tập đăng ký sẵn {@link FeedKeyQuery} (R1).
     */
    public void publishTableByQuery(FeedKeyQuery query, Map<String, Object> params) {
        if (!interested(FeedKind.TABLE, query.table())) {
            return;
        }
        try {
            query.requireParams(params);
            Deferred deferred = new Deferred(query, Map.copyOf(params));
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                syncOfCurrentTransaction().deferred.add(deferred);
            } else {
                submit(new LinkedHashSet<>(), List.of(deferred));
            }
        } catch (RuntimeException ex) {
            log.warn("Feed: không xếp hàng được điểm đẩy theo truy vấn {}: {}", query, ex.getMessage());
        }
    }

    private record Deferred(FeedKeyQuery query, Map<String, Object> params) {
        String table() {
            return query.table();
        }
    }

    /**
     * Gom khoá theo TỪNG transaction (C3): tập thay đổi nằm TRONG đối tượng synchronization của transaction hiện hành,
     * không phải ThreadLocal dùng chung. Spring tự suspend/resume synchronization theo {@code REQUIRES_NEW} nên
     * transaction trong và ngoài không lẫn nhau: trong commit thì gửi phần của nó, ngoài rollback thì không mất/gộp nhầm.
     */
    private void addToTransaction(List<FeedChange> relevant) {
        syncOfCurrentTransaction().changes.addAll(relevant);
    }

    private FeedSync syncOfCurrentTransaction() {
        FeedSync sync = TransactionSynchronizationManager.getSynchronizations().stream()
                .filter(FeedSync.class::isInstance).map(FeedSync.class::cast).findFirst().orElse(null);
        if (sync == null) {
            sync = new FeedSync();
            TransactionSynchronizationManager.registerSynchronization(sync);
        }
        return sync;
    }

    /** Thay đổi của MỘT transaction; chỉ đẩy ở {@code afterCommit}, rollback thì bỏ (không có afterCommit). */
    private final class FeedSync implements TransactionSynchronization {
        final Set<FeedChange> changes = new LinkedHashSet<>();
        final List<Deferred> deferred = new java.util.ArrayList<>();

        @Override
        public void afterCommit() {
            if (!changes.isEmpty() || !deferred.isEmpty()) {
                submit(new LinkedHashSet<>(changes), List.copyOf(deferred));
            }
        }
    }

    private void submit(Set<FeedChange> changes, List<Deferred> deferred) {
        try {
            executor.execute(() -> {
                Set<FeedChange> all = new LinkedHashSet<>(changes);
                deferred.forEach(d -> all.addAll(resolve(d)));
                process(all);
            });
        } catch (RuntimeException ex) {
            // Hàng đợi đầy (AbortPolicy): KHÔNG chạy trên luồng gọi. Ghi khoá bị bỏ để backfill lại.
            log.warn("Feed: hàng đợi đầy/executor từ chối {} thay đổi: {} — ghi FEED_FALLBACK (khoá)", changes.size(),
                    ex.getMessage());
            publisher.fallbackDropped(changes);
            deferred.forEach(d -> publisher.fallbackNeedsBackfill(d.table(), "queue-full", 0));
        }
    }

    /** Chạy câu SELECT khoá của một điểm đẩy theo truy vấn — SAU commit, trong executor feed (C2/N4). */
    private List<FeedChange> resolve(Deferred d) {
        int cap = properties.getMaxResolvedKeys();
        try {
            List<Long> keys = metadata.queryKeys(d.query(), d.params(), cap + 1);
            if (keys.size() > cap) {
                log.warn("Feed: {} có hơn {} khoá thay đổi — chỉ đẩy {} khoá đầu, phần còn lại cần backfill", d.table(), cap, cap);
                publisher.fallbackNeedsBackfill(d.table(), "truncated", cap);
                keys = keys.subList(0, cap);
            }
            return keys.stream().map(k -> new FeedChange(FeedKind.TABLE, d.table(), String.valueOf(k), false)).toList();
        } catch (RuntimeException ex) {
            log.warn("Feed: không tra được khoá thay đổi của {}: {}", d.table(), ex.getMessage());
            publisher.fallbackNeedsBackfill(d.table(), "resolve-failed", cap);
            return List.of();
        }
    }

    /** Đọc + ráp + đẩy cho mọi cấu hình liên quan tới tập thay đổi. Không ném. */
    void process(Set<FeedChange> changes) {
        try {
            for (String kind : FeedKind.KINDS) {
                for (FeedDefinition def : cache.forKind(kind)) {
                    publishChangesOf(kind, def, changes);
                }
            }
        } catch (RuntimeException ex) {
            log.warn("Feed: xử lý thay đổi lỗi: {}", ex.getMessage(), ex);
        }
    }

    private void publishChangesOf(String kind, FeedDefinition def, Set<FeedChange> changes) {
        List<FeedChange> mine = changes.stream()
                .filter(c -> kind.equals(c.kind()))
                .filter(c -> appliesTo(c, def)).toList();
        if (mine.isEmpty()) {
            return;
        }
        Set<String> keys = new LinkedHashSet<>();
        Set<String> deleted = new HashSet<>();
        for (FeedChange c : mine) {
            keys.add(c.key());
            if (c.deleted()) {
                deleted.add(c.key());
            }
        }
        try {
            publishKeys(def, new ArrayList<>(keys), deleted);
        } catch (FeedConfigException ex) {
            log.warn("Feed {}: cấu hình không hợp lệ, bỏ qua: {}", def.targetTable(), ex.getMessage());
        }
    }

    /**
     * Thay đổi có thuộc cấu hình này không. {@code ref} null ⇒ áp cho mọi cấu hình cùng loại; ngược lại phải khớp
     * {@code SOURCE_REF}. Riêng xoá cứng {@code REPORT_INSTANCE}: ref = {@code #<REPORT_CONFIG_ID>} ⇒ tra mã báo cáo
     * và chỉ đẩy tới cấu hình cùng REPORT_CONFIG (C5); không tra được ⇒ không đẩy cho ai.
     */
    private boolean appliesTo(FeedChange c, FeedDefinition def) {
        if (c.ref() == null) {
            return true;
        }
        if (FeedKind.REPORT.equals(c.kind()) && c.ref().startsWith(FeedChange.REPORT_CONFIG_REF_PREFIX)) {
            try {
                Long id = Long.valueOf(c.ref().substring(FeedChange.REPORT_CONFIG_REF_PREFIX.length()));
                return cache.reportCodeById(id).filter(code -> code.equalsIgnoreCase(def.sourceRef())).isPresent();
            } catch (RuntimeException ex) {
                return false;
            }
        }
        return c.ref().equalsIgnoreCase(def.sourceRef());
    }

    /**
     * Đọc theo lô, ráp, đẩy. Dùng chung cho listener, điểm đẩy tường minh và nạp lần đầu (cùng một hàm ráp).
     * Khoá trong {@code deletedKeys} mà không còn ở nguồn ⇒ bản tin xoá cứng ({@code da_xoa=true}).
     * Lỗi đọc ở một lô ⇒ log WARN và đi tiếp lô sau; riêng {@link FeedConfigException} (cấu hình/định danh sai) được ném.
     *
     * @return số bản tin đã giao cho Kafka producer
     */
    public int publishKeys(FeedDefinition def, List<String> keys, Set<String> deletedKeys) {
        return publishKeysWithStats(def, keys, deletedKeys).sent();
    }

    /** Kết quả một lượt đẩy: {@code sent} đã giao Kafka producer; {@code failed} không gửi được (fallback, quá cỡ, đọc lỗi). */
    public record Outcome(int sent, int failed) {
    }

    /** Như {@link #publishKeys} nhưng đếm cả bản tin gửi lỗi — nạp lần đầu dùng để báo job FAIL (N2). */
    public Outcome publishKeysWithStats(FeedDefinition def, List<String> keys, Set<String> deletedKeys) {
        Tally tally = new Tally();
        for (int from = 0; from < keys.size(); from += CHUNK) {
            List<String> chunk = keys.subList(from, Math.min(keys.size(), from + CHUNK));
            try {
                publishChunk(def, chunk, deletedKeys, tally);
            } catch (FeedConfigException ex) {
                throw ex; // cấu hình sai: để người gọi (nạp lần đầu / process) biết, không nuốt
            } catch (RuntimeException ex) {
                log.warn("Feed {} ({} khoá, lô từ {}): đọc/ráp lỗi: {}", def.targetTable(), keys.size(), from,
                        ex.getMessage());
                tally.failed += chunk.size();
            }
        }
        return new Outcome(tally.sent, tally.failed);
    }

    /** Bộ đếm bản tin đã giao / lỗi của một lượt đẩy; giữ phần đã đếm khi một lô ném giữa chừng. */
    private static final class Tally {
        private int sent;
        private int failed;

        void count(boolean delivered) {
            if (delivered) {
                sent++;
            } else {
                failed++;
            }
        }
    }

    private void publishChunk(FeedDefinition def, List<String> chunk, Set<String> deletedKeys, Tally tally) {
        List<SourceRecord> records = reader.read(def, chunk);
        Set<String> found = new HashSet<>();
        for (SourceRecord rec : records) {
            found.add(rec.key());
            tally.count(publisher.publish(def, rec.key(), builder.build(def, rec)));
        }
        for (String k : chunk) {
            if (deletedKeys.contains(k) && !found.contains(k)) {
                tally.count(publisher.publish(def, k, builder.buildDeleted(def, k)));
            }
        }
    }

    /** Ráp thử bản tin của một bản ghi, KHÔNG gửi. */
    public com.fasterxml.jackson.databind.node.ObjectNode preview(FeedDefinition def, String key) {
        List<SourceRecord> records = reader.read(def,
                List.of(com.fis.feed.model.FeedKeys.rawKey(def, Objects.requireNonNull(key))));
        if (records.isEmpty()) {
            throw new FeedConfigException("feedConfig.preview.recordNotFound", key, def.sourceRef());
        }
        return FeedRecordBuilder.toTree(builder.build(def, records.getFirst()));
    }
}
