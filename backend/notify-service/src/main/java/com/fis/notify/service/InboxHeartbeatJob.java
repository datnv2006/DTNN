package com.fis.notify.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Gửi nhịp giữ kết nối SSE.
 *
 * <p><b>Vì sao cần:</b> nginx cắt kết nối idle sau 60s mặc định, và một kết nối SSE có thể im
 * hàng giờ nếu người dùng không có thông báo nào. Trình duyệt sẽ tự nối lại — nhưng mỗi lần nối
 * lại là một vé mới, và trong khoảng đứt đó thông báo không hiện ngay (vẫn không mất: nằm ở
 * {@code notify_send_log}).
 *
 * <p>Nhịp {@value #INTERVAL_MS}ms &lt; 60s của nginx. Đổi số này thì phải xem lại cả timeout của
 * nginx, không thì kết nối vẫn bị cắt.
 *
 * <p>{@code @EnableScheduling} đã bật ở {@code fis-core.CoreConfig} — không khai lại.
 *
 * @since 2026-09-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InboxHeartbeatJob {

    /** Phải khớp {@code InboxStreamService.HEARTBEAT_INTERVAL} — hằng ở đây vì @Scheduled cần literal. */
    private static final long INTERVAL_MS = 20_000L;

    private final InboxStreamService streamService;

    @Scheduled(fixedDelay = INTERVAL_MS)
    public void ping() {
        int count = streamService.connectionCount();
        if (count == 0) {
            return;
        }
        streamService.heartbeat();
    }
}
