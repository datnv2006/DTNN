package com.fis.report.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.report.entity.ReportExportHistory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface ReportExportHistoryRepository extends BaseRepository<ReportExportHistory, Long> {

    /** Lấy các job đang chờ (cũ nhất trước) để xử lý theo lô, giới hạn số lượng. */
    List<ReportExportHistory> findByStatusOrderByRequestedDatetimeAsc(Integer status, Pageable pageable);

    /**
     * Claim job theo kiểu ATOMIC: chỉ chuyển sang PROCESSING nếu còn PENDING.
     * Trả số dòng cập nhật (1 = giành được, 0 = node khác đã lấy). Chống double-processing đa instance.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReportExportHistory h "
            + "set h.status = :processing, h.processingDatetime = :now, h.leaseUntil = :leaseUntil "
            + "where h.reportExportHistoryId = :id and h.status = :pending")
    int claimForProcessing(@Param("id") Long id,
                           @Param("pending") Integer pending,
                           @Param("processing") Integer processing,
                           @Param("now") LocalDateTime now,
                           @Param("leaseUntil") LocalDateTime leaseUntil);

    /**
     * Gia hạn lease (heartbeat) cho các job node này đang xử lý — 1 UPDATE gom cho cả tập.
     * Chỉ gia hạn job còn PROCESSING (đã DONE/ERROR thì bỏ qua). Trả số dòng gia hạn.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReportExportHistory h set h.leaseUntil = :leaseUntil "
            + "where h.status = :processing and h.reportExportHistoryId in :ids")
    int extendLease(@Param("ids") Collection<Long> ids,
                    @Param("processing") Integer processing,
                    @Param("leaseUntil") LocalDateTime leaseUntil);

    /**
     * Trả job có lease HẾT HẠN (node xử lý đã chết, ngừng heartbeat) về PENDING để node khác nhận lại.
     * An toàn với báo cáo render lâu: node còn sống luôn gia hạn lease nên không bị đòi nhầm. Trả số dòng reclaim.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ReportExportHistory h set h.status = :pending, h.processingDatetime = null, h.leaseUntil = null "
            + "where h.status = :processing and h.leaseUntil is not null and h.leaseUntil < :now")
    int reclaimExpired(@Param("pending") Integer pending,
                       @Param("processing") Integer processing,
                       @Param("now") LocalDateTime now);
}
