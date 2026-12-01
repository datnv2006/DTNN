package com.fis.notify.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Quét định kỳ các lượt gửi {@code RETRYING} đã tới hạn — xem {@link NotifyResendService}.
 *
 * <p>{@code @EnableScheduling} đã bật ở {@code fis-core.CoreConfig}. Máy dev chạy notify-service local trỏ
 * Mongo DEV nên tắt bằng {@code NOTIFY_RETRY_ENABLED=false}, không thì cùng gửi lại với bản đã deploy
 * (findAndModify chặn trùng, nhưng lượt gửi đi từ máy dev có thể không tới được gateway nội bộ).
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "notify.retry", name = "enabled", havingValue = "true", matchIfMissing = true)
public class NotifyRetryJob {

    private final NotifyResendService resendService;

    @Scheduled(fixedDelayString = "${notify.retry.poll-interval-ms:10000}", initialDelayString = "30000")
    public void run() {
        try {
            int n = resendService.retryDue();
            if (n > 0) {
                log.info("Job gửi lại: đã xử lý {} lượt", n);
            }
        } catch (RuntimeException ex) {
            // Mongo chết thì lần quét sau thử tiếp; không để exception làm chết luồng scheduler dùng chung.
            log.error("Job gửi lại thông báo lỗi: {}", ex.getMessage(), ex);
        }
    }
}
