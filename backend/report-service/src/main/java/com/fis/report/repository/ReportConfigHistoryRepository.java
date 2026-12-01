package com.fis.report.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.report.entity.ReportConfigHistory;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReportConfigHistoryRepository extends BaseRepository<ReportConfigHistory, Long> {

    List<ReportConfigHistory> findByReportConfigIdOrderByIssueDatetimeDesc(Long reportConfigId);
}
