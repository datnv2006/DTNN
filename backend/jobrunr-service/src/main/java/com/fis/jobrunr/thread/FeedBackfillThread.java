package com.fis.jobrunr.thread;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.feed.model.FeedConfigException;
import com.fis.feed.service.FeedBackfillService;
import com.fis.jobrunr.base.BaseThread;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Nạp lần đầu dữ liệu sang Kho dữ liệu dùng chung (Kafka): quét khoá bản ghi nguồn của từng cấu hình
 * ({@code FEED_CONFIG}) theo lô, {@code ORDER BY} khoá, rồi ráp + đẩy bằng CÙNG hàm với listener
 * ({@link FeedBackfillService}). Chạy lại được — Kho upsert theo {@code khoa_nguon}.
 *
 * <pre>{@code
 * {"feedConfigIds": [1, 2], "batchSize": 500}
 * }</pre>
 *
 * <p>Params strict: khoá lạ/gõ sai bị báo lỗi ngay. {@code feedConfigIds} bắt buộc, không rỗng; {@code batchSize}
 * 1..{@value FeedBackfillService#MAX_BATCH_SIZE} (mặc định {@value FeedBackfillService#DEFAULT_BATCH_SIZE}).
 * Cấu hình đang tắt ({@code STATUS=0}) bị từ chối. Một cấu hình lỗi không chặn các cấu hình còn lại; cuối cùng job
 * báo fail nếu có cấu hình lỗi. Không phụ thuộc cờ {@code feed.enabled}.</p>
 */
@Slf4j
@Component
@Scope("prototype")
public class FeedBackfillThread extends BaseThread {

    static final int MAX_CONFIGS = 200;

    private final FeedBackfillService backfillService;
    /** Bản strict: khoá lạ/gõ sai trong params báo lỗi ngay, không lặng lẽ bỏ qua. */
    private final ObjectMapper strictMapper;

    public FeedBackfillThread(FeedBackfillService backfillService, ObjectMapper objectMapper) {
        this.backfillService = backfillService;
        this.strictMapper = objectMapper.copy().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    @Override
    public void run() {
        BackfillConfig config = strictMapper.convertValue(params, BackfillConfig.class);
        List<Long> ids = distinctIds(config);
        if (config.batchSize() != null && (config.batchSize() < 1 || config.batchSize() > FeedBackfillService.MAX_BATCH_SIZE)) {
            throw new IllegalArgumentException("'batchSize' phải trong khoảng 1.." + FeedBackfillService.MAX_BATCH_SIZE);
        }
        List<Long> failed = new ArrayList<>();
        for (Long id : ids) {
            try {
                long sent = backfillService.backfill(id, config.batchSize(), msg -> logger.info(msg));
                logger.info("Nạp lần đầu feed {}: đã gửi {} bản tin", id, sent);
            } catch (RuntimeException ex) {
                // Một cấu hình lỗi không được chặn các cấu hình còn lại; gom lỗi, báo job fail ở cuối.
                logger.error("Nạp lần đầu feed {} thất bại: {}", id, describe(ex), ex);
                failed.add(id);
            }
        }
        if (!failed.isEmpty()) {
            throw new IllegalStateException("Nạp lần đầu thất bại ở các cấu hình feed: " + failed);
        }
    }

    /** Lỗi cấu hình feed mang message key ⇒ dịch qua message bundle (không in key thô); lỗi khác giữ nguyên thông điệp. */
    private String describe(RuntimeException ex) {
        if (ex instanceof FeedConfigException fce) {
            String text = getMessage(fce.getMessageKey(), fce.getArgs());
            return text == null || text.isBlank() ? ex.getMessage() : text;
        }
        return ex.getMessage();
    }

    private static List<Long> distinctIds(BackfillConfig config) {
        if (config.feedConfigIds() == null || config.feedConfigIds().isEmpty()) {
            throw new IllegalArgumentException("Tham số 'feedConfigIds' phải có ít nhất một id cấu hình");
        }
        if (config.feedConfigIds().stream().anyMatch(java.util.Objects::isNull)) {
            throw new IllegalArgumentException("'feedConfigIds' không được chứa giá trị null");
        }
        List<Long> ids = new ArrayList<>(new LinkedHashSet<>(config.feedConfigIds()));
        if (ids.size() > MAX_CONFIGS) {
            throw new IllegalArgumentException("'feedConfigIds' tối đa " + MAX_CONFIGS + " cấu hình");
        }
        return ids;
    }

    record BackfillConfig(List<Long> feedConfigIds, Integer batchSize) {
    }
}
