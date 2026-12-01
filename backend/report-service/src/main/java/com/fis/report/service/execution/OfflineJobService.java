package com.fis.report.service.execution;

import com.fis.report.entity.ReportExportHistory;
import com.fis.report.repository.ReportExportHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;

/**
 * Các thao tác DB NGẮN cho hàng đợi xuất offline — tách khỏi {@link ReportOfflineService} để
 * {@code @Transactional} có hiệu lực (tránh self-invocation) và để phần render nặng chạy NGOÀI transaction,
 * không giữ connection pool chính suốt thời gian export.
 */
@Service
@RequiredArgsConstructor
public class OfflineJobService {

    private final ReportExportHistoryRepository historyRepository;

    /** Lấy tối đa {@code limit} job đang chờ (cũ nhất trước). readOnly, chỉ đọc dữ liệu bất biến của job. */
    @Transactional(readOnly = true)
    public List<ReportExportHistory> findPending(int limit) {
        return historyRepository.findByStatusOrderByRequestedDatetimeAsc(
                ReportExportHistory.STATUS_PENDING, PageRequest.of(0, Math.max(1, limit)));
    }

    /**
     * Giành job (atomic) + đặt lease đến {@code now + leaseMs}. true = giành được và đã chuyển PROCESSING;
     * false = node/luồng khác đã lấy.
     */
    @Transactional
    public boolean claim(Long id, long leaseMs) {
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        return historyRepository.claimForProcessing(
                id, ReportExportHistory.STATUS_PENDING, ReportExportHistory.STATUS_PROCESSING,
                now, now.plusNanos(leaseMs * 1_000_000L)) > 0;
    }

    /** Gia hạn lease (heartbeat) cho tập job đang xử lý — 1 UPDATE gom. Trả số job gia hạn được. */
    @Transactional
    public int extendLease(Collection<Long> ids, long leaseMs) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        return historyRepository.extendLease(
                ids, ReportExportHistory.STATUS_PROCESSING,
                LocalDateTime.now(ZoneId.systemDefault()).plusNanos(leaseMs * 1_000_000L));
    }

    /** Trả job có lease HẾT HẠN (node xử lý đã chết) về PENDING. */
    @Transactional
    public int reclaimExpired() {
        return historyRepository.reclaimExpired(
                ReportExportHistory.STATUS_PENDING, ReportExportHistory.STATUS_PROCESSING, LocalDateTime.now(ZoneId.systemDefault()));
    }

    /** Ghi kết quả thành công (tx ngắn). */
    @Transactional
    public void markDone(Long id, String objectKey, String fileName, long size) {
        ReportExportHistory job = historyRepository.findById(id).orElse(null);
        if (job == null) {
            return;
        }
        job.setObjectKey(objectKey);
        job.setFileName(fileName);
        job.setFileSize(size);
        job.setStatus(ReportExportHistory.STATUS_DONE);
        job.setFinishedDatetime(LocalDateTime.now(ZoneId.systemDefault()));
        historyRepository.save(job);
    }

    /** Ghi lỗi (tx ngắn). */
    @Transactional
    public void markError(Long id, String message) {
        ReportExportHistory job = historyRepository.findById(id).orElse(null);
        if (job == null) {
            return;
        }
        String msg = message == null ? "" : message;
        job.setErrorMessage(msg.substring(0, Math.min(1990, msg.length())));
        job.setStatus(ReportExportHistory.STATUS_ERROR);
        job.setFinishedDatetime(LocalDateTime.now(ZoneId.systemDefault()));
        historyRepository.save(job);
    }
}
