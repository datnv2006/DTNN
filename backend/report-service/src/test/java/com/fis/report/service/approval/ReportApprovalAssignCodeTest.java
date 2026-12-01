package com.fis.report.service.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.sign.DocumentSignerRegistry;
import com.fis.bpm.client.service.TaskFacadeService;
import com.fis.core.helper.MessageHelper;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.repository.DocSignatureRepository;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportInstanceRepository;
import jakarta.validation.ValidationException;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Mã báo cáo: Kho 16 và Điểm kho 9 cùng đuôi {@code CC-HN-Điểm kho Phúc Lý}, STT đếm riêng từng đơn vị ⇒ mã đã có
 * thì tăng STT (bản Điểm kho 08/10 vỡ UK_REPORT_INSTANCE_1).
 */
class ReportApprovalAssignCodeTest {

    private final ReportInstanceRepository instances = mock(ReportInstanceRepository.class);
    private final ReportCodeGenerator generator = new ReportCodeGenerator(instances);
    private final ReportCodeContextLoader contextLoader = mock(ReportCodeContextLoader.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    private final ReportConfigRepository configs = mock(ReportConfigRepository.class);
    private final ReportApprovalService service = new ReportApprovalService(instances, configs,
            mock(DocSignatureRepository.class), mock(DocumentSignerRegistry.class), generator, contextLoader,
            mock(ApprovalEngine.class), mock(TaskFacadeService.class), messages);

    private final ReportConfig config = ReportConfig.builder().reportConfigId(33L).code("CLGXK")
            .codePattern("CLGXK/{NNN}/{yyyy}/{orgCode}").codeSeqScope(ReportCodeGenerator.SCOPE_ORG).build();

    ReportApprovalAssignCodeTest() {
        when(contextLoader.load(any(), any(), any())).thenReturn(Map.of("orgcode", "CC-HN"));
        when(instances.maxCodeSeq(eq(33L), eq(9L), any(), any())).thenReturn(0);
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
    }

    private static ReportInstance instance() {
        return ReportInstance.builder().reportInstanceId(62L).orgId(9L).time(java.time.LocalDate.of(2026, 1, 1)).build();
    }

    @Test
    void maDaCo_thiTangStt() {
        when(instances.existsByReportCodeAndReportInstanceIdNot("CLGXK/001/2026/CC-HN", 62L)).thenReturn(true);
        when(instances.existsByReportCodeAndReportInstanceIdNot("CLGXK/002/2026/CC-HN", 62L)).thenReturn(true);
        ReportInstance inst = instance();

        service.assignCode(config, inst, Map.of());

        assertThat(inst.getReportCode()).isEqualTo("CLGXK/003/2026/CC-HN");
        assertThat(inst.getCodeSeq()).isEqualTo(3);
    }

    @Test
    void phamViMatch_khoaDinhNghiaBaoCaoTruocKhiDemVaDemTheoKhuonMa() {
        ReportConfig match = ReportConfig.builder().reportConfigId(57L).code("CLBQG")
                .codePattern("CLBQG/{NNN}/{yyyy}/{orgCode}-{department}").codeSeqScope("MATCH:department").build();
        when(contextLoader.load(any(), any(), any())).thenReturn(Map.of("orgcode", "CCKVI", "department", "KTBQ"));
        when(instances.findCodeSeqsLike(57L, "CLBQG/%/2025/CCKVI-%"))
                .thenReturn(java.util.List.<Object[]>of(new Object[] {"CLBQG/004/2025/CCKVI-ĐK1.KV1", 4}));
        ReportInstance inst = ReportInstance.builder().reportInstanceId(70L).orgId(20L)
                .time(java.time.LocalDate.of(2025, 10, 1)).build();

        service.assignCode(match, inst, Map.of());

        assertThat(inst.getReportCode()).isEqualTo("CLBQG/005/2025/CCKVI-KTBQ");
        org.mockito.InOrder order = org.mockito.Mockito.inOrder(configs, instances);
        order.verify(configs).findByIdForUpdate(57L);
        order.verify(instances).findCodeSeqsLike(57L, "CLBQG/%/2025/CCKVI-%");
    }

    @Test
    void phamViCu_khongKhoaDinhNghiaBaoCao() {
        service.assignCode(config, instance(), Map.of());
        verify(configs, never()).findByIdForUpdate(any());
    }

    @Test
    void mauKhongCoStt_maTrung_thiBaoLoi() {
        ReportConfig noSeq = ReportConfig.builder().reportConfigId(33L).code("CLGXK").codePattern("CLGXK/{orgCode}")
                .codeSeqScope(ReportCodeGenerator.SCOPE_ORG).build();
        when(instances.existsByReportCodeAndReportInstanceIdNot("CLGXK/CC-HN", 62L)).thenReturn(true);
        ReportInstance inst = instance();

        assertThatThrownBy(() -> service.assignCode(noSeq, inst, Map.of()))
                .isInstanceOf(ValidationException.class).hasMessage("reportInstance.code.duplicate");
        assertThat(inst.getReportCode()).isNull();
    }
}
