package com.fis.report.service;

import com.fis.data.service.BaseService;
import com.fis.report.dto.ReportTemplateDto;
import com.fis.report.entity.ReportTemplate;

import java.util.List;

public interface ReportTemplateService extends BaseService<ReportTemplate, Long> {

    /** Danh sách template biến thể của một báo cáo (không kèm JRXML). */
    List<ReportTemplateDto> listByReport(Long reportConfigId);

    ReportTemplateDto create(ReportTemplateDto dto);

    ReportTemplateDto update(ReportTemplateDto dto);

    void softDelete(Long reportTemplateId);

    String getDesignTemplate(Long reportTemplateId);
}
