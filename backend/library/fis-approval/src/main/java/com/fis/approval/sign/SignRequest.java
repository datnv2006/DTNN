package com.fis.approval.sign;

import lombok.Builder;
import lombok.Data;

/** Đầu vào của một lượt ký. */
@Data
@Builder
public class SignRequest {

    /** Khoá object ĐẦY ĐỦ của bản hiện hành cần ký lên. */
    private String objectKey;

    /** Bảng chủ + id hồ sơ ({@code DOC_SIGNATURE.OWNER_TABLE/OWNER_ID}) — đặt tên object mới, ghi log. */
    private String ownerTable;
    private Long ownerId;
    /** Mã / số hiệu hồ sơ — chỉ để log. */
    private String displayCode;

    private String signRole;
    private Integer signOrder;
    private String username;
    private String signerName;
    private String position;

    /**
     * Vị trí ký: chuỗi in ở chân ký của bước đang ký. Lấy từ tên bước BPMN ({@code userTask name})
     * — luồng duyệt tự biết đang ở bước nào, API ký chỉ nhận vị trí.
     */
    private String anchorText;

    /** USB / HSM / REMOTE — do SA chốt; hiện chưa dùng tới. */
    private String certType;
}
