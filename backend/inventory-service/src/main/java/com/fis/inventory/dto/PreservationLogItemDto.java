package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Kết quả một chỉ tiêu trong lần ghi sổ (PRESERVATION_LOG_ITEM) — một dòng ở Mục 2 modal "Ghi chép bảo quản". */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PreservationLogItemDto {

    private Long id;
    private Long logId;
    /** Chỉ tiêu trong danh mục; null với 3 chỉ tiêu cố định nhóm "Điều kiện bảo quản". */
    private Long criteriaId;
    private Integer seqNo;
    /** Nhóm chỉ tiêu lúc ghi: CAM_QUAN / KY_THUAT / HOA_LY / DIEU_KIEN_BQ. */
    private String indicatorType;
    private String criteriaName;
    private String measureUnit;
    /** Yêu cầu / ngưỡng lúc ghi. */
    private String requirement;
    /** Kết quả đo thực tế (nhập tay). */
    private String measuredValue;
    private String iotValue;
    private LocalDateTime iotAt;
    /** Đạt 1 / Không đạt 0. */
    private Integer isPass;
    private String failReason;
}
