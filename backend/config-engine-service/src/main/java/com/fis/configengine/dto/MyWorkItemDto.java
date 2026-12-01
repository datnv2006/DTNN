package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Một thẻ việc trên màn "Việc của tôi" — chứng từ ({@code DOC_HEADER}) hoặc bản báo cáo ({@code REPORT_INSTANCE}).
 * FE dựng link mở màn từ {@code ownerTable}: chứng từ ⇒ {@code /document-dynamic/{direction}/{ownerId}}, báo cáo ⇒
 * {@code /report/viewer/{reportConfigCode}?instanceId={ownerId}} (cùng khuôn LINK_TEMPLATE của thông báo).
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class MyWorkItemDto {

    /** {@code DOC_HEADER} / {@code REPORT_INSTANCE}. */
    private String ownerTable;
    private Long ownerId;

    /** Số chứng từ / mã bản báo cáo. */
    private String code;
    /** Tên loại chứng từ / tên báo cáo. */
    private String typeName;
    /** Chứng từ: mã loại chứng từ — FE gắn {@code ?docCode=} vào link, không thì màn chứng từ mở nhầm loại đầu cây. */
    private String docTypeCode;

    /** Chứng từ: IMPORT/EXPORT/NONE. */
    private String direction;
    /** Báo cáo: {@code REPORT_CONFIG.CODE} — đoạn {@code :code} của route viewer. */
    private String reportConfigCode;

    /** Tên bước đang chờ (task Flowable) — chỉ có ở nhóm chờ duyệt. */
    private String stepName;
    /** Đơn vị lập. */
    private String orgName;
    /** Họ tên người lập (người Gửi duyệt). */
    private String creatorName;
    private String approvalStatus;

    /** Chờ duyệt: lúc bước được giao; đã thực hiện: lúc ký/từ chối. */
    private LocalDateTime actionAt;
    /** Hạn của bước (task dueDate) — BPMN chưa khai hạn thì null. */
    private LocalDateTime dueDate;
    private boolean dueSoon;

    /** Đã thực hiện: SIGNED / REJECTED ({@code DOC_SIGNATURE.SIGN_RESULT}). */
    private String signResult;
}
