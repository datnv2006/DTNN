package com.fis.report.service.approval;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.sim.SimSignException;
import com.fis.approval.store.SignatureStore;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportQualityRepository;
import com.fis.report.service.FunctionPermissionService;
import com.fis.report.service.ReportQualityScopeService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Ký số SIM cho {@code /quality-report/{id}}: như {@code ReportQualityServiceImpl#approve} — bản phải nằm trong phạm vi
 * đơn vị của người gọi, người gọi được cấp quyền chức năng của báo cáo, quy trình theo CẤP đơn vị lập của bản.
 */
@Component
public class QualityReportSimSignFlow extends AbstractReportSimSignFlow {

    private final ReportConfigRepository configRepository;
    private final FunctionPermissionService permissionService;
    private final ReportQualityScopeService scopeService;

    public QualityReportSimSignFlow(ReportApprovalService approvalService, ApprovalEngine approvalEngine,
                                    SignatureStore signatureStore, ReportQualityRepository lockRepository,
                                    ReportConfigRepository configRepository, FunctionPermissionService permissionService,
                                    ReportQualityScopeService scopeService) {
        super(approvalService, approvalEngine, signatureStore, lockRepository);
        this.configRepository = configRepository;
        this.permissionService = permissionService;
        this.scopeService = scopeService;
    }

    @Override
    protected Loaded load(Long id) {
        // Phạm vi kiểm riêng bằng requireInScope nên nạp bỏ qua phân quyền dữ liệu (như ReportQualityServiceImpl#load).
        ReportInstance instance = DataScopeContext.runUnscoped(() -> lockRepository.findById(id))
                .orElseThrow(() -> notFound(id));
        return scoped(instance);
    }

    @Override
    protected Loaded loadForUpdate(Long id) {
        return scoped(lock(id));
    }

    private Loaded scoped(ReportInstance instance) {
        ReportConfig config = configRepository.findById(instance.getReportConfigId()).orElseThrow(() ->
                new SimSignException(HttpStatus.NOT_FOUND, "NOT_FOUND", "reportConfig.notFound",
                        instance.getReportConfigId()));
        permissionService.require(config.getCode());
        return new Loaded(instance, scopeService.requireInScope(instance.getOrgId()).level());
    }
}
