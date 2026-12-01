package com.fis.report.service.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.sim.SimSignContext;
import com.fis.approval.store.SignatureStore;
import com.fis.report.constants.ApprovalStatus;
import com.fis.report.entity.ReportInstance;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.repository.ReportQualityRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.SimpleTransactionStatus;

/**
 * Lớp trừu tượng package-private + lớp con public có {@code @Transactional}: Spring phải bọc được bằng CGLIB và giao dịch
 * thật sự mở khi controller gọi — kiểm bằng ngữ cảnh Spring thu nhỏ, không cần DB.
 */
class ReportSimSignFlowProxyTest {

    @Configuration
    @EnableTransactionManagement(proxyTargetClass = true)
    static class Config {
        final PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
        final ReportInstanceRepository instances = mock(ReportInstanceRepository.class);
        final ReportApprovalService approval = mock(ReportApprovalService.class);
        final ApprovalEngine engine = mock(ApprovalEngine.class);

        @Bean
        PlatformTransactionManager transactionManager() {
            when(tm.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
            return tm;
        }

        @Bean
        ReportInstanceSimSignFlow flow() {
            return new ReportInstanceSimSignFlow(approval, engine, mock(SignatureStore.class),
                    mock(ReportQualityRepository.class), instances);
        }
    }

    @Test
    void flowBocCglib_vaPrepareMoGiaoDichDocChiDoc() {
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext(Config.class)) {
            Config cfg = ctx.getBean(Config.class);
            ReportInstance instance = ReportInstance.builder().reportInstanceId(51L).approvalStatus(ApprovalStatus.PENDING).build();
            when(cfg.instances.findById(51L)).thenReturn(Optional.of(instance));
            ApprovalTarget target = ApprovalTarget.builder().ownerTable("REPORT_INSTANCE").ownerId(51L).build();
            when(cfg.approval.simTarget(instance, null)).thenReturn(target);
            when(cfg.engine.currentStep(target)).thenReturn(new ApprovalEngine.Step("t", "k", "Bước"));

            ReportInstanceSimSignFlow flow = ctx.getBean(ReportInstanceSimSignFlow.class);
            SimSignContext result = flow.prepare(51L);

            assertThat(AopUtils.isCglibProxy(flow)).isTrue();
            assertThat(result.stepKey()).isEqualTo("k");
            verify(cfg.tm).getTransaction(org.mockito.ArgumentMatchers.argThat(TransactionDefinition::isReadOnly));
        }
    }
}
