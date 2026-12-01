package com.fis.feed.service;

import com.fis.feed.model.FeedConfigException;
import com.fis.feed.model.FeedDefinition;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Nạp lần đầu: quét khoá bản ghi nguồn theo lô ({@code ORDER BY} khoá) rồi gọi CHUNG hàm ráp + đẩy
 * ({@link FeedService#publishKeys}). Chạy lại được (Kho upsert theo {@code khoa_nguon}). Không phụ thuộc cờ
 * {@code feed.enabled}.
 */
@Service
public class FeedBackfillService {

    public static final int DEFAULT_BATCH_SIZE = 500;
    public static final int MAX_BATCH_SIZE = 500;

    private final FeedConfigCache cache;
    private final FeedRecordReader reader;
    private final FeedService feedService;

    public FeedBackfillService(FeedConfigCache cache, FeedRecordReader reader, FeedService feedService) {
        this.cache = cache;
        this.reader = reader;
        this.feedService = feedService;
    }

    /**
     * @param batchSize số khoá mỗi lô (1..{@value #MAX_BATCH_SIZE}); null/không hợp lệ ⇒ mặc định
     * @return số bản tin đã giao cho Kafka producer
     * @throws IllegalStateException có bản tin gửi lỗi (job phải FAIL, không báo "đã gửi 0")
     * @throws FeedConfigException cấu hình không tồn tại hoặc đang tắt
     */
    public long backfill(Long feedConfigId, Integer batchSize, Consumer<String> log) {
        FeedDefinition def = cache.load(feedConfigId)
                .orElseThrow(() -> new FeedConfigException("feedConfig.notFound", String.valueOf(feedConfigId)));
        if (!def.active()) {
            throw new FeedConfigException("feedConfig.backfill.disabled", String.valueOf(feedConfigId));
        }
        int size = batchSize == null || batchSize < 1 ? DEFAULT_BATCH_SIZE : Math.min(batchSize, MAX_BATCH_SIZE);
        long scanned = 0;
        long sent = 0;
        long failed = 0;
        String after = null;
        boolean more = true;
        while (more) {
            List<String> keys = reader.scanKeys(def, after, size);
            more = !keys.isEmpty();
            if (more) {
                FeedService.Outcome out = feedService.publishKeysWithStats(def, keys, Set.of());
                sent += out.sent();
                failed += out.failed();
                scanned += keys.size();
                after = keys.getLast();
                log.accept("Feed " + def.targetTable() + ": đã quét " + scanned + " bản ghi, đã gửi " + sent + ", lỗi " + failed);
                more = keys.size() >= size;
            }
        }
        if (failed > 0) {
            // N2: KHÔNG báo thành công khi có bản tin gửi lỗi (vd thiếu connection dwh, Kafka sập, quá cỡ)
            throw new IllegalStateException("Nạp lần đầu feed " + feedConfigId + " (" + def.targetTable() + "): " + failed
                    + " bản tin gửi lỗi trên " + scanned + " bản ghi quét (đã gửi " + sent + ") — xem FEED_FALLBACK, chạy lại sau khi khắc phục");
        }
        return sent;
    }
}
