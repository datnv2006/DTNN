package com.fis.report.service.impl;

import com.business.common.entity.SyncPosition;
import com.business.common.entity.SyncUser;
import com.business.common.repository.SyncPositionRepository;
import com.business.common.repository.SyncUserRepository;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.report.constants.ApprovalStatus;
import com.fis.report.dto.ReportInstanceDto;
import com.fis.report.entity.ReportInstance;
import com.fis.report.repository.ReportInstanceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

/**
 * Cột danh sách theo Bảng T2 (spec 002, plan R7) cho báo cáo bật {@code reportView.performerColumns}: người thực hiện,
 * ngày thực hiện, chức vụ, lý do hủy/từ chối, mã đơn vị. Cách tính giữ như màn CLGNK cũ (đã gỡ — spec 003):
 * người thực hiện = người tác động cuối ({@code UPDATED_BY} — gửi duyệt, duyệt, từ chối, hủy đều ghi), chưa có thì người lập.
 */
@Component
@RequiredArgsConstructor
public class ReportInstancePerformerResolver {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");

    private final SyncUserRepository userRepository;
    private final SyncPositionRepository positionRepository;
    private final ReportInstanceRepository instanceRepository;

    /** Bộ nhớ đệm cho một trang danh sách: mỗi người, mỗi đơn vị chỉ tra một lần. */
    public Page newPage() {
        return new Page(new HashMap<>(), new HashMap<>());
    }

    /**
     * Điền các cột Bảng T2 vào dòng danh sách.
     *
     * @param dto  dòng đã dựng từ bản báo cáo
     * @param e    bản báo cáo
     * @param page bộ nhớ đệm của trang ({@link #newPage()})
     * @return chính {@code dto}
     */
    public ReportInstanceDto fill(ReportInstanceDto dto, ReportInstance e, Page page) {
        String username = e.getUpdatedBy() != null ? e.getUpdatedBy() : e.getCreatedBy();
        LocalDateTime at = e.getUpdatedBy() != null ? e.getUpdatedAt() : e.getCreatedAt();
        Performer performer = page.performers().computeIfAbsent(username == null ? "" : username, this::performerOf);
        dto.setPerformerName(performer.label());
        dto.setPerformedAt(at == null ? null : at.format(DATE_TIME));
        dto.setPerformerPosition(performer.position());
        dto.setReason(reasonOf(e));
        if (e.getOrgId() != null) {
            dto.setOrgCode(page.orgCodes().computeIfAbsent(e.getOrgId(),
                    id -> DataScopeContext.runUnscoped(() -> instanceRepository.findWarehouseCode(id))));
        }
        return dto;
    }

    /** "Tên đăng nhập - Họ tên" và chức vụ của một người; không có hồ sơ thì chỉ còn tên đăng nhập. */
    private Performer performerOf(String username) {
        if (username.isBlank()) {
            return new Performer(null, null);
        }
        SyncUser user = DataScopeContext.runUnscoped(() -> userRepository.findByUsername(username)).orElse(null);
        if (user == null) {
            return new Performer(username, null);
        }
        String label = user.getFullName() == null || user.getFullName().isBlank()
                ? username : username + " - " + user.getFullName();
        String position = user.getPositionId() == null ? null
                : DataScopeContext.runUnscoped(() -> positionRepository.findById(user.getPositionId()))
                        .map(SyncPosition::getName).orElse(null);
        return new Performer(label, position);
    }

    /** Lý do ở cột "Lý do hủy/từ chối": bản Từ chối lấy lý do từ chối, bản Hủy lấy lý do hủy, còn lại không có. */
    private static String reasonOf(ReportInstance e) {
        if (ApprovalStatus.REJECTED.equals(e.getApprovalStatus())) {
            return e.getRejectReason();
        }
        if (ApprovalStatus.CANCELLED.equals(e.getApprovalStatus())) {
            return e.getCancelReason();
        }
        return null;
    }

    /** Bộ nhớ đệm của một trang danh sách. */
    public record Page(Map<String, Performer> performers, Map<Long, String> orgCodes) {
    }

    /** Người thực hiện hiển thị trên danh sách. */
    public record Performer(String label, String position) {
    }
}
