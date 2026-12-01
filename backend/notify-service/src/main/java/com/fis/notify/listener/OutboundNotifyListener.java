package com.fis.notify.listener;

import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import com.business.common.model.request.NotifyRequest;
import com.fis.core.constants.RequestLoggingConstants;
import com.fis.notify.service.NotifySendService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * <b>DRAIN tạm — xoá ở bản phát hành kế tiếp.</b> Từ 2026-10-13 thông báo đi qua Kafka
 * ({@link OutboundNotifyKafkaListener}); lớp này chỉ còn để đọc nốt bản tin còn sót trong RabbitMQ queue
 * {@code outbound-notify-event} lúc chuyển. Tắt bằng {@code notification.listener.outbound.rabbit-drain-enabled=false}
 * (mặc định bật). Khi queue đã rỗng ở mọi môi trường thì xoá lớp này, khai báo queue trong backend.yml và
 * {@code spring-boot-starter-amqp} ở notify-service.
 *
 * <p>Consumer của RabbitMQ queue {@code outbound-notify-event} — <b>mắt còn thiếu của cả hệ thông
 * báo</b>.
 *
 * <p>Producer đã tồn tại từ trước ở mọi service ({@code POST /notification/send} →
 * {@code common.NotificationServiceImpl}) nhưng chưa ai đọc queue, nên toàn bộ thông báo phát ra
 * chỉ nằm lại trong queue. Lớp này đóng vòng đó.
 *
 * <h2>Chỉ bật ở ĐÚNG MỘT service</h2>
 * <p>{@code notification.listener.outbound.enabled} bật ở notify-service và chỉ ở đây. Bật ở
 * nhiều service thì mỗi service là một consumer của cùng queue → Rabbit chia đều message, mỗi
 * thông báo do một service xử lý, nhưng service khác notify-service KHÔNG có template lẫn bộ gửi
 * → thông báo rơi vào hố mà không ai thấy. Nhiều bản của CÙNG notify-service thì an toàn hơn
 * (cùng code) nhưng xem giới hạn SSE ở {@code InboxStreamService}.
 *
 * <h2>KHÔNG nack, KHÔNG requeue</h2>
 * <p>Mọi lỗi nghiệp vụ đã được {@code NotifySendService} biến thành một dòng
 * {@code notify_send_log} có trạng thái riêng, không ném lên. Nếu để exception bay lên đây thì
 * mặc định của Spring AMQP là requeue → message quay lại queue → xử lý lại ngay → lặp vô hạn với
 * tốc độ tối đa (và nếu lượt trước đã gửi email xong thì người nhận nhận lặp lại). Nên
 * {@link #onMessage} bắt {@code Throwable}: ghi log rồi COI NHƯ ĐÃ XỬ LÝ.
 *
 * <p>Đánh đổi đã biết: một message vỡ (JSON sai hình dạng, lỗi lập trình) sẽ MẤT chứ không vào
 * dead-letter. Chấp nhận vì hiện chưa cấu hình DLQ cho queue này; đổi lại không có nguy cơ gửi
 * trùng và không có nguy cơ vòng lặp nóng. Có DLQ rồi thì đổi thành nack(requeue=false).
 *
 * <h2>requestId đặt ở đây</h2>
 * <p>Thread listener không có servlet request nên MDC rỗng: mọi dòng log của một lượt xử lý sẽ
 * không có gì để nhóm lại với nhau. Sinh một requestId cho mỗi message và đặt vào MDC — nó cũng
 * là giá trị ghi vào {@code notify_send_log.requestId}. Phải {@code remove} trong {@code finally}:
 * thread listener được dùng lại cho message sau, để sót là message sau mang requestId của message
 * trước.
 *
 * @since 2026-09-10
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnExpression("${notification.listener.outbound.enabled:false} "
        + "and ${notification.listener.outbound.rabbit-drain-enabled:true}")
public class OutboundNotifyListener {

    private final NotifySendService sendService;

    @RabbitListener(queues = "${notification.listener.outbound.queue-name:outbound-notify-event}")
    public void onMessage(NotifyRequest request) {
        String requestId = UUID.randomUUID().toString();
        MDC.put(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE, requestId);
        // traceId mang cùng giá trị với requestId (xem RequestLoggingConstants) — đặt cả hai để
        // dòng log của luồng này nhóm được giống như log của một request HTTP.
        MDC.put(RequestLoggingConstants.TRACE_ID, requestId);
        try {
            log.info("Nhận sự kiện thông báo: eventCode={}, kênh={}, {} người nhận, correlationId={}",
                    request.getEventCode(), request.getChannelCodes(),
                    request.getRecipients() == null ? 0 : request.getRecipients().size(),
                    request.getCorrelationId());
            int written = sendService.process(request);
            log.info("Đã xử lý sự kiện {}: ghi {} dòng log gửi", request.getEventCode(), written);
        } catch (Throwable t) {
            // Xem javadoc lớp: KHÔNG để bay lên, không thì Rabbit requeue và lặp vô hạn.
            log.error("Bỏ message thông báo vì lỗi không xử lý được (eventCode={}, correlationId={}): {}",
                    request == null ? null : request.getEventCode(),
                    request == null ? null : request.getCorrelationId(), t.getMessage(), t);
        } finally {
            MDC.remove(RequestLoggingConstants.REQUEST_ID_ATTRIBUTE);
            MDC.remove(RequestLoggingConstants.TRACE_ID);
        }
    }
}
