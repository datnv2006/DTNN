package com.fis.notify.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import com.fis.notify.dto.NtfTemplateDto;
import com.fis.notify.entity.NtfTemplate;
import com.fis.notify.model.request.NtfTemplateFilterRequest;
import com.fis.notify.model.request.TemplatePreviewRequest;
import com.fis.notify.model.response.TemplatePreviewResponse;

public interface NtfTemplateService extends BaseService<NtfTemplate, Long> {

    PageableResponse<NtfTemplateDto> search(SearchRequest<NtfTemplateFilterRequest> request);

    NtfTemplateDto getById(Long id);

    NtfTemplateDto create(NtfTemplateDto dto);

    NtfTemplateDto update(Long id, NtfTemplateDto dto);

    /** Soft delete: {@code STATUS=0}. Danh mục KHÔNG xoá cứng (CLAUDE.md §4 + luật danh mục). */
    void softDelete(Long id);

    /**
     * Tra template hiệu lực theo 4 khoá. Engine gửi (phase 3) gọi hàm này rất nhiều lần cho cùng
     * một bộ khoá nên có cache Redis (TTL {@code notify.template.cache.ttl}).
     *
     * @return template đang {@code STATUS=1}; null nếu chưa cấu hình
     */
    NtfTemplateDto resolve(String orgUnitCode, String moduleCode, String channelCode, String eventCode);

    /**
     * Render thử title/body để màn cấu hình xem trước. KHÔNG ném khi template sai cú pháp —
     * người dùng đang gõ dở là chuyện thường; lỗi trả về ở {@code response.error}.
     */
    TemplatePreviewResponse preview(TemplatePreviewRequest request);
}
