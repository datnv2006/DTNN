package com.fis.report.service.impl;

import com.business.common.entity.SyncUser;
import com.business.common.repository.SyncUserRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.report.dto.ReportQualityUnitDto;
import com.fis.report.repository.ReportQualityRepository;
import com.fis.report.service.ReportQualityScopeService;
import com.fis.report.utils.ReportQualityCurrentUser;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.context.annotation.RequestScope;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Xem {@link ReportQualityScopeService} (dùng chung cho mọi báo cáo chất lượng). Bean theo request: đơn vị
 * và cây con đã tra được giữ lại trong một request để không truy vấn lặp.
 *
 * <p>Mọi lần đọc cây đơn vị bọc {@code DataScopeContext.runUnscoped}: đây là tra cấu trúc đơn vị để tự
 * tính phạm vi, không phải dữ liệu nghiệp vụ; để phân quyền dữ liệu lọc mất nút thì phạm vi tính ra sai.</p>
 */
@Service
@RequestScope
@RequiredArgsConstructor
public class ReportQualityScopeServiceImpl implements ReportQualityScopeService {

    private final SyncUserRepository userRepository;
    private final ReportQualityRepository qualityReportRepository;
    private final MessageHelper messageHelper;

    private final Map<Long, ReportQualityUnitDto> units = new HashMap<>();
    private final Map<Long, List<Long>> descendantIdsByRoot = new HashMap<>();
    private ReportQualityUnitDto currentUnit;

    /**
     * Lấy theo {@code SYNC_USER.ORG_UNIT_ID} — đơn vị chọn ở màn Quản lý người dùng. Người dùng thuộc phòng /
     * ban thì đơn vị lập báo cáo là Cục / Chi cục / Điểm kho / Kho gần nhất phía trên; không có thì báo
     * "chưa được gán đơn vị".
     */
    @Override
    public ReportQualityUnitDto currentUnit() {
        if (currentUnit != null) {
            return currentUnit;
        }
        SyncUser user = userRepository.findByUsername(ReportQualityCurrentUser.username())
                .orElseThrow(this::unitNotAssigned);
        currentUnit = ancestors(user.getOrgUnitId()).stream()
                .findFirst()
                .orElseThrow(this::unitNotAssigned);
        units.put(currentUnit.id(), currentUnit);
        return currentUnit;
    }

    @Override
    public List<Long> descendantIds(Long orgUnitId) {
        if (orgUnitId == null) {
            return List.of();
        }
        return descendantIdsByRoot.computeIfAbsent(orgUnitId,
                id -> descendants(id).stream().map(ReportQualityUnitDto::id).toList());
    }

    @Override
    public Optional<ReportQualityUnitDto> parentUnit(Long orgUnitId) {
        return findUnit(orgUnitId)
                .map(ReportQualityUnitDto::parentId)
                .flatMap(this::findUnit);
    }

    @Override
    public ReportQualityUnitDto requireInScope(Long orgUnitId) {
        if (orgUnitId == null || !descendantIds(currentUnit().id()).contains(orgUnitId)) {
            throw scopeDenied();
        }
        return findUnit(orgUnitId).orElseThrow(this::scopeDenied);
    }

    @Override
    public Optional<ReportQualityUnitDto> findUnit(Long orgUnitId) {
        if (orgUnitId == null) {
            return Optional.empty();
        }
        ReportQualityUnitDto cached = units.get(orgUnitId);
        if (cached != null) {
            return Optional.of(cached);
        }
        Optional<ReportQualityUnitDto> found = toUnits(DataScopeContext.runUnscoped(
                () -> qualityReportRepository.findUnitById(orgUnitId))).stream().findFirst();
        found.ifPresent(unit -> units.put(unit.id(), unit));
        return found;
    }

    @Override
    public List<ReportQualityUnitDto> descendants(Long orgUnitId) {
        if (orgUnitId == null) {
            return List.of();
        }
        List<ReportQualityUnitDto> rows = toUnits(DataScopeContext.runUnscoped(
                () -> qualityReportRepository.findUnitSubtree(orgUnitId)));
        rows.forEach(unit -> units.put(unit.id(), unit));
        return rows;
    }

    @Override
    public List<ReportQualityUnitDto> ancestors(Long orgUnitId) {
        if (orgUnitId == null) {
            return List.of();
        }
        return toUnits(DataScopeContext.runUnscoped(
                () -> qualityReportRepository.findUnitAncestors(orgUnitId)));
    }

    @Override
    public List<ReportQualityUnitDto> directChildren(Long orgUnitId) {
        if (orgUnitId == null) {
            return List.of();
        }
        return toUnits(DataScopeContext.runUnscoped(
                () -> qualityReportRepository.findUnitChildren(orgUnitId)));
    }

    @Override
    public void lockUnit(Long orgUnitId) {
        if (orgUnitId == null) {
            throw unitNotAssigned();
        }
        List<Number> locked = DataScopeContext.runUnscoped(
                () -> qualityReportRepository.lockUnit(orgUnitId));
        if (locked.isEmpty()) {
            throw unitNotAssigned();
        }
    }

    /** Đổi các dòng native {@code Object[]} của repository sang {@link ReportQualityUnitDto}. */
    private static List<ReportQualityUnitDto> toUnits(List<Object[]> rows) {
        return rows.stream().map(ReportQualityUnitDto::fromRow).toList();
    }

    private ValidationException unitNotAssigned() {
        return new ValidationException(messageHelper.getMessage("qualityReport.unit.notAssigned"));
    }

    private ValidationException scopeDenied() {
        return new ValidationException(messageHelper.getMessage("qualityReport.scope.denied"));
    }
}
