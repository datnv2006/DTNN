package com.fis.report.service.approval;

import com.fis.approval.resolve.RoleScopeDao;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/** Routes approval role lookups to report units only during quality-report approval operations. */
@Component
@Primary
public class ReportRoleScopeClient extends RoleScopeDao {
    private final ReportOrganizationRoleResolver organizationRoles;
    private final boolean enabled;

    public ReportRoleScopeClient(
            @Value("${approval.role-resolve-enabled:true}") boolean enabled,
            NamedParameterJdbcTemplate jdbc,
            ReportOrganizationRoleResolver organizationRoles) {
        super(jdbc, enabled);
        this.enabled = enabled;
        this.organizationRoles = organizationRoles;
    }

    @Override
    public RoleScopeDao.Resolution resolve(Long organizationId, String scopeLevel, String signRole) {
        if (enabled && ReportOrganizationScopeContext.isActive()) {
            return organizationRoles.resolve(organizationId, scopeLevel, signRole);
        }
        return super.resolve(organizationId, scopeLevel, signRole);
    }
}
