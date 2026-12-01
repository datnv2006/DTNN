package com.fis.notify.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.notify.document.NotifySendLog;
import com.fis.notify.dto.InboxItemDto;
import com.fis.notify.model.request.NotifySendLogFilterRequest;

/**
 * Tra cứu {@code notify_send_log}. Hai đường dùng KHÁC NHAU về quyền:
 *
 * <ul>
 *   <li>{@link #search} — màn <b>quản trị</b>: xem log gửi của MỌI người. Route phải được siết ở
 *       gateway; nội dung trả về gồm cả nội dung đã render (có thể chứa dữ liệu cá nhân).</li>
 *   <li>{@link #inbox} / {@link #unreadCount} / {@link #markRead} — <b>hộp thư của chính mình</b>:
 *       bắt buộc lọc theo người đang đăng nhập, không lấy từ filter của client.</li>
 * </ul>
 *
 * @since 2026-09-10
 */
public interface NotifySendLogQueryService {

    /** Màn quản trị — mọi người nhận, mọi kênh. */
    PageableResponse<NotifySendLog> search(SearchRequest<NotifySendLogFilterRequest> request);

    /**
     * Hộp thư kênh WEB của {@code username}. {@code recipient}/{@code channelCode} trong filter bị bỏ.
     *
     * <p>Trả {@code InboxItemDto}, KHÔNG phải {@code NotifySendLog}: document chứa
     * {@code errorMessage} / {@code providerResponse} / {@code variables} — dữ liệu vận hành,
     * không có lý do gì để người nhận thông báo thấy.
     */
    PageableResponse<InboxItemDto> inbox(SearchRequest<NotifySendLogFilterRequest> request, String username,
                                         NotifyClientAppRouter.WebApp app);

    /** Số thông báo WEB chưa đọc của {@code username} trên app {@code app} — cho badge. */
    long unreadCount(String username, NotifyClientAppRouter.WebApp app);

    /**
     * Đánh dấu đã đọc.
     *
     * @return {@code false} nếu không có thông báo đó CHO {@code username} (không tồn tại, hoặc là
     *         của người khác) — hai trường hợp trả về giống nhau, cố ý: phân biệt được nghĩa là
     *         dò được id thông báo của người khác có tồn tại hay không.
     */
    boolean markRead(String id, String username);
}
