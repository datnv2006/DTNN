package com.fis.category.service;

import com.fis.category.dto.WfColumnSetDto;
import com.fis.category.entity.WfColumnSet;
import com.fis.data.service.BaseService;

import java.util.List;

/**
 * Bộ cột danh sách của bước quy trình — thay {@code BY_STEP} viết cứng ở FE.
 *
 * <p>Runner tra bằng {@code setCode}, giá trị lấy từ {@code flowable:property columnSet} của bước
 * trong BPMN. Đổi cột hiển thị = sửa dữ liệu ở đây, KHÔNG build lại FE.
 *
 * @author system
 * @since 2026-08-21
 */
public interface WfColumnSetService extends BaseService<WfColumnSet, Long> {

    /** Chi tiết theo mã bộ cột, KÈM danh sách cột đã sắp thứ tự. Đây là đường runner gọi. */
    WfColumnSetDto getBySetCode(String setCode);

    /** Toàn bộ bộ cột còn hiệu lực, KÈM cột — runner nạp một lượt rồi cache. */
    List<WfColumnSetDto> getAllActive();

    /** Thêm mới hoặc ghi đè theo {@code setCode} (upsert). Ghi đè thì thay TOÀN BỘ danh sách cột. */
    WfColumnSetDto upsert(WfColumnSetDto dto);

    /** Xoá bộ cột + toàn bộ cột con. */
    void deleteBySetCode(String setCode);
}
