package com.fis.report.constants;

import lombok.NoArgsConstructor;

/** Trạng thái của một bản báo cáo. Khớp CHECK constraint trên cột {@code APPROVAL_STATUS}. */
@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class ApprovalStatus {

    /** Nháp — chưa có mã, file chưa ký sinh lại thoải mái, sửa/xóa được. */
    public static final String DRAFT = "DRAFT";

    /** Đã gửi duyệt — có mã, instance Flowable đang chạy, file đã đóng băng. */
    public static final String PENDING = "PENDING";

    /** Đã ký đủ chuỗi. */
    public static final String APPROVED = "APPROVED";

    /** Bị từ chối ở một bước. Không tái mở — muốn làm lại thì lập bản mới. */
    public static final String REJECTED = "REJECTED";

    /** Bản đã duyệt bị cấp trên hủy; lý do ở {@code CANCEL_REASON}. */
    public static final String CANCELLED = "CANCELLED";
}
