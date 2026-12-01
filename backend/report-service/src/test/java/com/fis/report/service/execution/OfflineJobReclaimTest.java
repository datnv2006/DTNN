package com.fis.report.service.execution;

import com.fis.report.entity.ReportExportHistory;
import com.fis.report.repository.ReportExportHistoryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Test tích hợp (H2, profile local) cho hàng đợi xuất offline:
 *  - reclaim job kẹt PROCESSING (chèn sẵn 1 bản ghi PROCESSING cũ) → phải được đưa về PENDING.
 *  - claim ATOMIC → 2 lần claim cùng job chỉ 1 lần thắng (mô phỏng 2 node/luồng tranh cùng job).
 * Tắt scheduler (schedule.enabled=false) để không bị job nền can thiệp trong lúc kiểm thử.
 */
@SpringBootTest
@ActiveProfiles("local")
@TestPropertySource(properties = "schedule.enabled=false")
class OfflineJobReclaimTest {

    @Autowired
    private OfflineJobService jobService;

    @Autowired
    private ReportExportHistoryRepository historyRepository;

    private static final long LEASE_MS = 120_000L;

    private ReportExportHistory processingJob(LocalDateTime leaseUntil) {
        return ReportExportHistory.builder()
                .reportCode("RPT_TEST").reportName("Test").docType("xlsx").params("{}")
                .status(ReportExportHistory.STATUS_PROCESSING)
                .requestedDatetime(LocalDateTime.now().minusHours(2))
                .processingDatetime(LocalDateTime.now().minusHours(1))
                .leaseUntil(leaseUntil)
                .build();
    }

    @Test
    void reclaimExpired_dua_job_lease_het_han_ve_PENDING_va_giu_job_con_lease() {
        // Job của node đã chết: lease hết hạn 1 phút trước.
        ReportExportHistory dead = historyRepository.save(processingJob(LocalDateTime.now().minusMinutes(1)));
        // Job của node còn sống: lease còn hạn (heartbeat vừa gia hạn).
        ReportExportHistory alive = historyRepository.save(processingJob(LocalDateTime.now().plusMinutes(2)));

        int reclaimed = jobService.reclaimExpired();

        assertThat(reclaimed).isEqualTo(1);

        ReportExportHistory deadAfter = historyRepository.findById(dead.getReportExportHistoryId()).orElseThrow();
        assertThat(deadAfter.getStatus()).isEqualTo(ReportExportHistory.STATUS_PENDING);
        assertThat(deadAfter.getProcessingDatetime()).isNull();
        assertThat(deadAfter.getLeaseUntil()).isNull();

        ReportExportHistory aliveAfter = historyRepository.findById(alive.getReportExportHistoryId()).orElseThrow();
        assertThat(aliveAfter.getStatus()).isEqualTo(ReportExportHistory.STATUS_PROCESSING);
    }

    @Test
    void claim_atomic_chi_mot_lan_thang_va_dat_lease() {
        ReportExportHistory job = historyRepository.save(ReportExportHistory.builder()
                .reportCode("RPT_TEST").docType("xlsx").params("{}")
                .status(ReportExportHistory.STATUS_PENDING)
                .requestedDatetime(LocalDateTime.now())
                .build());

        boolean first = jobService.claim(job.getReportExportHistoryId(), LEASE_MS);
        boolean second = jobService.claim(job.getReportExportHistoryId(), LEASE_MS);

        assertThat(first).isTrue();
        assertThat(second).isFalse();

        ReportExportHistory after = historyRepository.findById(job.getReportExportHistoryId()).orElseThrow();
        assertThat(after.getStatus()).isEqualTo(ReportExportHistory.STATUS_PROCESSING);
        assertThat(after.getProcessingDatetime()).isNotNull();
        assertThat(after.getLeaseUntil()).isAfter(LocalDateTime.now());
    }

    @Test
    void extendLease_gia_han_job_dang_xu_ly() {
        ReportExportHistory job = historyRepository.save(processingJob(LocalDateTime.now().plusSeconds(10)));
        LocalDateTime before = job.getLeaseUntil();

        int extended = jobService.extendLease(java.util.List.of(job.getReportExportHistoryId()), LEASE_MS);

        assertThat(extended).isEqualTo(1);
        ReportExportHistory after = historyRepository.findById(job.getReportExportHistoryId()).orElseThrow();
        assertThat(after.getLeaseUntil()).isAfter(before);
    }
}
