package com.fis.report.service;

import com.fis.data.service.BaseService;
import com.fis.common.model.request.SearchRequest;
import com.fis.report.model.response.OptionResponse;
import com.fis.common.model.response.PageableResponse;
import com.fis.report.dto.ReportGroupDto;
import com.fis.report.entity.ReportGroup;
import com.fis.report.model.request.ReportGroupFilterRequest;

import java.util.List;

public interface ReportGroupService extends BaseService<ReportGroup, Long> {

    ReportGroupDto create(ReportGroupDto dto);

    ReportGroupDto update(ReportGroupDto dto);

    /** Xóa mềm (status = 0). */
    void softDelete(Long id);

    ReportGroupDto getDetail(Long id);

    PageableResponse<ReportGroupDto> search(SearchRequest<ReportGroupFilterRequest> request);

    /** Danh sách nhóm đang hoạt động cho dropdown (kèm parentId để dựng cây). */
    List<OptionResponse> getOptions();

    /** Đường dẫn tổ tiên của một nhóm (gốc → nhóm hiện tại) để dựng breadcrumb. */
    List<OptionResponse> getPath(Long groupId);
}
