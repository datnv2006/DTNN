package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * Luật UNIQUE khai {@code GRID_KEY} chỉ xét đúng lưới đó (checklist xuất hàng 1.13): BBGN_X có hai lưới Bên giao / Bên nhận
 * cùng cột Họ tên — trước đây luật của lưới này bị áp sang lưới kia và báo trùng nhầm.
 */
class DocFieldValidationServiceUniqueGridKeyTest {

    private final MessageHelper messages = mock(MessageHelper.class, invocation -> invocation.getArgument(0));
    private final DocUniqueValueChecker checker = mock(DocUniqueValueChecker.class);
    private final DocFieldValidationService service = new DocFieldValidationService(messages, checker);

    private static DocTypeConfigDto config(String gridKey) {
        DocFieldRuleConfigDto rule = new DocFieldRuleConfigDto();
        rule.setFieldKey("FULL_NAME");
        rule.setGridKey(gridKey);
        rule.setRuleKind("UNIQUE");
        rule.setSeverity("ERROR");
        DocTypeConfigDto config = new DocTypeConfigDto();
        config.setCode("BBGN_X");
        config.setRules(List.of(rule));
        return config;
    }

    private static Map<String, String> person(String name) {
        return Map.of("FULL_NAME", name);
    }

    /** Bên giao không trùng; Bên nhận có hai dòng cùng tên. */
    private static DocHeaderDto dto() {
        Map<String, List<Map<String, String>>> grids = new LinkedHashMap<>();
        grids.put("MEMBERS_GIVER", List.of(person("An"), person("Bình")));
        grids.put("MEMBERS_RECEIVER", List.of(person("Cường"), person("Cường")));
        return DocHeaderDto.builder().docHeaderId(1L).direction("EXPORT").attrs(Map.of()).gridAttrs(grids).build();
    }

    @Test
    @DisplayName("luật của lưới Bên giao không báo trùng của lưới Bên nhận")
    void ruleOfOneGridIgnoresAnotherGrid() {
        assertThatCode(() -> service.validate(config("MEMBERS_GIVER"), dto())).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("luật của lưới Bên nhận vẫn bắt dòng trùng trong chính lưới đó")
    void ruleStillCatchesDuplicateInsideItsOwnGrid() {
        var config = config("MEMBERS_RECEIVER");
        var dto = dto();
        assertThatThrownBy(() -> service.validate(config, dto))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("tên lưới so không phân biệt hoa thường")
    void gridKeyIsCaseInsensitive() {
        var config = config("members_receiver");
        var dto = dto();
        assertThatThrownBy(() -> service.validate(config, dto))
                .isInstanceOf(ValidationException.class);
    }
}
