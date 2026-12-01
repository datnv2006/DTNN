package com.business.common.model.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

/**
 * Sự kiện "chứng từ vừa bị Hủy": {@code config-engine-service} phát sau khi giao dịch hủy commit, các service khác
 * (hiện là {@code inventory-service} — chuyển Thẻ kho của phiếu sang Đã hủy, the-kho.md §Hủy phiếu) nhận để làm việc
 * của mình mà không phải quét DB.
 *
 * <p>Là JSON thuần trên Kafka (không header {@code __TypeId__}); key bản tin = {@code DOC_HEADER:<docHeaderId>} nên
 * mọi sự kiện của một chứng từ vào cùng partition. Mang kèm lý do hủy để bên nhận ghi lại, không phải đọc DB.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocCancelledEvent implements Serializable {

    @Serial
    private static final long serialVersionUID = 5130876942011438806L;

    /** Topic phát sự kiện. */
    public static final String TOPIC = "dtnn.doc.cancelled";

    /** Tên connection Kafka ({@code messaging.kafka.<tên>}) ở cả bên phát và bên nhận. */
    public static final String CONNECTION = "docevent";

    private Long docHeaderId;
    private String direction;
    private String docNo;
    private String docTypeCode;
    private String cancelReason;
}
