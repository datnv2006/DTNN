package com.fis.report.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.report.entity.ReportApiParam;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReportApiParamRepository extends BaseRepository<ReportApiParam, Long> {

    List<ReportApiParam> findByReportApiIdAndStatusOrderByCodeAsc(Long reportApiId, Integer status);
}
