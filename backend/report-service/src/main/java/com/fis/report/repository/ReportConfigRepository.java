package com.fis.report.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.report.entity.ReportConfig;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ReportConfigRepository extends BaseRepository<ReportConfig, Long> {

    boolean existsByCodeIgnoreCase(String code);

    /** Tìm báo cáo theo mã (dùng cho endpoint thực thi/xuất theo code). */
    Optional<ReportConfig> findFirstByCodeIgnoreCaseAndStatus(String code, Integer status);

    boolean existsByCodeIgnoreCaseAndReportConfigIdNot(String code, Long reportConfigId);

    List<ReportConfig> findByStatusOrderByNameAsc(Integer status);

    long countByReportGroupIdAndStatus(Long reportGroupId, Integer status);

    long countByReportConnectionIdAndStatus(Long reportConnectionId, Integer status);

    /**
     * Khóa dòng định nghĩa báo cáo tới hết giao dịch — tuần tự hóa các lần Lập (kiểm trùng) và cấp mã đếm theo khuôn
     * ({@code MATCH:}) của cùng một báo cáo, để hai yêu cầu đồng thời không cùng lọt kiểm trùng hay nhận cùng STT.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ReportConfig c where c.reportConfigId = :id")
    Optional<ReportConfig> findByIdForUpdate(@Param("id") Long id);
}
