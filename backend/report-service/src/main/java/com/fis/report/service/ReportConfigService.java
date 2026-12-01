package com.fis.report.service;

import com.fis.data.service.BaseService;
import com.fis.common.model.request.SearchRequest;
import com.fis.report.model.response.OptionResponse;
import com.fis.common.model.response.PageableResponse;
import com.fis.report.dto.ReportConfigDto;
import com.fis.report.entity.ReportConfig;
import com.fis.report.dto.ReportConfigHistoryDto;
import com.fis.report.model.request.ReportConfigFilterRequest;

import java.util.List;

public interface ReportConfigService extends BaseService<ReportConfig, Long> {

    ReportConfigDto create(ReportConfigDto dto);

    ReportConfigDto update(ReportConfigDto dto);

    void softDelete(Long id);

    ReportConfigDto getDetail(Long id);

    /** Lấy nội dung JRXML của báo cáo. */
    String getTemplate(Long id);

    PageableResponse<ReportConfigDto> search(SearchRequest<ReportConfigFilterRequest> request);

    List<OptionResponse> getOptions();

    /** Lịch sử thay đổi cấu hình báo cáo (không kèm JRXML). */
    List<ReportConfigHistoryDto> getHistory(Long reportConfigId);
}
