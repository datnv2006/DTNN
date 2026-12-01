package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeFieldConfigDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** Ô số nhận chữ ⇒ lỗi tiếng Việt theo nhãn ô, không lộ NumberFormatException; MIN/REGEX biểu đạt "> 0". */
class DocFieldValidationServiceNumberTest {
    private static final String KEY = "INSPECTED_QTY";
    private static final String OTHER = "SAMPLE_QTY";
    private final DocFieldValidationService service = new DocFieldValidationService(
            mock(MessageHelper.class), mock(DocUniqueValueChecker.class));

    private static DocFieldRuleConfigDto rule(String kind, String param) {
        var rule = new DocFieldRuleConfigDto();
        rule.setFieldKey(KEY);
        rule.setRuleKind(kind);
        rule.setRuleParam(param);
        rule.setSeverity("ERROR");
        return rule;
    }

    private static DocFieldRuleConfigDto compare(String op) {
        var rule = rule("COMPARE", null);
        rule.setCompareField(OTHER);
        rule.setCompareOp(op);
        return rule;
    }

    private static DocTypeConfigDto config(DocFieldRuleConfigDto... rules) {
        var a = new DocTypeFieldConfigDto();
        a.setFieldKey(KEY);
        var b = new DocTypeFieldConfigDto();
        b.setFieldKey(OTHER);
        var config = new DocTypeConfigDto();
        config.setCode("X");
        config.setFields(List.of(a, b));
        config.setDataTypeByFieldKey(Map.of(KEY, "NUMBER", OTHER, "NUMBER"));
        config.setLabelByFieldKey(Map.of(KEY, "Khối lượng thực tế", OTHER, "Khối lượng mẫu"));
        config.setRules(List.of(rules));
        return config;
    }

    private static DocHeaderDto value(String qty, String other) {
        return DocHeaderDto.builder().direction("IMPORT").attrs(Map.of(KEY, qty, OTHER, other)).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "12a", "1,5x", "--3"})
    void minRuleOnTextReportsVietnameseFieldError(String text) {
        var config = config(rule("MIN", "0"));
        var header = value(text, "1");
        assertThatThrownBy(() -> service.validate(config, header))
                .isInstanceOf(ValidationException.class).hasMessage("Khối lượng thực tế phải là số");
    }

    @Test
    void compareRuleOnTextNamesTheFieldHoldingTheBadValue() {
        var config = config(compare("LTE"));
        var badQty = value("abc", "5");
        assertThatThrownBy(() -> service.validate(config, badQty))
                .isInstanceOf(ValidationException.class).hasMessage("Khối lượng thực tế phải là số");
        var badOther = value("3", "xyz");
        assertThatThrownBy(() -> service.validate(config, badOther))
                .isInstanceOf(ValidationException.class).hasMessage("Khối lượng mẫu phải là số");
    }

    @Test
    void validNumbersStillPassAndFail() {
        var config = config(rule("MIN", "0"), compare("LTE"));
        assertThatCode(() -> service.validate(config, value("2.5", "5"))).doesNotThrowAnyException();
        var negative = value("-1", "5");
        assertThatThrownBy(() -> service.validate(config, negative)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("Khối lượng thực tế");
    }

    @Test
    void regexRuleExpressesStrictlyGreaterThanZero() {
        var config = config(rule("REGEX", "^(0*[1-9][0-9]*(\\.[0-9]+)?|0*\\.[0-9]*[1-9][0-9]*)$"));
        assertThatCode(() -> service.validate(config, value("0.5", "1"))).doesNotThrowAnyException();
        var zero = value("0", "1");
        assertThatThrownBy(() -> service.validate(config, zero)).isInstanceOf(ValidationException.class);
        var zeros = value("0.00", "1");
        assertThatThrownBy(() -> service.validate(config, zeros)).isInstanceOf(ValidationException.class);
    }
}
