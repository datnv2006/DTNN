package com.fis.report.service.approval;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.store.SignatureStore;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.repository.ReportQualityRepository;
import org.springframework.stereotype.Component;

/** Ký số SIM cho {@code /report-instance/{id}}: quy trình theo {@code FLOWABLE_PROCESS_KEY} của định nghĩa báo cáo. */
@Component
public class ReportInstanceSimSignFlow extends AbstractReportSimSignFlow {

    private final ReportInstanceRepository instanceRepository;

    public ReportInstanceSimSignFlow(ReportApprovalService approvalService, ApprovalEngine approvalEngine,
                                     SignatureStore signatureStore, ReportQualityRepository lockRepository,
                                     ReportInstanceRepository instanceRepository) {
        super(approvalService, approvalEngine, signatureStore, lockRepository);
        this.instanceRepository = instanceRepository;
    }

    @Override
    protected Loaded load(Long id) {
        return new Loaded(instanceRepository.findById(id).orElseThrow(() -> notFound(id)), null);
    }

    @Override
    protected Loaded loadForUpdate(Long id) {
        return new Loaded(lock(id), null);
    }
}
