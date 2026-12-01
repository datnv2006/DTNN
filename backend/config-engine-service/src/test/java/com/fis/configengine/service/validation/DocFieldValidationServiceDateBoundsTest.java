package com.fis.configengine.service.validation;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeFieldConfigDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** PNK: ngày nhập kho từ hôm nay - 2 đến hôm nay; không được đọc TODAY-2 như ngày ISO. */
class DocFieldValidationServiceDateBoundsTest {
    private static final String KEY = "RECEIVE_DATE";
    private final DocFieldValidationService service = new DocFieldValidationService(
            mock(MessageHelper.class), mock(DocUniqueValueChecker.class));

    private static DocFieldRuleConfigDto rule(String kind, String bound) {
        var rule = new DocFieldRuleConfigDto();
        rule.setFieldKey(KEY);
        rule.setRuleKind(kind);
        rule.setRuleParam(bound);
        rule.setSeverity("ERROR");
        return rule;
    }

    private static DocTypeConfigDto config(String type, DocFieldRuleConfigDto... rules) {
        var field = new DocTypeFieldConfigDto();
        field.setFieldKey(KEY);
        var config = new DocTypeConfigDto();
        config.setCode("PNK");
        config.setFields(List.of(field));
        config.setDataTypeByFieldKey(Map.of(KEY, type));
        config.setLabelByFieldKey(Map.of(KEY, "Ngày nhập kho"));
        config.setRules(List.of(rules));
        return config;
    }

    private static DocHeaderDto value(String value) {
        return DocHeaderDto.builder().direction("IMPORT").attrs(Map.of(KEY, value)).build();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void acceptsAllThreePermittedReceiptDates(int daysAgo) {
        LocalDate today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        var config = config("DATE", rule("MIN", "TODAY-2"), rule("MAX", "TODAY"));
        assertThatCode(() -> service.validate(config, value(today.minusDays(daysAgo).toString())))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsThreeDaysAgoWithBusinessValidationInsteadOfDateParsingFailure() {
        LocalDate today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        var config = config("DATE", rule("MIN", "TODAY-2"), rule("MAX", "TODAY"));
        var threeDaysAgo = value(today.minusDays(3).toString());
        assertThatThrownBy(() -> service.validate(config, threeDaysAgo))
                .isInstanceOf(ValidationException.class).hasMessageContaining("Ngày nhập kho");
    }

    @Test
    void rejectsTomorrowWithBusinessValidation() {
        LocalDate today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        var config = config("DATE", rule("MIN", "TODAY-2"), rule("MAX", "TODAY"));
        var tomorrow = value(today.plusDays(1).toString());
        assertThatThrownBy(() -> service.validate(config, tomorrow))
                .isInstanceOf(ValidationException.class).hasMessageContaining("Ngày nhập kho");
    }

    @Test
    void supportsPositiveOffsetsAndCaseInsensitiveWhitespace() {
        LocalDate today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        assertThatCode(() -> service.validate(config("DATE", rule("MIN", " today + 1 ")),
                value(today.plusDays(1).toString()))).doesNotThrowAnyException();
        assertThatCode(() -> service.validate(config("DATE", rule("MIN", " today - 2 ")),
                value(today.minusDays(2).toString()))).doesNotThrowAnyException();
    }

    @Test
    void preservesAbsoluteDateAndNumericBoundsAndLeavesBlankOptionalValuesToRequiredRule() {
        assertThatCode(() -> service.validate(config("DATE", rule("MIN", "2026-10-19")),
                value("2026-10-19"))).doesNotThrowAnyException();
        assertThatCode(() -> service.validate(config("NUMBER", rule("MIN", "-2")), value("0")))
                .doesNotThrowAnyException();
        assertThatCode(() -> service.validate(config("DATE", rule("MIN", "TODAY-2")), value("")))
                .doesNotThrowAnyException();
    }
}
