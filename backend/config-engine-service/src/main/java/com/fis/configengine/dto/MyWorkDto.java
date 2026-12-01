package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Dữ liệu màn "Việc của tôi": tiêu đề người dùng + 2 thẻ KPI + 2 nhóm việc (prototype {@code dashboard/index.html}). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MyWorkDto {

    private String fullName;
    private String positionName;
    private String orgUnitName;

    /** bpm-service không trả lời ⇒ nhóm chờ duyệt rỗng vì KHÔNG TẢI ĐƯỢC, không phải vì không có việc. */
    private boolean pendingUnavailable;
    /** Số việc đang chờ duyệt (= {@code pending.size()}). */
    private int pendingCount;
    /** Trong số chờ duyệt, bao nhiêu việc quá hạn hoặc hết hạn trong {@code dueSoonHours} giờ tới. */
    private int dueSoonCount;
    private int dueSoonHours;
    /** Số hồ sơ đã thực hiện trong {@code doneDays} ngày qua — có thể lớn hơn {@code done.size()} (danh sách cắt 50). */
    private int doneCount;
    private int doneDays;

    private List<MyWorkItemDto> pending;
    private List<MyWorkItemDto> done;
}
