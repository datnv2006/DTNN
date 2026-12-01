package com.fis.report.service.approval;

import com.fis.approval.resolve.RoleScopeDao;
import com.fis.report.constants.ReportQualityConstants;
import com.fis.report.dto.ReportQualityUnitDto;
import com.fis.report.repository.ReportSignerRepository;
import com.fis.report.service.ReportQualityScopeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.List;

/** Resolve report signers by organization/position; never reinterpret organization IDs as warehouse IDs. */
@Component
@RequiredArgsConstructor
public class ReportOrganizationRoleResolver {
    private final ReportQualityScopeService scopeService;
    private final ReportSignerRepository signers;

    public RoleScopeDao.Resolution resolve(Long orgId, String level, String role) {
        ReportQualityUnitDto unit = scopeService.findUnit(orgId).orElse(null);
        if (unit == null) return null;
        // A building uses its parent site for the signature blocks prescribed by the report spec.
        if (ReportQualityConstants.UnitLevel.BUILDING.equals(unit.level())) {
            unit = scopeService.ancestors(orgId).stream()
                    .filter(u -> ReportQualityConstants.UnitLevel.SITE.equals(u.level()))
                    .findFirst().orElse(null);
            if (unit == null) return null;
        }
        if (level != null && !level.isBlank() && !level.equalsIgnoreCase(unit.level())) {
            return null; // Reject a mismatched step instead of silently selecting a different unit.
        }
        List<String> users = signers.findSigners(unit.id(), role);
        return new RoleScopeDao.Resolution(role + "@" + unit.level() + ":" + unit.id(), users);
    }
}
