package com.fis.notify.service;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.slf4j.MDC;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import com.fis.core.constants.RequestLoggingConstants;
import com.fis.core.helper.MessageHelper;
import com.fis.notify.config.properties.NotifyProperties;
import com.fis.notify.document.NotifySendLog;
import com.fis.notify.entity.NtfTemplate;
import com.fis.notify.model.enums.NotifySendStatus;
import com.fis.notify.sender.NotifySender;
import com.fis.notify.sender.NotifySenderRegistry;
import com.fis.notify.sender.SendContext;
import com.fis.notify.sender.SendOutcome;

import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * MỘT cơ chế gửi lại cho cả hai đường (2026-10-14):
 * <ul>
 *   <li><b>Tự động</b> — {@code NotifyRetryJob} gọi {@link #retryDue()}: lấy các dòng {@code RETRYING} tới hạn.</li>
 *   <li><b>Bấm tay</b> — {@code POST /notify-send-log/{id}/resend}: dòng {@code FAILED} được cấp thêm 1 lượt.</li>
 * </ul>
 * Cả hai cùng đi {@link #attempt}: gửi lại ĐÚNG nội dung đã render lưu trong dòng log (không render lại —
 * template có thể đã sửa), cập nhật CHÍNH dòng đó ({@code attemptCount}+1, {@code attemptHistory}) và áp
 * {@link NotifyRetryPolicy}.
 *
 * <p><b>Nhận dòng bằng {@code findAndModify}</b> (đổi {@code nextRetryAt} sang mốc "đang giữ" ngay trong lệnh
 * tìm) nên 2 instance / 2 người bấm cùng lúc không gửi trùng. Instance chết giữa chừng thì dòng được nhặt lại
 * sau {@code notify.retry.lease}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotifyResendService {

    private static final String F_ID = "_id";
    private static final String F_STATUS = "status";
    private static final String F_NEXT_RETRY_AT = "nextRetryAt";

    private final MongoTemplate mongo;
    private final NotifySenderRegistry senderRegistry;
    private final NotifyProperties properties;
    private final MessageHelper messageHelper;

    /** Gửi lại các dòng {@code RETRYING} đã tới hạn, tối đa {@code notify.retry.batch-size} dòng/lượt quét. */
    public int retryDue() {
        int done = 0;
        int batch = properties.getRetry().getBatchSize();
        while (done < batch) {
            Instant now = Instant.now();
            NotifySendLog row = claim(query(where(F_STATUS).is(NotifySendStatus.RETRYING.name())
                    .and(F_NEXT_RETRY_AT).lte(now)).with(Sort.by(F_NEXT_RETRY_AT)), now);
            if (row == null) {
                break;
            }
            attempt(row, null);
            done++;
        }
        return done;
    }

    /**
     * Gửi lại tay MỘT dòng {@code FAILED} (EMAIL/SMS/MOBILE, có nội dung đã render): cấp thêm đúng 1 lượt,
     * gửi ngay, trả dòng đã cập nhật. Lượt này lỗi tạm thời cũng KHÔNG tự xếp lịch tiếp — bấm lại nếu cần.
     */
    public NotifySendLog resend(String id, String username) {
        Instant now = Instant.now();
        NotifySendLog row = claim(query(where(F_ID).is(id)
                .and(F_STATUS).is(NotifySendStatus.FAILED.name())
                .and("channelCode").in(NotifyRetryPolicy.RETRY_CHANNELS)
                .and("renderedBody").ne(null)), now);
        if (row == null) {
            boolean exists = mongo.exists(query(where(F_ID).is(id)), NotifySendLog.class);
            throw new ValidationException(messageHelper.getMessage(
                    exists ? "notifySendLog.resend.notAllowed" : "notifySendLog.notFound"));
        }
        int done = row.getAttemptCount() == null ? 1 : row.getAttemptCount();
        row.setMaxAttempts(done + 1);
        if (row.getRetryIntervalSec() == null) {
            row.setRetryIntervalSec(NotifyRetryPolicy.DEFAULT_INTERVAL_SEC);
        }
        log.info("Gửi lại tay lượt {} ({} → {}) theo yêu cầu của {}", id, row.getChannelCode(), row.getRecipient(),
                username);
        return attempt(row, username);
    }

    /**
     * Nhận một dòng: đổi trạng thái sang {@code RETRYING} và dời {@code nextRetryAt} tới hết hạn giữ, trong
     * CÙNG một lệnh Mongo. Trả {@code null} nếu không còn dòng khớp.
     */
    private NotifySendLog claim(Query q, Instant now) {
        Update u = new Update()
                .set(F_STATUS, NotifySendStatus.RETRYING.name())
                .set(F_NEXT_RETRY_AT, now.plus(properties.getRetry().getLease()));
        return mongo.findAndModify(q, u, FindAndModifyOptions.options().returnNew(true), NotifySendLog.class);
    }

    NotifySendLog attempt(NotifySendLog row, String by) {
        Instant now = Instant.now();
        List<NotifySendLog.Attempt> history = row.getAttemptHistory() == null
                ? new ArrayList<>() : new ArrayList<>(row.getAttemptHistory());
        history.add(new NotifySendLog.Attempt(
                row.getLastAttemptAt() != null ? row.getLastAttemptAt() : row.getCreatedAt(),
                NotifySendStatus.FAILED.name(), row.getErrorMessage(), row.getLastAttemptBy()));
        row.setAttemptHistory(history);
        row.setLastAttemptBy(by);
        row.setAttemptCount((row.getAttemptCount() == null ? 1 : row.getAttemptCount()) + 1);

        String previousRequestId = MDC.get(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE);
        // SMS gắn X-Request-Id từ MDC: giữ requestId gốc để lượt gửi lại nối được với log HTTP cùng dòng.
        if (row.getRequestId() != null) {
            MDC.put(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE, row.getRequestId());
        }
        SendOutcome outcome;
        try {
            outcome = send(row);
        } finally {
            restore(previousRequestId);
        }
        NotifyRetryPolicy.apply(row, outcome, now);
        mongo.save(row);
        log.info("Gửi lại lượt {} lần {}/{}: {}{}", row.getId(), row.getAttemptCount(), row.getMaxAttempts(),
                row.getStatus(), row.getErrorMessage() == null ? "" : " — " + row.getErrorMessage());
        return row;
    }

    private SendOutcome send(NotifySendLog row) {
        Optional<NotifySender> sender = senderRegistry.find(row.getChannelCode());
        if (sender.isEmpty()) {
            return SendOutcome.failed("Kênh '" + row.getChannelCode() + "' không có bộ gửi nào");
        }
        try {
            return sender.get().send(toContext(row));
        } catch (RuntimeException ex) {
            log.error("Bộ gửi kênh {} ném exception khi gửi lại {}: {}", row.getChannelCode(), row.getId(),
                    ex.getMessage(), ex);
            return SendOutcome.failed("Bộ gửi lỗi không mong đợi: " + ex.getMessage());
        }
    }

    /**
     * Dựng lại ngữ cảnh gửi TỪ dòng log. Template dựng tạm từ các khoá đã lưu (đường gửi SMS, phân hệ cho
     * MOBILE) — không tra Oracle: gửi lại phải đi đúng đường của lượt đầu kể cả khi template đã sửa/ngừng.
     */
    static SendContext toContext(NotifySendLog row) {
        NtfTemplate template = new NtfTemplate();
        template.setId(row.getTemplateId());
        template.setOrgUnitCode(row.getOrgUnitCode());
        template.setModuleCode(row.getModuleCode());
        template.setChannelCode(row.getChannelCode());
        template.setSenderCode(row.getSenderCode());
        template.setContentType(row.getContentType());
        return SendContext.builder()
                .recipient(row.getRecipient())
                .recipientType(row.getRecipientType())
                .title(row.getRenderedTitle())
                .body(row.getRenderedBody())
                .contentType(row.getContentType())
                .template(template)
                .variables(row.getVariables())
                .extra(row.getExtra())
                .link(row.getLink())
                .correlationId(row.getCorrelationId())
                .build();
    }

    private static void restore(String previousRequestId) {
        if (previousRequestId == null) {
            MDC.remove(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE);
        } else {
            MDC.put(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE, previousRequestId);
        }
    }
}
