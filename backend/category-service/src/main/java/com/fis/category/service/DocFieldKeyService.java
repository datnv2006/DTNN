package com.fis.category.service;

import com.fis.category.dto.DocFieldKeyDto;
import com.fis.category.dto.DocFieldKeySummaryDto;
import com.fis.category.entity.DocFieldKey;
import com.fis.category.model.request.DocFieldKeyFilterRequest;
import com.fis.category.model.response.DocFieldKeyUsageRes;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;

import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
public interface DocFieldKeyService extends BaseService<DocFieldKey, Long> {

    DocFieldKeyDto getDocFieldKeyById(Long id);

    DocFieldKeyDto getDocFieldKeyByKey(String fieldKey);

    PageableResponse<DocFieldKeyDto> searchDocFieldKeys(SearchRequest<DocFieldKeyFilterRequest> request);

    DocFieldKeyDto addNewDocFieldKey(DocFieldKeyDto dto);

    DocFieldKeyDto updateDocFieldKey(DocFieldKeyDto dto);

    void deleteDocFieldKey(Long id);

    /** Danh sách loại chứng từ đang dùng khoá này — popup "Dùng ở" (đặc tả mục VI). */
    List<DocFieldKeyUsageRes> getUsedBy(Long id);

    /** Số liệu chân bảng: tổng số khoá + tổng số khoá hệ thống. */
    DocFieldKeySummaryDto getSummary();
}
