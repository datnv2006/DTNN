package com.fis.report.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.report.entity.ReportParameterConfig;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface ReportParameterConfigRepository extends BaseRepository<ReportParameterConfig, Long> {

    List<ReportParameterConfig> findByReportParameterIdAndStatus(Long reportParameterId, Integer status);

    /** Nạp config của NHIỀU tham số trong 1 query (tránh N+1 khi dựng form). */
    List<ReportParameterConfig> findByReportParameterIdInAndStatus(Collection<Long> reportParameterIds, Integer status);
}
