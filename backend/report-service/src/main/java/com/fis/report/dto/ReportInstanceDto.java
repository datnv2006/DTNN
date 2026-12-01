package com.fis.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Bản báo cáo đã lập — dùng cho cả lưới danh sách lẫn màn chi tiết. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ReportInstanceDto {

    private Long reportInstanceId;
    private Long reportConfigId;
    private String reportCode;
    private Integer codeSeq;
    private Long orgId;
    private String orgName;
    private String periodType;
    private LocalDate time;
    private String approvalStatus;
    private String processInstanceId;
    private String signMode;
    private String rejectReason;
    private String createdUserName;
    private String approvedUserName;

    /** Ngày/thời gian kiểu chuỗi {@code dd/MM/yyyy HH:mm:ss} — FE nhận nguyên, không tự parse Date. */
    private String createdBy;
    private String createdAt;
    private String approvedAt;
    private String updatedBy;
    private String updatedAt;

    /** Tham số lúc lập, đã tách từ {@code PARAM_JSON}. Cũng là nguồn cho các cột động của lưới. */
    private Map<String, Object> params;

    // --- các trường dẫn xuất, chỉ điền ở màn chi tiết -------------------------------------------
    private String reportConfigCode;
    private String reportConfigName;
    private Boolean hasUnsignedFile;
    private Boolean hasCurrentFile;

    /** Người đang xem là người được giao bước đang chờ ⇒ được Phê duyệt / Từ chối. */
    private Boolean canSign;

    /**
     * Chỉ có nghĩa ở phản hồi Gửi duyệt: ký SIM đang bật và người gửi đang có bước ký mở trên bản này ⇒ FE mở màn Ký
     * số SIM ngay. Các phản hồi khác luôn {@code false}.
     */
    private boolean simSignRequired;

    /** Người đang xem được Hủy bản Đã duyệt này (báo cáo bật {@code reportView.cancel}, cấp trên trực tiếp có vai ký). */
    private Boolean canCancel;

    /** Lý do hủy của bản đã Hủy. */
    private String cancelReason;

    // --- cột danh sách theo Bảng T2, chỉ điền khi báo cáo bật {@code reportView.performerColumns} --------------
    /** Mã đơn vị lập ({@code WAREHOUSE.CODE}). */
    private String orgCode;
    /** Người tác động cuối, chưa có thì người lập: "tên đăng nhập - Họ tên". */
    private String performerName;
    /** Thời điểm tác động cuối, {@code dd/MM/yyyy HH:mm:ss}. */
    private String performedAt;
    /** Chức vụ của người thực hiện. */
    private String performerPosition;
    /** Lý do từ chối (bản Từ chối) hoặc lý do hủy (bản Hủy); trạng thái khác {@code null}. */
    private String reason;

    /** Chuỗi bước ký: ai đã ký, đang chờ ai. */
    private List<ApprovalStepDto> steps;
}
