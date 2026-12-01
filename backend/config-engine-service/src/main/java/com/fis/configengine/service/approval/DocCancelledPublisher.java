package com.fis.configengine.service.approval;

import com.business.common.model.event.DocCancelledEvent;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.messaging.core.MessagePublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Phát {@link DocCancelledEvent} khi chứng từ chuyển Đã hủy — cùng cách {@code SignRequestNotifier} của
 * {@code fis-approval} phát thông báo: đang trong giao dịch thì gửi ở {@code afterCommit} (hủy rollback thì KHÔNG
 * gửi; bên nhận đọc DB bằng giao dịch riêng nên chỉ thấy trạng thái sau commit).
 *
 * <p><b>Không bao giờ ném</b> — gửi lỗi chỉ ghi log, không được làm hỏng việc hủy. Hệ quả: chứng từ đã hủy nhưng
 * sự kiện không đi được thì bên nhận không biết (không có bộ quét bù).</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocCancelledPublisher {

    private final ObjectProvider<MessagePublisher> publisher;

    public void publish(DocHeader doc) {
        try {
            DocCancelledEvent event = DocCancelledEvent.builder()
                    .docHeaderId(doc.getDocHeaderId())
                    .direction(doc.getDirection())
                    .docNo(doc.getDocNo())
                    .docTypeCode(doc.getDocTypeCode())
                    .cancelReason(doc.getCancelReason())
                    .build();
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        send(event);
                    }
                });
            } else {
                send(event);
            }
        } catch (RuntimeException e) {
            log.warn("Không dựng được sự kiện Đã hủy của chứng từ {}: {}", doc.getDocNo(), e.getMessage());
        }
    }

    private void send(DocCancelledEvent event) {
        try {
            MessagePublisher p = publisher.getIfAvailable();
            if (p == null) {
                log.warn("Không có MessagePublisher — bỏ qua sự kiện Đã hủy của chứng từ {}", event.getDocNo());
                return;
            }
            String key = AppConstants.DocOwnerTable.DOC_HEADER + ":" + event.getDocHeaderId();
            p.publishToKafka(DocCancelledEvent.CONNECTION, DocCancelledEvent.TOPIC, key, event, null);
            log.info("Đã gửi sự kiện Đã hủy: {} ({}, id={})", event.getDocNo(), event.getDocTypeCode(),
                    event.getDocHeaderId());
        } catch (RuntimeException e) {
            log.warn("Gửi sự kiện Đã hủy của chứng từ {} lỗi: {}", event.getDocNo(), e.getMessage());
        }
    }
}
