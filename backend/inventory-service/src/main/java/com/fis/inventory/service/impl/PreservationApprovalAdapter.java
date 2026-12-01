package com.fis.inventory.service.impl;

import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.sign.DocumentSignerRegistry;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.entity.PreservationBook;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Cầu nối Sổ theo dõi bảo quản ↔ {@code library/fis-approval} (hanx chốt 17/10/2026: sổ ký như quy trình nhập/xuất).
 * Dựng {@link ApprovalTarget} từ entity và áp {@link ApprovalOutcome} ngược lại — KHÔNG tự ghi DB.
 *
 * <p>Quy trình cố định {@code preservation-book.process-key} (BPMN 4 bước: Thủ kho → Trưởng điểm kho → Trưởng phòng
 * KTBQ → Chi cục trưởng). Người ký = vai × cấp của từng bước, leo cây kho từ {@code WAREHOUSE_ID} (nút Ngăn/Lô);
 * người chọn lại riêng cho sổ lưu ở {@code WF_APPROVER_ASSIGNMENT} (popup chọn người ký).</p>
 */
@Component
@RequiredArgsConstructor
public class PreservationApprovalAdapter {

    /** {@code DOC_SIGNATURE.OWNER_TABLE} / {@code DOCUMENT_LINK.OBJECT_TYPE} / tiền tố business key Flowable. */
    public static final String OWNER_TABLE = "PRESERVATION_BOOK";
    public static final String SUBMIT_INTERNAL = "INTERNAL";
    public static final String SUBMIT_EXTERNAL = "EXTERNAL";

    static final String STATUS_PENDING = "ChoDuyet";
    static final String STATUS_APPROVED = "DaDuyet";
    static final String STATUS_REJECTED = "TuChoi";

    /** Chưa có mẫu NTF_TEMPLATE cho sổ ⇒ notify-service ghi NO_TEMPLATE, không gửi; khai mẫu là có thông báo. */
    static final String NOTIFY_EVENT = "PRESERVATION_BOOK_SIGN_REQUEST";
    static final String NOTIFY_MODULE = "PRESERVATION_BOOK";
    private static final String DISPLAY_NAME = "Sổ theo dõi bảo quản";

    private final DocumentSignerRegistry signerRegistry;

    @Value("${preservation-book.process-key:so-bq-ky-4-buoc}")
    private String processKey;

    public String processKey() {
        return processKey;
    }

    public ApprovalTarget target(PreservationBook entity) {
        String fileKey = entity.getCurrentFileKey();
        return ApprovalTarget.builder()
                .ownerTable(OWNER_TABLE)
                .ownerId(entity.getBookId())
                .processKey(processKey)
                .orgId(entity.getWarehouseId())
                .initiator(currentUsername(entity))
                // Người nhận thông báo kết quả ký: người LẬP sổ, không phải người đang Phê duyệt/Từ chối.
                .owner(entity.getCreatedBy())
                .fileKey(fileKey)
                .signMode(fileKey == null ? null : signerRegistry.defaultMode().name())
                .displayCode(entity.getBookNo() == null ? String.valueOf(entity.getBookId()) : entity.getBookNo())
                .displayName(DISPLAY_NAME)
                // 1 sổ đi hết cả chuỗi 4 bước ⇒ kiểm đủ người ký của MỌI bước trước khi start (như báo cáo).
                .validateAllSteps(true)
                .notifyEvent(NOTIFY_EVENT)
                .notifyModule(NOTIFY_MODULE)
                .notifyExtra(Map.of("bookId", entity.getBookId()))
                .build();
    }

    public Map<String, Object> processVariables(PreservationBook entity) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("bookId", entity.getBookId());
        vars.put("bookNo", entity.getBookNo());
        vars.put("warehouseId", entity.getWarehouseId());
        return vars;
    }

    /** Ghi kết quả engine lên entity: trạng thái + file hiện hành; Đã duyệt thì sổ chuyển "Đã mở". */
    public void apply(PreservationBook entity, ApprovalOutcome outcome) {
        if (outcome.fileKey() != null) {
            entity.setCurrentFileKey(outcome.fileKey());
        }
        switch (outcome.state()) {
            case PENDING -> entity.setApprovalStatus(STATUS_PENDING);
            case APPROVED -> {
                entity.setApprovalStatus(STATUS_APPROVED);
                entity.setLogStatus(PreservationBookServiceImpl.LOG_STATUS_OPEN);
            }
            case REJECTED -> entity.setApprovalStatus(STATUS_REJECTED);
        }
    }

    /** Sổ đang chờ ký trong hệ thống — chỉ trạng thái này mới có task Flowable để ký. */
    public static boolean isPendingInternal(String approvalStatus, String signSubmitMode, String currentFileKey) {
        return STATUS_PENDING.equals(approvalStatus) && SUBMIT_INTERNAL.equals(signSubmitMode) && currentFileKey != null;
    }

    private static String currentUsername(PreservationBook entity) {
        String u = CoreUtils.getUsername();
        return (u == null || u.isBlank()) ? entity.getCreatedBy() : u;
    }
}
