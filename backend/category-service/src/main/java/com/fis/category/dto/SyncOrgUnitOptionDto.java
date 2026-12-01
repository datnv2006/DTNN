package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Một đơn vị trong ô chọn "Đơn vị" của màn Quản lý người dùng — FE dựng cây theo {@code parentId}. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SyncOrgUnitOptionDto {

    private Long orgUnitId;
    private String code;
    private String name;
    /** Đơn vị cha -> {@code SYNC_ORG_UNIT.ORG_UNIT_ID}; {@code null} = gốc cây. */
    private Long parentId;
    private String orgLevel;
}
