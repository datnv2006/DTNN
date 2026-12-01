package com.fis.report.service;

import com.fis.report.model.response.OptionResponse;
import com.fis.report.dto.ReportParameterDto;

import java.util.List;

public interface ReportParameterService {

    /** Danh sách tham số của báo cáo (kèm cấu hình nguồn API). */
    List<ReportParameterDto> listByReport(Long reportConfigId);

    ReportParameterDto getDetail(Long reportParameterId);

    ReportParameterDto create(ReportParameterDto dto);

    ReportParameterDto update(ReportParameterDto dto);

    void softDelete(Long reportParameterId);

    /** Trả về reportParameterId của tham số đang chiếm cùng vị trí, hoặc null nếu không trùng. */
    Long checkPosition(ReportParameterDto dto);

    /** Danh sách tham số khác trong báo cáo (dùng cho refresh-by). */
    List<OptionResponse> getRefreshByOptions(Long reportConfigId);
}
