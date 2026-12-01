package com.fis.inventory.listener;

import com.business.common.model.event.DocCancelledEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.inventory.constants.AppConstants;
import com.fis.inventory.service.BinCardService;
import com.fis.messaging.constants.KafkaBeanNames;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Hủy phiếu → Thẻ kho tự chuyển Đã hủy (the-kho.md §Mục đích "Hủy phiếu → thẻ tự chuyển Đã hủy theo"): nhận
 * {@link DocCancelledEvent} do {@code config-engine-service} phát sau khi giao dịch hủy commit, rồi gọi
 * {@link BinCardService#cancelForVoucher}.
 *
 * <p>Nhận mọi chứng từ bị hủy; chứng từ không phải phiếu nhập/xuất thì không có thẻ nào khớp (chiều, số phiếu) nên
 * không làm gì. Nhận trùng an toàn: thẻ đã Đã hủy thì bỏ qua. Lỗi DB/mạng được ném ra để container Kafka thử lại.</p>
 *
 * <p>Consumer chỉ chạy khi {@code BACKGROUND_WORKERS_ENABLED=true} (container deploy) — máy dev mặc định không tham
 * gia group, xem {@code messaging.kafka.docevent.listener.auto-startup} ở backend.yml.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocCancelledKafkaListener {

    /** Container factory (String value) của connection {@link DocCancelledEvent#CONNECTION}. */
    static final String LISTENER_CONTAINER_FACTORY =
            KafkaBeanNames.Prefix.STRING_LISTENER_CONTAINER_FACTORY + DocCancelledEvent.CONNECTION;

    private final BinCardService binCardService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = DocCancelledEvent.TOPIC, containerFactory = LISTENER_CONTAINER_FACTORY)
    public void onMessage(ConsumerRecord<String, String> kafkaRecord) {
        DocCancelledEvent event = parse(kafkaRecord);
        if (event == null || !AppConstants.Direction.hopLe(event.getDirection())
                || !StringUtils.hasText(event.getDocNo())) {
            return;
        }
        int cancelled = binCardService.cancelForVoucher(event.getDirection(), event.getDocNo(),
                event.getCancelReason());
        if (cancelled > 0) {
            log.info("Hủy phiếu {} ({}): đã chuyển {} thẻ kho sang Đã hủy", event.getDocNo(), event.getDirection(),
                    cancelled);
        }
    }

    /** @return sự kiện, hoặc {@code null} nếu payload rỗng/hỏng (ghi log, không thử lại — JSON hỏng thì thử lại cũng hỏng) */
    private DocCancelledEvent parse(ConsumerRecord<String, String> kafkaRecord) {
        String payload = kafkaRecord.value();
        if (!StringUtils.hasText(payload)) {
            log.warn("Hủy thẻ kho theo phiếu: bỏ qua bản tin rỗng (key={})", kafkaRecord.key());
            return null;
        }
        try {
            return objectMapper.readValue(payload, DocCancelledEvent.class);
        } catch (Exception e) {
            log.warn("Hủy thẻ kho theo phiếu: bỏ qua bản tin hỏng (key={}): {}", kafkaRecord.key(), e.getMessage());
            return null;
        }
    }
}
