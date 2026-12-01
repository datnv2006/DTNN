package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Một chức vụ trong ô chọn "Chức vụ" của màn Quản lý người dùng. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SyncPositionOptionDto {

    private Long positionId;
    private String code;
    private String name;
    /** Đơn vị có chức vụ này; {@code null} = dùng chung — FE lọc ô Chức vụ theo Đơn vị đã chọn. */
    private Long orgUnitId;
}
