package com.fis.report.service;

import com.fis.data.service.BaseService;
import com.fis.common.model.request.SearchRequest;
import com.fis.report.model.response.OptionResponse;
import com.fis.common.model.response.PageableResponse;
import com.fis.report.dto.ReportApiDto;
import com.fis.report.entity.ReportApi;
import com.fis.report.model.request.ReportApiFilterRequest;

import java.util.List;

public interface ReportApiService extends BaseService<ReportApi, Long> {

    ReportApiDto create(ReportApiDto dto);

    ReportApiDto update(ReportApiDto dto);

    void softDelete(Long id);

    ReportApiDto getDetail(Long id);

    PageableResponse<ReportApiDto> search(SearchRequest<ReportApiFilterRequest> request);

    List<OptionResponse> getOptions();
}
