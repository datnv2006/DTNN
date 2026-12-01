package com.fis.configengine.service.approval;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.resolve.SignerPlanService;
import com.fis.approval.resolve.SignerPlanService.StepPlan;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.core.helper.MessageHelper;
import com.fis.integration.service.EndpointConfigService;
import jakarta.validation.ValidationException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T-107 D-4: Gửi duyệt chặn khi một bước ký ở nhánh của chứng từ chưa xác định được người ký. */
class DocSignerPlanSubmitGuardTest {

    private SignerPlanService plans;
    private DocApprovalEngineAdapter adapter;
    private DocSignerPlanService service;
    private final DocHeader entity = new DocHeader();

    @BeforeEach
    void setUp() {
        plans = mock(SignerPlanService.class);
        adapter = mock(DocApprovalEngineAdapter.class);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(inv -> inv.getArgument(0) + " "
                + Arrays.toString(Arrays.copyOfRange(inv.getArguments(), 1, inv.getArguments().length)));
        service = new DocSignerPlanService(mock(DocHeaderRepository.class), adapter, mock(DocWorkflowSupport.class), plans,
                mock(DocExtSignService.class), mock(EndpointConfigService.class), messages);
        entity.setDocHeaderId(2593L);
        entity.setProcessKey("NHAP_LTM_DTHAU");
        when(adapter.target(entity, "NHAP_LTM_DTHAU", DocChosenSigners.Mode.STRICT))
                .thenReturn(ApprovalTarget.builder().processKey("NHAP_LTM_DTHAU").build());
        when(adapter.processVariables(entity)).thenReturn(Map.of("docTypeCode", "LNK"));
    }

    private static StepPlan step(String key, String name, String def, List<String> candidates, String chosen, String error) {
        return new StepPlan(key, name, "BRANCH_LEADER", "BRANCH", true, def, def, candidates, chosen, chosen, error);
    }

    private void plan(StepPlan... steps) {
        when(plans.plan(any(), any())).thenReturn(new SignerPlanService.SignerPlan(List.of(steps), List.of()));
    }

    @Test
    void moiBuocCoNguoiKy_choGui() {
        plan(step("LNK_k1", "Người viết", "admin_dtnn", List.of("admin_dtnn"), null, null),
                step("LNK_k5", "Thủ trưởng", null, List.of("demo.lanhdao.hn", "thuong_test"), "demo.lanhdao.hn", null));
        assertThatCode(() -> service.requireResolvedForSubmit(entity)).doesNotThrowAnyException();
    }

    @Test
    void vaiNhieuNguoiGiu_chuaChon_chanNeuBuocVaUngVien() {
        plan(step("LNK_k2", "Phòng TCKT", "demo.ketoan.hn", List.of("demo.ketoan.hn"), null, null),
                step("LNK_k5", "Thủ trưởng", null, List.of("demo.lanhdao.hn", "thuong_test"), null, null));
        assertThatThrownBy(() -> service.requireResolvedForSubmit(entity))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("businessMinutes.submit.signerUnresolved")
                .hasMessageContaining("Thủ trưởng")
                .hasMessageContaining("demo.lanhdao.hn, thuong_test");
    }

    @Test
    void vaiKhongAiGiu_chanKemLyDoCuaBoGiai() {
        plan(step("LNK_k5", "Thủ trưởng", null, List.of(), null, "Bước Thủ trưởng: không ai giữ vai BRANCH_LEADER"));
        assertThatThrownBy(() -> service.requireResolvedForSubmit(entity))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("Thủ trưởng")
                .hasMessageContaining("không ai giữ vai BRANCH_LEADER");
    }
}
