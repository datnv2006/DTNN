package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeFieldConfigDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Câu báo lỗi luật COMPARE chèn được giá trị hai ô (phase H 30/10, md PNK ô 12b "báo lỗi nêu cả hai số"): MSG_KEY
 * {@code {0}} nhãn ô kiểm, {@code {1}} giá trị ô kiểm, {@code {2}} nhãn ô đem so, {@code {3}} giá trị ô đem so. Luật cũ
 * (câu không tham số / không MSG_KEY) giữ nguyên câu.
 */
class DocFieldValidationServiceCompareMessageTest {

    private final MessageHelper messages = mock(MessageHelper.class);
    private final DocFieldValidationService service =
            new DocFieldValidationService(messages, mock(DocUniqueValueChecker.class));

    private static DocTypeConfigDto config(String msgKey) {
        var rule = new DocFieldRuleConfigDto();
        rule.setFieldKey("WH_USED_AREA");
        rule.setRuleKind("COMPARE");
        rule.setCompareField("WH_REMAINING_CAPACITY");
        rule.setCompareOp("LTE");
        rule.setMsgKey(msgKey);
        rule.setSeverity("ERROR");
        var used = new DocTypeFieldConfigDto();
        used.setFieldKey("WH_USED_AREA");
        var remaining = new DocTypeFieldConfigDto();
        remaining.setFieldKey("WH_REMAINING_CAPACITY");
        var c = new DocTypeConfigDto();
        c.setCode("ANY_DOC");
        c.setFields(List.of(used, remaining));
        c.setDataTypeByFieldKey(Map.of("WH_USED_AREA", "NUMBER", "WH_REMAINING_CAPACITY", "NUMBER"));
        c.setLabelByFieldKey(Map.of("WH_USED_AREA", "Tích lượng kho sử dụng (m²)",
                "WH_REMAINING_CAPACITY", "Tích lượng kho còn lại (m²)"));
        c.setRules(List.of(rule));
        return c;
    }

    private static DocHeaderDto doc(String used, String remaining) {
        return DocHeaderDto.builder().direction("IMPORT")
                .attrs(Map.of("WH_USED_AREA", used, "WH_REMAINING_CAPACITY", remaining)).build();
    }

    @Test
    void literalMessageNamesBothValues() {
        var cfg = config("{0} ({1} m²) không được lớn hơn {2} ({3} m²).");

        var over = doc("90.50", "80.00");

        assertThatThrownBy(() -> service.validate(cfg, over))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Tích lượng kho sử dụng (m²) (90.5 m²) không được lớn hơn Tích lượng kho còn lại (m²) (80 m²).");
        assertThatCode(() -> service.validate(cfg, doc("80", "80"))).doesNotThrowAnyException();
    }

    @Test
    void messageKeyReceivesBothValuesAsArguments() {
        when(messages.getMessage(eq("msg.area.over"), any(Object[].class))).thenReturn("vượt");

        var cfg = config("msg.area.over");
        var header = doc("90", "80");

        assertThatThrownBy(() -> service.validate(cfg, header))
                .isInstanceOf(ValidationException.class).hasMessage("vượt");
        verify(messages).getMessage("msg.area.over", "Tích lượng kho sử dụng (m²)", "90", "Tích lượng kho còn lại (m²)",
                "80");
    }

    @Test
    void ruleWithoutMessageKeepsTheDefaultSentence() {
        var header = doc("90", "80");
        var defaultCfg = config(null);
        var literalCfg = config("{0} sai.");

        assertThatThrownBy(() -> service.validate(defaultCfg, header))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Tích lượng kho sử dụng (m²) phải nhỏ hơn hoặc bằng Tích lượng kho còn lại (m²)");
        assertThatThrownBy(() -> service.validate(literalCfg, header))
                .isInstanceOf(ValidationException.class).hasMessage("Tích lượng kho sử dụng (m²) sai.");
    }
}
