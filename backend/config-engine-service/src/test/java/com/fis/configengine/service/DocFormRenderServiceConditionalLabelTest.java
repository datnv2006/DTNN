package com.fis.configengine.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fis.configengine.dto.DocFormFieldRenderDto;
import com.fis.configengine.dto.DocFormRenderDto;
import com.fis.configengine.entity.DocFieldRule;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocFieldRuleRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeGridRepository;
import com.fis.configengine.repository.DocTypeLookupMapRepository;
import com.fis.configengine.repository.DocTypeLookupRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.repository.DocTypeSectionRepository;
import com.fis.configengine.service.approval.DocSignPermission;
import com.fis.configengine.service.impl.DocExecutionStatusService;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.core.helper.MessageHelper;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Ô tham chiếu QĐ mang nhãn theo hình thức (0-thiet-ke-tong-quan.md §4.4.1): /render trả LABEL đã phân giải theo
 * METHOD — form mới lấy METHOD từ tham số mở form, bản ghi đã có lấy METHOD của chính bản ghi.
 */
class DocFormRenderServiceConditionalLabelTest {

    private static final long TYPE_ID = 386L;
    private static final String BASE = "Số QĐ giao NV nhập hàng";

    private DocHeaderRepository headerRepo;
    private DocWorkflowSupport workflow;
    private DocFormRenderService service;

    @BeforeEach
    void setUp() {
        DocTypeRepository typeRepo = mock(DocTypeRepository.class);
        DocTypeFieldRepository fieldRepo = mock(DocTypeFieldRepository.class);
        DocTypeSectionRepository sectionRepo = mock(DocTypeSectionRepository.class);
        DocTypeGridRepository gridRepo = mock(DocTypeGridRepository.class);
        DocFieldKeyRepository keyRepo = mock(DocFieldKeyRepository.class);
        DocFieldRuleRepository ruleRepo = mock(DocFieldRuleRepository.class);
        headerRepo = mock(DocHeaderRepository.class);
        workflow = mock(DocWorkflowSupport.class);
        when(typeRepo.findByCodeIgnoreCase(any()))
                .thenReturn(Optional.of(DocType.builder().docTypeId(TYPE_ID).code("LNK").build()));
        when(fieldRepo.findByDocTypeId(TYPE_ID)).thenReturn(List.of(
                DocTypeField.builder().docTypeFieldId(1L).docTypeId(TYPE_ID).fieldKey("DECISION_NO").label(BASE)
                        .sectionCode("S01").sortOrder(1).widget("SELECT").status(1).build(),
                DocTypeField.builder().docTypeFieldId(2L).docTypeId(TYPE_ID).fieldKey("CONTRACT_NO").label("Số hợp đồng")
                        .sectionCode("S01").sortOrder(2).widget("SELECT").status(1).build()));
        when(keyRepo.findByFieldKeyIn(any())).thenReturn(List.of());
        when(ruleRepo.findByDocTypeFieldIdIn(any())).thenReturn(List.of(
                rule(10L, "METHOD IN ('NHAP_DCNB','NHAP_DCGCC')", "Số QĐ điều chuyển / giao NV nhập hàng", 1),
                rule(11L, "METHOD IN ('NHAP_CLKK_DK','NHAP_CLKK_CUC')", "Số QĐ kiểm kê", 2)));
        service = new DocFormRenderService(typeRepo, mock(DocExecutionStatusService.class), mock(DocSignPermission.class),
                fieldRepo, sectionRepo, gridRepo, keyRepo, ruleRepo, headerRepo, workflow, mock(MessageHelper.class),
                mock(DocTypePolicyService.class), mock(DocTypeLookupRepository.class),
                mock(DocTypeLookupMapRepository.class), mock(DocConfiguredAccessService.class));
    }

    private static DocFieldRule rule(Long id, String when, String label, int sort) {
        return DocFieldRule.builder().docFieldRuleId(id).docTypeFieldId(1L).ruleKind("LABEL").applyWhen(when)
                .ruleParam(label).sortOrder(sort).status(1).build();
    }

    private static String label(DocFormRenderDto dto, String key) {
        return dto.getFields().stream().filter(f -> key.equals(f.getFieldKey())).findFirst()
                .map(DocFormFieldRenderDto::getLabel).orElseThrow();
    }

    @Test
    void newFormTakesTheLabelOfTheMethodSentByTheClient() {
        assertThat(label(service.renderForm("LNK", null, null, Map.of("METHOD", "NHAP_DCNB")), "DECISION_NO"))
                .isEqualTo("Số QĐ điều chuyển / giao NV nhập hàng");
        assertThat(label(service.renderForm("LNK", null, null, Map.of("METHOD", "NHAP_CLKK_CUC")), "DECISION_NO"))
                .isEqualTo("Số QĐ kiểm kê");
        assertThat(label(service.renderForm("LNK", null, null, Map.of("METHOD", "NHAP_DTHAU")), "DECISION_NO"))
                .isEqualTo(BASE);
        assertThat(label(service.renderForm("LNK", null, null), "DECISION_NO")).isEqualTo(BASE);
        assertThat(label(service.renderForm("LNK", null, null, Map.of("METHOD", "NHAP_DCNB")), "CONTRACT_NO"))
                .isEqualTo("Số hợp đồng");
    }

    @Test
    void storedRecordMethodWinsOverTheClientContextAndRulesStillReachTheClient() {
        DocHeader h = DocHeader.builder().docHeaderId(5L).docTypeCode("LNK").direction("IMPORT").method("NHAP_CLKK_DK")
                .approvalStatus("DuThao").build();
        when(headerRepo.findById(5L)).thenReturn(Optional.of(h));
        when(workflow.getAttrs(h)).thenReturn(Map.of());

        DocFormRenderDto dto = service.renderForm("LNK", 5L, null, Map.of("METHOD", "NHAP_DCNB"));

        assertThat(label(dto, "DECISION_NO")).isEqualTo("Số QĐ kiểm kê");
        assertThat(dto.getRules()).anyMatch(r -> "LABEL".equals(r.getRuleKind()) && r.getSortOrder() == 1);
    }
}
