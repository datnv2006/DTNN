package com.fis.report.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.report.entity.ReportTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReportTemplateRepository extends BaseRepository<ReportTemplate, Long> {

    List<ReportTemplate> findByReportConfigIdAndStatusOrderByNameAsc(Long reportConfigId, Integer status);
}
