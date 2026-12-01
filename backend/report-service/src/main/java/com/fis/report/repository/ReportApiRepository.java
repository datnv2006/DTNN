package com.fis.report.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.report.entity.ReportApi;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReportApiRepository extends BaseRepository<ReportApi, Long> {

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndReportApiIdNot(String code, Long reportApiId);

    List<ReportApi> findByStatusOrderByNameAsc(Integer status);

    /** Đếm nguồn API đang dùng một kết nối (để chặn xóa kết nối). */
    long countByReportConnectionIdAndStatus(Long reportConnectionId, Integer status);
}
