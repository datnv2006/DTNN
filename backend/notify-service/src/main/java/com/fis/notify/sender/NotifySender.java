package com.fis.notify.sender;

/**
 * Một kênh gửi. Mỗi lớp cài đặt phụ trách đúng MỘT mã kênh
 * ({@code AP_DOMAIN TYPE='NOTIFY_CHANNEL'}).
 *
 * <p>Thêm kênh mới = thêm một {@code @Component} cài interface này; {@link NotifySenderRegistry}
 * tự gom theo {@link #channelCode()}, không phải sửa engine.
 *
 * @since 2026-09-10
 */
public interface NotifySender {

    /** Mã kênh lớp này phụ trách: EMAIL / SMS / WEB / MOBILE. */
    String channelCode();

    /**
     * Gửi tới MỘT người nhận.
     *
     * <p><b>KHÔNG được ném exception cho lỗi gửi</b> — trả {@link SendOutcome#failed} kèm lý do
     * đọc được. Xem javadoc {@link SendOutcome}.
     */
    SendOutcome send(SendContext context);
}
