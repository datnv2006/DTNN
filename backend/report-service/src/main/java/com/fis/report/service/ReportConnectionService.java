package com.fis.report.service;

import com.fis.data.service.BaseService;
import com.fis.common.model.request.SearchRequest;
import com.fis.report.model.response.OptionResponse;
import com.fis.common.model.response.PageableResponse;
import com.fis.report.dto.ReportConnectionDto;
import com.fis.report.entity.ReportConnection;
import com.fis.report.model.request.ReportConnectionFilterRequest;

import java.util.List;

public interface ReportConnectionService extends BaseService<ReportConnection, Long> {

    ReportConnectionDto create(ReportConnectionDto dto);

    ReportConnectionDto update(ReportConnectionDto dto);

    void softDelete(Long id);

    ReportConnectionDto getDetail(Long id);

    PageableResponse<ReportConnectionDto> search(SearchRequest<ReportConnectionFilterRequest> request);

    List<OptionResponse> getOptions();

    /** Kiểm tra kết nối; ném ValidationException kèm thông báo nếu thất bại. */
    void testConnect(ReportConnectionDto dto);
}
