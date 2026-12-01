package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Đích của một liên kết chứng từ (DOC_CROSS_REF) theo một vai, cho cột danh sách có CLICK_ACTION = REF_DOC.
 * Chỉ có {@code linkDocHeaderId} / {@code linkDocTypeCode} khi đích là chứng từ TRONG hệ thống; đích là văn bản
 * ngoài hệ thống thì chỉ có {@code linkDocNo} — FE hiện chữ thường, không hiện link chết.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocRefLinkDto {

    /** Chứng từ nguồn — dòng của danh sách. */
    private Long docHeaderId;

    /** Vai của liên kết (CLICK_TARGET của cột). */
    private String linkType;

    /** Chứng từ đích trong hệ thống; {@code null} khi đích là văn bản ngoài. */
    private Long linkDocHeaderId;

    /** Mã loại chứng từ của đích — để FE mở đúng biểu mẫu. */
    private String linkDocTypeCode;

    /** Số chứng từ đích (của chứng từ trong hệ thống, hoặc LINK_DOC_NO của văn bản ngoài). */
    private String linkDocNo;
}
