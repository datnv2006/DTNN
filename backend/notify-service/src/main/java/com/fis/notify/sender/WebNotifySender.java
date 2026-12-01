package com.fis.notify.sender;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.fis.notify.service.InboxStreamService;
import com.fis.notify.service.NotifyClientAppRouter;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Kênh WEB — hộp thư trong ứng dụng.
 *
 * <p><b>Bản thân dòng {@code notify_send_log} LÀ thông báo trong hộp thư</b>, không có collection
 * thứ hai. Engine ghi log gửi cho mọi kênh; với kênh WEB thì dòng đó vừa là vết gửi vừa là nội
 * dung người nhận đọc ({@code readAt} đánh dấu đã đọc). Tách thành hai collection thì phải đồng bộ
 * hai bên và sẽ lệch.
 *
 * <p>Vì vậy lớp này KHÔNG ghi gì: nó chỉ đẩy SSE cho tab đang mở. Việc ghi do engine làm SAU khi
 * gọi bộ gửi — nên {@code push} ở đây gửi trước khi document có id. Cố ý: SSE chỉ để hiện
 * ngay ("có thông báo mới"), FE lấy danh sách thật qua {@code POST /inbox/search}.
 *
 * <p><b>Luôn trả {@code SENT} khi có username</b>, kể cả khi người nhận không mở tab nào. Đó là
 * đúng nghĩa: thông báo đã vào hộp thư, người nhận đọc lúc nào cũng thấy. Coi "không có tab" là
 * thất bại thì màn tra log sẽ đầy dòng FAILED cho những thông báo hoàn toàn bình thường.
 *
 * @since 2026-09-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WebNotifySender implements NotifySender {

    public static final String CHANNEL = "WEB";

    private static final String RECIPIENT_TYPE_USERNAME = "USERNAME";

    private final InboxStreamService streamService;
    private final NotifyClientAppRouter appRouter;

    @Override
    public String channelCode() {
        return CHANNEL;
    }

    @Override
    public SendOutcome send(SendContext ctx) {
        String username = ctx.getRecipient();
        if (!StringUtils.hasText(username)) {
            return SendOutcome.noAddress("Thiếu định danh người nhận cho kênh WEB");
        }
        // Hộp thư khoá theo định danh người dùng. Truyền email hay số điện thoại vào đây thì dòng
        // vẫn ghi được nhưng người nhận sẽ không bao giờ thấy — hộp thư của họ khoá theo username.
        // CHỈ nhận USERNAME. Hộp thư khoá theo `preferred_username` của token
        // (InboxController.currentUsername), và KHÔNG có gì trong hệ này ánh xạ USERCODE sang
        // username. Nhận USERCODE thì dòng log ghi SENT mà người nhận không bao giờ thấy — đúng
        // kiểu "log nói dối" mà cả engine được dựng để không xảy ra.
        String type = ctx.getRecipientType();
        if (!RECIPIENT_TYPE_USERNAME.equals(type)) {
            return SendOutcome.noAddress("Kênh WEB chỉ nhận recipientType=USERNAME, nhận được '"
                    + type + "'. Hộp thư khoá theo preferred_username của token và không có ánh xạ"
                    + " từ USERCODE sang username -> người nhận sẽ không bao giờ thấy thông báo này.");
        }

        // Hộp thư theo ỨNG DỤNG (14/10/2026): phân hệ phải có ít nhất 1 app WEB đang dùng, không thì không web
        // nào hiển thị được -> NO_ADDRESS (như MOBILE), không ghi SENT "nói dối".
        String module = ctx.getTemplate().getModuleCode();
        List<NotifyClientAppRouter.Route> apps = appRouter.activeApps(CHANNEL, module);
        if (apps.isEmpty()) {
            return SendOutcome.noAddress("Phân hệ " + module + " chưa khai app WEB nào (màn Ứng dụng nhận thông báo)"
                    + " — không web nào hiển thị thông báo này");
        }
        for (NotifyClientAppRouter.Route app : apps) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("eventCode", ctx.getTemplate().getEventCode());
            payload.put("moduleCode", module);
            payload.put("title", ctx.getTitle());
            payload.put("body", ctx.getBody());
            payload.put("contentType", ctx.getContentType());
            payload.put("correlationId", ctx.getCorrelationId());
            // Link lưu TƯƠNG ĐỐI; mỗi web nhận bản ghép địa chỉ gốc của chính nó.
            payload.put("link", NotifyClientAppRouter.join(app.baseUrl(), ctx.getLink()));
            streamService.push(app.appCode(), username, payload);
        }
        return SendOutcome.sent();
    }
}
