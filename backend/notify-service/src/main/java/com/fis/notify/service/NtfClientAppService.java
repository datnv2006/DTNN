package com.fis.notify.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;
import com.fis.notify.dto.NtfClientAppDto;
import com.fis.notify.entity.NtfClientApp;
import com.fis.notify.model.request.NtfClientAppFilterRequest;

/**
 * Khai báo ứng dụng nhận thông báo ({@code NTF_CLIENT_APP} + {@code NTF_CLIENT_APP_MODULE}).
 * Lỗi nhập liệu ném {@code jakarta.validation.ValidationException} (→ HTTP 400, message tiếng Việt).
 *
 * @since 2026-10-13
 */
public interface NtfClientAppService extends BaseService<NtfClientApp, Long> {

    PageableResponse<NtfClientAppDto> search(SearchRequest<NtfClientAppFilterRequest> request);

    NtfClientAppDto getById(Long id);

    /** Credential (nếu có) được kiểm, mã hoá rồi lưu; response KHÔNG chứa credential. */
    NtfClientAppDto create(NtfClientAppDto dto);

    /**
     * {@code appCode} bất biến. {@code credentialJson} null = giữ credential hiện có;
     * {@code clearCredential=true} = xoá.
     */
    NtfClientAppDto update(Long id, NtfClientAppDto dto);

    /** Xoá mềm: {@code STATUS=0}. Mã app vẫn giữ chỗ (unique {@code APP_CODE}). */
    void softDelete(Long id);
}
