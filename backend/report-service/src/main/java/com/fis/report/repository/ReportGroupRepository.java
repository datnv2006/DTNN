package com.fis.report.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.report.entity.ReportGroup;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ReportGroupRepository extends BaseRepository<ReportGroup, Long> {

    boolean existsByCodeIgnoreCase(String code);

    /** Dùng khi cập nhật: cho phép trùng chính bản ghi đang sửa. */
    boolean existsByCodeIgnoreCaseAndReportGroupIdNot(String code, Long reportGroupId);

    List<ReportGroup> findByStatusOrderByNameAsc(Integer status);

    /** Số nhóm con đang hoạt động của một nhóm (chặn xóa nhóm còn con). */
    long countByParentIdAndStatus(Long parentId, Integer status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from ReportGroup g where g.reportGroupId = :id")
    Optional<ReportGroup> findByReportGroupIdForUpdate(@Param("id") Long id);
}
