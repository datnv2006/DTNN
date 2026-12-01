package com.fis.report.service;

import com.business.common.entity.SyncPosition;
import com.business.common.entity.SyncUser;
import com.business.common.repository.SyncPositionRepository;
import com.business.common.repository.SyncUserRepository;
import com.fis.report.constants.ApprovalStatus;
import com.fis.report.dto.ReportInstanceDto;
import com.fis.report.entity.ReportInstance;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.service.impl.ReportInstancePerformerResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Cột danh sách theo Bảng T2 (spec 002, plan R7): người thực hiện = người tác động cuối (mọi thao tác duyệt / từ chối /
 * hủy đều ghi UPDATED_BY), chưa ai tác động thì người lập; "tên đăng nhập - Họ tên", chức vụ, lý do theo trạng thái,
 * mã đơn vị. Mỗi người / đơn vị chỉ tra một lần cho cả trang.
 */
class ReportInstancePerformerResolverTest {

    private final SyncUserRepository users = mock(SyncUserRepository.class);
    private final SyncPositionRepository positions = mock(SyncPositionRepository.class);
    private final ReportInstanceRepository instances = mock(ReportInstanceRepository.class);
    private ReportInstancePerformerResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new ReportInstancePerformerResolver(users, positions, instances);
        SyncUser lap = new SyncUser();
        lap.setUsername("ktv.pl");
        lap.setFullName("Lê Văn Điểm");
        lap.setPositionId(5L);
        when(users.findByUsername("ktv.pl")).thenReturn(Optional.of(lap));
        when(users.findByUsername("la.nguoi")).thenReturn(Optional.empty());
        SyncPosition position = new SyncPosition();
        position.setName("Trưởng điểm kho");
        when(positions.findById(5L)).thenReturn(Optional.of(position));
        when(instances.findWarehouseCode(9L)).thenReturn("DK-HN-01");
    }

    @Test
    void người_tác_động_cuối_kèm_họ_tên_chức_vụ_mã_đơn_vị() {
        ReportInstance e = instance(ApprovalStatus.APPROVED);
        e.setUpdatedBy("ktv.pl");
        e.setUpdatedAt(LocalDateTime.of(2026, 10, 27, 9, 5, 7));

        ReportInstanceDto dto = resolver.fill(ReportInstanceDto.builder().build(), e, resolver.newPage());

        assertThat(dto.getPerformerName()).isEqualTo("ktv.pl - Lê Văn Điểm");
        assertThat(dto.getPerformedAt()).isEqualTo("27/10/2026 09:05:07");
        assertThat(dto.getPerformerPosition()).isEqualTo("Trưởng điểm kho");
        assertThat(dto.getOrgCode()).isEqualTo("DK-HN-01");
        assertThat(dto.getReason()).isNull();
    }

    @Test
    void chưa_ai_tác_động_thì_lấy_người_lập_không_có_hồ_sơ_thì_chỉ_tên_đăng_nhập() {
        ReportInstance e = instance(ApprovalStatus.DRAFT);
        e.setCreatedBy("la.nguoi");
        e.setCreatedAt(LocalDateTime.of(2026, 10, 1, 8, 0, 0));

        ReportInstanceDto dto = resolver.fill(ReportInstanceDto.builder().build(), e, resolver.newPage());

        assertThat(dto.getPerformerName()).isEqualTo("la.nguoi");
        assertThat(dto.getPerformedAt()).isEqualTo("01/10/2026 08:00:00");
        assertThat(dto.getPerformerPosition()).isNull();
    }

    @Test
    void lý_do_chỉ_có_ở_bản_từ_chối_và_bản_hủy() {
        ReportInstance rejected = instance(ApprovalStatus.REJECTED);
        rejected.setRejectReason("Thiếu số liệu");
        ReportInstance cancelled = instance(ApprovalStatus.CANCELLED);
        cancelled.setCancelReason("Số liệu sai");
        cancelled.setRejectReason("lý do cũ");
        ReportInstance pending = instance(ApprovalStatus.PENDING);
        pending.setRejectReason("lý do cũ");
        var page = resolver.newPage();

        assertThat(resolver.fill(ReportInstanceDto.builder().build(), rejected, page).getReason()).isEqualTo("Thiếu số liệu");
        assertThat(resolver.fill(ReportInstanceDto.builder().build(), cancelled, page).getReason()).isEqualTo("Số liệu sai");
        assertThat(resolver.fill(ReportInstanceDto.builder().build(), pending, page).getReason()).isNull();
    }

    @Test
    void cùng_một_trang_mỗi_người_và_đơn_vị_chỉ_tra_một_lần() {
        var page = resolver.newPage();
        for (int i = 0; i < 3; i++) {
            ReportInstance e = instance(ApprovalStatus.APPROVED);
            e.setUpdatedBy("ktv.pl");
            resolver.fill(ReportInstanceDto.builder().build(), e, page);
        }

        verify(users, times(1)).findByUsername(anyString());
        verify(instances, times(1)).findWarehouseCode(9L);
    }

    private static ReportInstance instance(String status) {
        ReportInstance e = new ReportInstance();
        e.setReportInstanceId(1L);
        e.setOrgId(9L);
        e.setApprovalStatus(status);
        e.setCreatedBy("ktv.pl");
        return e;
    }
}
