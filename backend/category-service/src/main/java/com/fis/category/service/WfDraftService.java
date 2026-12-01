package com.fis.category.service;

import com.fis.category.dto.WfDraftDto;
import com.fis.category.entity.WfDraft;
import com.fis.category.model.request.WfDraftFilterRequest;
import com.fis.category.model.response.WfDraftSummaryRes;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.data.service.BaseService;

import java.util.List;

/**
 * Quản lý bản thiết kế quy trình BPMN (bảng WF_DRAFT + nội dung XML trên MinIO).
 *
 * <p>Chỉ lưu và đọc lại bản thiết kế. Nạp vào engine nằm ở {@link WfDraftDeployService}.
 *
 * @author system
 * @since 2026-08-20
 */
public interface WfDraftService extends BaseService<WfDraft, Long> {

    /** Tìm kiếm phân trang. Không kèm nội dung XML. */
    PageableResponse<WfDraftSummaryRes> searchWfDrafts(SearchRequest<WfDraftFilterRequest> request);

    /** Danh sách gọn toàn bộ quy trình còn hiệu lực (không phân trang) — dùng cho dropdown/sidebar. */
    List<WfDraftSummaryRes> getAllActive();

    /** Chi tiết theo id, KÈM nội dung BPMN XML đọc từ MinIO. */
    WfDraftDto getWfDraftById(Long id);

    /** Chi tiết theo processKey, KÈM nội dung BPMN XML. Designer mở sửa bằng đường này. */
    WfDraftDto getWfDraftByProcessKey(String processKey);

    /** Thêm mới. Trùng {@code processKey} thì báo lỗi (dùng update để ghi đè). */
    WfDraftDto addNewWfDraft(WfDraftDto dto);

    /**
     * Cập nhật theo {@code processKey} trong payload — tạo mới nếu chưa có (upsert).
     * Designer chỉ biết {@code processKey} (= id thẻ bpmn:process), không biết id DB, nên đường ghi
     * của nó phải là upsert theo key. Đổi id trong sơ đồ = tạo quy trình mới, đúng như bản gốc.
     */
    WfDraftDto upsertWfDraft(WfDraftDto dto);

    /** Xóa quy trình + object XML trên MinIO. */
    void deleteWfDraft(Long id);
}
