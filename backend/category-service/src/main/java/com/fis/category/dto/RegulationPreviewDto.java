package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Xem trước QCVN/TCVN của một mặt hàng — dùng cho ô QCVN/TCVN (tự điền, chỉ đọc) ở form Chỉ tiêu sổ bảo quản.
 * Cả hai trường null khi hàng chưa khai "Quy chuẩn, tiêu chuẩn".
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegulationPreviewDto {

    private Long regulationTypeId;

    /** "Số/Ký hiệu — Tên văn bản". */
    private String regulationName;
}
