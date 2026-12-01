package com.fis.approval.notify;

import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.model.AssignedTask;
import com.fis.approval.engine.SignerDirectory;
import com.fis.messaging.core.MessagePublisher;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Thông báo của luồng ký duyệt — luồng thông báo sẵn có: Kafka topic {@code dtnn.notify.outbound-event} (trước 13/10/2026 là Rabbit queue) → notify-service tra
 * {@code NTF_TEMPLATE} (đơn vị DEFAULT, phân hệ {@link ApprovalTarget#getNotifyModule()}, sự kiện) → gửi từng kênh có mẫu.
 *
 * <ul>
 *   <li>{@link #signRequested}: báo NGƯỜI KÝ khi bước được giao — sự kiện {@link ApprovalTarget#getNotifyEvent()}.</li>
 *   <li>{@link #stepSigned} / {@link #rejected} / {@link #approved}: báo NGƯỜI LẬP ({@link ApprovalTarget#getOwner()},
 *       thiếu thì {@code initiator}) kết quả — sự kiện {@code <PHÂN_HỆ>_STEP_SIGNED|_REJECTED|_APPROVED}.</li>
 * </ul>
 *
 * <p><b>Bật/tắt và nội dung nằm ở cấu hình, không ở code:</b> mỗi sự kiện × phân hệ × kênh là một dòng
 * {@code NTF_TEMPLATE}; tắt bằng {@code STATUS=0} (notify-service ghi {@code NO_TEMPLATE}, không gửi).
 * {@code notifyEvent=null} trên hồ sơ ⇒ phân hệ đó không báo gì cả.</p>
 *
 * <p><b>Không bao giờ ném</b> — mọi lỗi (kể cả dựng payload, tìm bean) chỉ ghi log: thông báo không được làm hỏng
 * việc ký/duyệt. Đang trong transaction thì gửi ở {@code afterCommit}: commit lỗi (chứng từ quay về trạng thái cũ) thì
 * KHÔNG gửi "đã duyệt", và người bấm link không thấy trạng thái chưa kịp ghi.
 *
 * <p>Gửi lỗi chỉ ghi log: thông báo không được làm hỏng việc ký/duyệt. Người nhận trùng người đang thao tác thì không
 * báo. Biến mẫu: {@code code, name, orgName, stepName, senderName, reason} — kèm bí danh {@code reportCode/reportName}
 * cho mẫu báo cáo đã khai trước 08/10 — và toàn bộ {@code notifyExtra} (dạng chuỗi) để {@code LINK_TEMPLATE} dựng
 * đường dẫn mở màn, vì model FreeMarker của notify-service CHỈ lấy {@code variables}, không lấy {@code extra}.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SignRequestNotifier {
    static final String DEFAULT_KAFKA_TOPIC = "dtnn.notify.outbound-event";
    static final String STEP_SIGNED = "_STEP_SIGNED";
    static final String REJECTED = "_REJECTED";
    static final String APPROVED = "_APPROVED";

    private final ObjectProvider<MessagePublisher> publisher;
    /** Tên hiển thị của người thao tác cho biến {@code senderName}; không có bean thì giữ username. */
    private final ObjectProvider<SignerDirectory> signerDirectory;

    /** Topic nhận sự kiện thông báo (cùng topic với {@code POST /notification/send}). */
    @Value("${notification.outbound.kafka-topic:" + DEFAULT_KAFKA_TOPIC + "}")
    private String kafkaTopic = DEFAULT_KAFKA_TOPIC;

    /** Tên connection Kafka ({@code messaging.kafka.<tên>}); trống = connection mặc định. */
    @Value("${notification.outbound.kafka-connection:}")
    private String kafkaConnection = "";

    /** Báo người được giao bước ký. */
    public void signRequested(ApprovalTarget target, AssignedTask task, String sender) {
        publish(target, target.getNotifyEvent(), task.assignee(), sender, task.stepName(), null, task.taskDefKey());
    }

    /** Báo người lập: một bước (chưa phải bước cuối) vừa được ký. */
    public void stepSigned(ApprovalTarget target, String stepKey, String stepName, String signer) {
        publish(target, resultEvent(target, STEP_SIGNED), owner(target), signer, stepName, null, stepKey + ":SIGNED");
    }

    /** Báo người lập: hồ sơ bị từ chối ở bước {@code stepName}. */
    public void rejected(ApprovalTarget target, String stepKey, String stepName, String signer, String reason) {
        publish(target, resultEvent(target, REJECTED), owner(target), signer, stepName, reason, stepKey + ":REJECTED");
    }

    /** Báo người lập: đã ký đủ mọi bước. */
    public void approved(ApprovalTarget target, String stepName, String signer) {
        publish(target, resultEvent(target, APPROVED), owner(target), signer, stepName, null, "APPROVED");
    }

    /** {@code DOC_SIGN_REQUEST} ⇒ {@code DOC_APPROVED}: cùng phân hệ; hồ sơ không báo ({@code notifyEvent=null}) thì null. */
    private static String resultEvent(ApprovalTarget target, String suffix) {
        if (target.getNotifyEvent() == null || target.getNotifyModule() == null || target.getNotifyModule().isBlank()) {
            return null;
        }
        return target.getNotifyModule().trim().toUpperCase() + suffix;
    }

    private static String owner(ApprovalTarget target) {
        return target.getOwner() != null && !target.getOwner().isBlank() ? target.getOwner() : target.getInitiator();
    }

    private void publish(ApprovalTarget target, String eventCode, String recipient, String sender, String stepName,
                         String reason, String correlationSuffix) {
        if (eventCode == null || recipient == null || recipient.isBlank() || recipient.equalsIgnoreCase(sender)) {
            return;
        }
        try {
            Map<String, Object> request = new LinkedHashMap<>();
            request.put("eventCode", eventCode);
            request.put("recipients", List.of(recipient));
            request.put("variables", variables(target, stepName, displayName(sender), reason));
            request.put("extra", extra(target));
            request.put("correlationId", target.businessKey() + ":" + correlationSuffix);
            String businessKey = target.businessKey();
            Runnable send = () -> send(eventCode, target.getDisplayCode(), recipient, businessKey, request);
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        send.run();
                    }
                });
            } else {
                send.run();
            }
        } catch (RuntimeException e) {
            log.warn("Không dựng được thông báo {} ({}) cho {}: {}", eventCode, target.getDisplayCode(), recipient,
                    e.getMessage());
        }
    }

    private void send(String eventCode, String displayCode, String recipient, String businessKey,
                      Map<String, Object> request) {
        try {
            MessagePublisher p = publisher.getIfAvailable();
            if (p == null) {
                log.warn("Không có MessagePublisher — bỏ qua thông báo {} cho {}", eventCode, recipient);
                return;
            }
            // Key = businessKey (không kèm bước): mọi sự kiện của một chứng từ vào cùng partition nên giữ đúng thứ tự.
            // Value = Map → JSON NotifyRequest (không type header).
            if (kafkaConnection != null && !kafkaConnection.isBlank()) {
                p.publishToKafka(kafkaConnection, kafkaTopic, businessKey, request, null);
            } else {
                p.publishToKafka(kafkaTopic, businessKey, request, null);
            }
            log.info("Đã gửi thông báo {} ({}) cho {}", eventCode, displayCode, recipient);
        } catch (RuntimeException e) {
            log.warn("Gửi thông báo {} ({}) cho {} lỗi: {}", eventCode, displayCode, recipient, e.getMessage());
        }
    }

    private static Map<String, Object> variables(ApprovalTarget target, String stepName, String sender, String reason) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("code", text(target.getDisplayCode()));
        v.put("name", text(target.getDisplayName()));
        v.put("reportCode", text(target.getDisplayCode()));
        v.put("reportName", text(target.getDisplayName()));
        v.put("orgName", text(target.getOrgName()));
        v.put("stepName", text(stepName));
        v.put("senderName", text(sender));
        v.put("reason", text(reason));
        if (target.getNotifyExtra() != null) {
            // Chuỗi, không để số: định dạng số của FreeMarker tuỳ cấu hình (có nơi in 1234 thành "1,234") — chuỗi
            // thì link /.../1234 không phụ thuộc cấu hình đó.
            target.getNotifyExtra().forEach((k, val) -> v.putIfAbsent(k, text(val)));
        }
        return v;
    }

    private String displayName(String username) {
        SignerDirectory d = signerDirectory.getIfAvailable();
        String name = d == null || username == null ? null : d.displayName(username);
        return name == null || name.isBlank() ? username : name;
    }

    private static Map<String, Object> extra(ApprovalTarget target) {
        Map<String, Object> extra = new LinkedHashMap<>();
        if (target.getNotifyExtra() != null) {
            extra.putAll(target.getNotifyExtra());
        }
        extra.put("moduleCode", text(target.getNotifyModule()));
        extra.put("ownerTable", target.getOwnerTable());
        extra.put("ownerId", target.getOwnerId());
        return extra;
    }

    /** Mẫu FreeMarker chạy STRICT — biến null là lỗi render, nên luôn gửi chuỗi. */
    private static String text(Object v) {
        return v == null ? "" : String.valueOf(v);
    }
}
