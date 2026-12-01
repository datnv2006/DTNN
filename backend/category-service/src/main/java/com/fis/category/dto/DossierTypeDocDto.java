package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 1 dòng trong checklist "Đầu tài liệu bắt buộc" của loại hồ sơ.
 *
 * @author system
 * @since 2026-08-11
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DossierTypeDocDto {

    private Long docItemId;
    /** Thứ tự hiển thị; null thì service tự đánh lại theo vị trí trong danh sách. */
    private Integer seqNo;
    private String docName;
    /** 1 = bắt buộc (mặc định), 0 = tùy chọn. */
    private Integer isRequired;
}
