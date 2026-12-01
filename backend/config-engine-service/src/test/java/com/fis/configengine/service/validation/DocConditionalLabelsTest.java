package com.fis.configengine.service.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Nhãn ô theo hình thức (0-thiet-ke-tong-quan.md §4.4.1): luật {@code LABEL} — APPLY_WHEN là điều kiện, RULE_PARAM là
 * nhãn. Không khớp ⇒ nhãn gốc; biểu thức hỏng ⇒ không khớp; luật không bị coi là luật kiểm tra.
 */
class DocConditionalLabelsTest {

    static final String DCNB = "Số QĐ điều chuyển / giao NV nhập hàng";
    static final String KK = "Số QĐ kiểm kê";

    static DocFieldRuleConfigDto label(String field, String when, String text, Integer sort) {
        DocFieldRuleConfigDto r = new DocFieldRuleConfigDto();
        r.setFieldKey(field);
        r.setRuleKind("LABEL");
        r.setApplyWhen(when);
        r.setRuleParam(text);
        r.setSortOrder(sort);
        return r;
    }

    static List<DocFieldRuleConfigDto> methodLabels() {
        return List.of(
                label("DECISION_NO", "METHOD IN ('NHAP_CLKK_DK','NHAP_CLKK_CUC')", KK, 2),
                label("DECISION_NO", "METHOD IN ('NHAP_DCNB','NHAP_DCGCC')", DCNB, 1));
    }

    @Test
    void labelFollowsTheMethodOfTheContext() {
        assertThat(DocConditionalLabels.resolve(methodLabels(), Map.of("METHOD", "NHAP_DCNB")))
                .containsEntry("DECISION_NO", DCNB);
        assertThat(DocConditionalLabels.resolve(methodLabels(), Map.of("method", "NHAP_CLKK_CUC")))
                .containsEntry("DECISION_NO", KK);
        assertThat(DocConditionalLabels.resolve(methodLabels(), Map.of("METHOD", "NHAP_DTHAU"))).isEmpty();
        assertThat(DocConditionalLabels.resolve(methodLabels(), Map.of())).isEmpty();
    }

    @Test
    void firstMatchingRuleBySortOrderWinsAndBrokenExpressionNeverMatches() {
        List<DocFieldRuleConfigDto> rules = List.of(
                label("DECISION_NO", "METHOD = 'NHAP_DCNB'", "B", 5),
                label("DECISION_NO", "METHOD = 'NHAP_DCNB'", "A", 1),
                label("CONTRACT_NO", "METHOD = = (", "hỏng", 1));
        Map<String, String> labels = DocConditionalLabels.resolve(rules, Map.of("METHOD", "NHAP_DCNB"));

        assertThat(labels).containsEntry("DECISION_NO", "A").doesNotContainKey("CONTRACT_NO");
    }

    @Test
    void gridColumnLabelIsKeyedByGrid() {
        DocFieldRuleConfigDto r = label("GOODS_ID", "METHOD = 'NHAP_DCNB'", "Hàng điều chuyển", null);
        r.setGridKey("goods");
        assertThat(DocConditionalLabels.resolve(List.of(r), Map.of("METHOD", "NHAP_DCNB")))
                .containsOnlyKeys("GOODS.GOODS_ID");
    }

    @Test
    void validationMessageUsesTheLabelOfTheMethodAndLabelRuleIsNotValidated() {
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        DocFieldValidationService service = new DocFieldValidationService(messages, mock(DocUniqueValueChecker.class));
        DocFieldRuleConfigDto required = new DocFieldRuleConfigDto();
        required.setFieldKey("DECISION_NO");
        required.setRuleKind("REQUIRED");
        DocTypeConfigDto config = new DocTypeConfigDto();
        config.setCode("LNK");
        config.setFields(List.of());
        config.setRules(List.of(required, methodLabels().get(0), methodLabels().get(1)));
        config.setLabelByFieldKey(new HashMap<>(Map.of("DECISION_NO", "Số QĐ giao NV nhập hàng")));
        DocHeaderDto dto = new DocHeaderDto();
        dto.setDirection("IMPORT");
        dto.setMethod("NHAP_CLKK_DK");
        dto.setAttrs(Map.of());

        assertThatThrownBy(() -> service.validate(config, dto)).isInstanceOf(ValidationException.class)
                .hasMessageContaining(KK);
        // Cấu hình gốc không bị đổi nhãn
        assertThat(config.fieldLabel("DECISION_NO")).isEqualTo("Số QĐ giao NV nhập hàng");
    }
}
