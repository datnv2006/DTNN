package com.fis.audit.service;

import com.fis.audit.model.request.AuditLogFilterRequest;
import com.fis.audit.model.response.AuditDetailRes;
import com.fis.audit.model.response.AuditLogRes;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;

/**
 * Service tra cứu lịch sử thay đổi dữ liệu (chỉ đọc) trên MongoDB - màn S11.
 * Nguồn: collection {@code table_log} (mức bảng) + {@code column_log} (diff từng cột).
 * Toàn bộ read-only (Rule 1): chỉ lọc, tra cứu, xem diff và xuất Excel; không sửa/xóa log.
 *
 * @author system
 * @since 2026-07-01
 */
public interface AuditLogQueryService {

    /**
     * Tìm kiếm lịch sử thay đổi (mức bảng) có phân trang theo bộ lọc:
     * bảng/entity, action, người thực hiện, khoảng thời gian, id bản ghi.
     *
     * @param request điều kiện lọc + phân trang + sắp xếp (mặc định actionDate giảm dần)
     * @return trang kết quả lịch sử thay đổi
     */
    PageableResponse<AuditLogRes> searchAuditLogs(SearchRequest<AuditLogFilterRequest> request);

    /**
     * Lấy chi tiết diff của một hành động theo id table_log: thông tin mức bảng + danh sách cột cũ/mới.
     *
     * @param tableLogId id của {@code table_log}
     * @return chi tiết diff (kèm danh sách {@code column_log})
     */
    AuditDetailRes getAuditDetail(String tableLogId);
}
