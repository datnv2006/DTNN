package com.fis.notify.service;

import java.time.Instant;
import java.util.Set;

import com.fis.notify.document.NotifySendLog;
import com.fis.notify.entity.NtfTemplate;
import com.fis.notify.model.enums.NotifySendStatus;
import com.fis.notify.sender.SendOutcome;

/**
 * Luật gửi lại DÙNG CHUNG cho lượt gửi đầu (engine), job gửi lại tự động và nút "Gửi lại" ở màn log
 * (2026-10-14).
 *
 * <ul>
 *   <li>Chỉ gửi lại lỗi TẠM THỜI ({@link SendOutcome#isRetryable()}) của EMAIL/SMS/MOBILE. WEB ghi hộp thư
 *       nội bộ — không có lỗi tạm thời để chờ.</li>
 *   <li>Tối đa {@code 1 + NTF_TEMPLATE.RETRY_NUMBER} lượt; cách nhau CỐ ĐỊNH {@code RETRY_INTERVAL_SEC} giây.
 *       Hai giá trị được chụp vào dòng log lúc gửi lần đầu — sửa template sau đó không đổi lịch đang chạy.</li>
 *   <li>Còn lượt ⇒ {@code RETRYING} + {@code nextRetryAt}; hết lượt hoặc lỗi không tạm thời ⇒ trạng thái thật
 *       của lượt cuối ({@code FAILED}/{@code NO_ADDRESS}...).</li>
 * </ul>
 *
 * <p>SMS còn một tầng thử NHANH bên trong fis-integration ({@code ITG_ENDPOINT.RETRY}, cỡ giây) cho lỗi
 * mạng — tầng đó nằm trong MỘT lượt ở đây. Muốn chỉ dùng một tầng thì đặt {@code RETRY=1} ở điểm kết nối.
 */
public final class NotifyRetryPolicy {

    public static final int DEFAULT_RETRY_NUMBER = 3;
    public static final int DEFAULT_INTERVAL_SEC = 60;
    public static final Set<String> RETRY_CHANNELS = Set.of("EMAIL", "SMS", "MOBILE");

    private NotifyRetryPolicy() {
    }

    /** Số lượt tối đa của template: lần đầu + RETRY_NUMBER (NULL = 3, âm = 0). */
    public static int maxAttempts(NtfTemplate template) {
        Integer n = template == null ? null : template.getRetryNumber();
        return 1 + Math.max(0, n == null ? DEFAULT_RETRY_NUMBER : n);
    }

    public static int intervalSec(NtfTemplate template) {
        Integer s = template == null ? null : template.getRetryIntervalSec();
        return s == null || s <= 0 ? DEFAULT_INTERVAL_SEC : s;
    }

    /** Lượt gửi đầu: chụp giới hạn của template vào dòng log rồi áp kết quả. */
    public static void firstAttempt(NotifySendLog row, NtfTemplate template, SendOutcome outcome, Instant now) {
        row.setAttemptCount(1);
        row.setMaxAttempts(maxAttempts(template));
        row.setRetryIntervalSec(intervalSec(template));
        apply(row, outcome, now);
    }

    /**
     * Áp kết quả MỘT lượt vào dòng log ({@code attemptCount} đã tính cả lượt này): trạng thái, lý do,
     * response nhà cung cấp, và lịch gửi lại nếu còn lượt.
     */
    public static void apply(NotifySendLog row, SendOutcome outcome, Instant now) {
        row.setLastAttemptAt(now);
        row.setErrorMessage(outcome.getErrorMessage());
        row.setProviderResponse(outcome.getProviderResponse());
        if (shouldRetry(row, outcome)) {
            int interval = row.getRetryIntervalSec() == null ? DEFAULT_INTERVAL_SEC : row.getRetryIntervalSec();
            row.setStatus(NotifySendStatus.RETRYING.name());
            row.setNextRetryAt(now.plusSeconds(interval));
        } else {
            row.setStatus(outcome.getStatus().name());
            row.setNextRetryAt(null);
        }
    }

    static boolean shouldRetry(NotifySendLog row, SendOutcome outcome) {
        int done = row.getAttemptCount() == null ? 1 : row.getAttemptCount();
        int max = row.getMaxAttempts() == null ? 1 : row.getMaxAttempts();
        return outcome.getStatus() == NotifySendStatus.FAILED
                && outcome.isRetryable()
                && row.getChannelCode() != null
                && RETRY_CHANNELS.contains(row.getChannelCode().toUpperCase())
                && done < max;
    }
}
