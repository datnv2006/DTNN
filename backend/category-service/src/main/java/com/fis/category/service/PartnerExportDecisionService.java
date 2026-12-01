package com.fis.category.service;

import com.fis.category.dto.partner.PartnerExportDecisionLineDto;

import java.util.List;

/**
 * API dữ liệu xuất cấp cung cấp cho Liên danh (STT I.6).
 *
 * @since 22/10/2026
 */
public interface PartnerExportDecisionService {

    /**
     * Dòng hàng của quyết định xuất hàng đã duyệt.
     *
     * @param decisionNo số quyết định (bắt buộc)
     * @param year       năm ban hành yyyy; trống = mọi năm; không phải số hoặc ngoài 1900–2100 thì 400
     */
    List<PartnerExportDecisionLineDto> exportDecisionLines(String decisionNo, String year);
}
