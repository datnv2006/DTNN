package com.fis.audit.service;

import com.fis.audit.dto.AuditClientAppDto;
import com.fis.audit.model.request.AuditClientAppFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;

import java.util.List;

/**
 * Danh mục ứng dụng được phép đẩy vết thay đổi dữ liệu (AUDIT_CLIENT_APP).
 *
 * @since 16/10/2026
 */
public interface AuditClientAppService {

    PageableResponse<AuditClientAppDto> search(SearchRequest<AuditClientAppFilterRequest> request);

    /** Toàn bộ app kể cả đã ngừng, sắp theo mã — cho ô chọn / tra tên trên màn lịch sử thay đổi. */
    List<AuditClientAppDto> listAll();

    AuditClientAppDto getById(Long id);

    AuditClientAppDto create(AuditClientAppDto dto);

    /** Mã ứng dụng không sửa được (bên phát đã gắn vào bản tin); gửi mã khác mã cũ là lỗi. */
    AuditClientAppDto update(Long id, AuditClientAppDto dto);

    /** Xoá mềm: {@code STATUS = 0} — bản tin của app từ đó bị chuyển DLQ. Vết cũ giữ nguyên. */
    void delete(Long id);
}
