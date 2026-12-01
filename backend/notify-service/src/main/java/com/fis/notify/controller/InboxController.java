package com.fis.notify.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.notify.model.request.NotifySendLogFilterRequest;
import com.fis.notify.service.InboxStreamService;
import com.fis.notify.service.NotifyClientAppRouter;
import com.fis.notify.service.NotifySendLogQueryService;
import com.fis.security.util.SecurityUtils;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;

/**
 * Hộp thư thông báo trong ứng dụng (kênh WEB). URL cuối: {@code /notify/api/inbox/**}.
 *
 * <p><b>Mọi endpoint ở đây chỉ thao tác trên thông báo của CHÍNH người đang đăng nhập.</b>
 * {@code recipient} không bao giờ lấy từ request — luôn lấy từ token.
 *
 * <p><b>Riêng {@code GET /inbox/stream} nằm trong whitelist bảo mật</b> vì {@code EventSource} của
 * trình duyệt không gắn được header {@code Authorization}. Nó tự xác thực bằng vé một lần lấy từ
 * {@code POST /inbox/stream-ticket} — xem {@link InboxStreamService}. Bỏ phần kiểm vé đi là mở cho
 * bất kỳ ai đọc thông báo của người khác.
 *
 * @since 2026-09-10
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/inbox")
@Tag(name = "InboxController", description = "Hộp thư thông báo trong ứng dụng (kênh WEB) + SSE đẩy realtime")
public class InboxController {

    private final NotifySendLogQueryService queryService;
    private final InboxStreamService streamService;
    private final NotifyClientAppRouter appRouter;

    @Operation(summary = "Danh sách thông báo của tôi",
            description = "`recipient` và `channelCode` trong filter bị BỎ QUA — luôn lọc theo người "
                    + "đang đăng nhập, kênh WEB, và CHỈ các phân hệ app WEB `appCode` phục vụ (bắt buộc).")
    @PostMapping("/search")
    public ResponseEntity<Object> search(@RequestParam String appCode,
                                         @RequestBody SearchRequest<NotifySendLogFilterRequest> request) {
        String username = currentUsername();
        if (username == null) {
            return unauthorized();
        }
        return ResponseBuilder.ok(queryService.inbox(request, username, webApp(appCode)));
    }

    @Operation(summary = "Số thông báo chưa đọc")
    @GetMapping("/unread-count")
    public ResponseEntity<Object> unreadCount(@RequestParam String appCode) {
        String username = currentUsername();
        if (username == null) {
            return unauthorized();
        }
        return ResponseBuilder.ok(Map.of("unreadCount", queryService.unreadCount(username, webApp(appCode))));
    }

    @Operation(summary = "Đánh dấu đã đọc",
            description = "Trả `false` nếu thông báo không tồn tại HOẶC không phải của mình — hai "
                    + "trường hợp cố ý không phân biệt.")
    @PostMapping("/{id}/read")
    public ResponseEntity<Object> markRead(@PathVariable String id) {
        String username = currentUsername();
        if (username == null) {
            return unauthorized();
        }
        return ResponseBuilder.ok(Map.of("updated", queryService.markRead(id, username)));
    }

    @Operation(summary = "Lấy vé mở SSE",
            description = "Vé sống 30 giây và dùng MỘT LẦN. FE gọi endpoint này (có Bearer) rồi mở "
                    + "`GET /inbox/stream?ticket=...`. Nối lại sau khi đứt phải lấy vé mới.")
    @PostMapping("/stream-ticket")
    public ResponseEntity<Object> streamTicket(@RequestParam String appCode) {
        String username = currentUsername();
        if (username == null) {
            return unauthorized();
        }
        NotifyClientAppRouter.WebApp app = webApp(appCode);
        return ResponseBuilder.ok(Map.of("ticket", streamService.issueTicket(app.route().appCode(), username)));
    }

    /**
     * Mở kết nối SSE.
     *
     * <p>KHÔNG bọc bằng {@code ResponseBuilder}: đây là stream, không phải response JSON một lần.
     *
     * <p>Vé sai/hết hạn/đã dùng → 401. Cố ý không nói rõ là "sai" hay "hết hạn": vé là bí mật
     * ngắn hạn, phân biệt được là giúp dò.
     */
    @Operation(summary = "Stream thông báo realtime (SSE)",
            description = "Endpoint DUY NHẤT của service này không dùng Bearer — xác thực bằng vé một "
                    + "lần ở query param `ticket`. Có nhịp giữ kết nối 20s.")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> stream(@RequestParam("ticket") String ticket) {
        InboxStreamService.Subscriber subscriber = streamService.consumeTicket(ticket);
        if (subscriber == null) {
            return ResponseEntity.status(401).build();
        }
        return ResponseEntity.ok(streamService.subscribe(subscriber));
    }

    /**
     * App WEB đang dùng có mã {@code appCode} — hộp thư mỗi web chỉ hiện phân hệ của nó (14/10/2026). Sai mã,
     * app đã ngừng, hoặc app MOBILE ⇒ 400 nói rõ, không trả hộp thư rỗng im lặng.
     */
    private NotifyClientAppRouter.WebApp webApp(String appCode) {
        return appRouter.activeWebApp(appCode).orElseThrow(() -> new ValidationException(
                "appCode '" + appCode + "' không phải app WEB đang dùng (màn Ứng dụng nhận thông báo)"));
    }

    /**
     * Người đang đăng nhập, hoặc {@code null} nếu request KHÔNG có token.
     *
     * <p>Dùng {@code preferred_username} của token — CÙNG giá trị mà bên phát sự kiện truyền vào
     * {@code NotifyRequest.recipients} khi {@code recipientType=USERNAME}. Lệch hai bên là người
     * nhận không thấy thông báo trong hộp thư của mình, mà log gửi vẫn báo SENT.
     *
     * <p>⚠️ <b>Có thể là {@code null}.</b> {@code backend.security.require-authentication=false}
     * (authorization là việc của gateway) nên request không token VẪN vào tới đây. Mọi nơi gọi
     * phải trả 401 — bỏ trống thì query thành {@code {recipient: null}}, mà Mongo coi
     * {@code null} là khớp cả document THIẾU field, tức là đọc được những dòng
     * {@code NO_ADDRESS} (vẫn chứa nội dung đã render) của người khác.
     */
    private String currentUsername() {
        String username = SecurityUtils.getUsername();
        return StringUtils.hasText(username) ? username : null;
    }

    /**
     * 401 rỗng — cố ý KHÔNG dùng {@code ResponseBuilder}: đây không phải kết quả nghiệp vụ, và
     * không nói gì thêm để không thành công cụ dò.
     */
    private static ResponseEntity<Object> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }
}
