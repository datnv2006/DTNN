package com.fis.notify.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fis.common.model.request.SearchRequest;
import com.fis.core.http.ResponseBuilder;
import com.fis.notify.model.request.NotifySendLogFilterRequest;
import com.fis.notify.service.NotifyResendService;
import com.fis.notify.service.NotifySendLogQueryService;
import com.fis.security.util.SecurityUtils;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Màn tra cứu log gửi thông báo. URL cuối: {@code /notify/api/notify-send-log/**}
 * (gateway {@code StripPrefix=1} + {@code context-path=/api}) — KHÔNG lặp prefix {@code /api}.
 *
 * <p>⚠️ <b>Đây là màn QUẢN TRỊ — trả log gửi của MỌI người</b>, gồm cả nội dung đã render (có thể
 * chứa họ tên, số hồ sơ, số điện thoại). Route {@code /notify/api/notify-send-log/**} phải được
 * siết ở gateway, chỉ mở cho nhóm quản trị. Hộp thư của từng người là {@code InboxController},
 * endpoint khác, luôn lọc theo người đang đăng nhập.
 *
 * <p>{@code backend.yml} đã loại đường dẫn này khỏi Logbook ({@code predicate.exclude}): mỗi lượt
 * tra cứu trả về chính nội dung log, không loại ra thì log lại sinh log.
 *
 * @since 2026-09-10
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/notify-send-log")
@Tag(name = "NotifySendLogController", description = "Tra cứu log gửi thông báo (email/SMS/web/mobile)")
public class NotifySendLogController {

    private final NotifySendLogQueryService queryService;
    private final NotifyResendService resendService;

    @Operation(summary = "Tra cứu log gửi",
            description = "Lọc theo sự kiện/đơn vị/phân hệ/kênh/người nhận/trạng thái/khoảng thời gian. "
                    + "`errorOnly=true` lấy mọi lượt KHÔNG thành công (5 trạng thái lỗi) — nhanh hơn "
                    + "chọn lần lượt từng trạng thái.")
    @PostMapping("/search")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<NotifySendLogFilterRequest> request) {
        return ResponseBuilder.ok(queryService.search(request));
    }

    @Operation(summary = "Gửi lại một lượt lỗi",
            description = "Chỉ lượt FAILED của EMAIL/SMS/MOBILE có nội dung đã render. Gửi NGAY đúng nội dung cũ, cập "
                    + "nhật chính dòng log (attemptCount+1, attemptHistory). Cùng cơ chế với job gửi lại tự động.")
    @PostMapping("/{id}/resend")
    public ResponseEntity<Object> resend(@PathVariable String id) {
        return ResponseBuilder.ok(resendService.resend(id, SecurityUtils.getUsername()));
    }
}
