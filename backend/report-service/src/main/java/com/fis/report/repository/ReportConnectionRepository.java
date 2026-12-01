package com.fis.report.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.report.entity.ReportConnection;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReportConnectionRepository extends BaseRepository<ReportConnection, Long> {

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndReportConnectionIdNot(String code, Long reportConnectionId);

    List<ReportConnection> findByStatusOrderByNameAsc(Integer status);
}
