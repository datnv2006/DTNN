package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeFieldConfigDto;
import com.fis.configengine.service.DocFieldOptionService;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DocSourceDefaultPolicyTest {
    private final DocFieldOptionService options = mock(DocFieldOptionService.class);
    private final DocFieldPolicyService policy = new DocFieldPolicyService(options);

    private static DocTypeConfigDto config(String code, String key, String readonly) {
        DocTypeFieldConfigDto field = new DocTypeFieldConfigDto();
        field.setFieldKey(key);
        field.setDefaultExpr("SOURCE_VALUE()");
        field.setReadonlyWhen(readonly);
        DocTypeConfigDto config = new DocTypeConfigDto();
        config.setCode(code);
        config.setFields(List.of(field));
        return config;
    }

    private static DocHeaderDto dto(Map<String, String> attrs) {
        DocHeaderDto dto = new DocHeaderDto();
        dto.setAttrs(attrs == null ? null : new LinkedHashMap<>(attrs));
        return dto;
    }

    @Test
    void resolvesConfiguredSourceForDifferentDocumentTypesAndFieldKeys() {
        for (String code : List.of("TEST_IMPORT", "TEST_EXPORT")) {
            for (String key : List.of("USER_UNIT", "USER_SITE")) {
                when(options.getOptions(eq(code), eq(key), isNull(), anyMap()))
                        .thenReturn(List.of(DocFieldOptionDto.builder().value("UNIT-7").label("Đơn vị").build()));
                DocHeaderDto dto = dto(null);
                policy.apply(config(code, key, null), dto, Map.of(), "IMPORT", false);
                assertEquals("UNIT-7", dto.getAttrs().get(key));
                verify(options).getOptions(eq(code), eq(key), isNull(), argThat(ctx -> "CREATE".equals(ctx.get("FORM_MODE"))));
            }
        }
    }

    @Test
    void readonlySourceIsAuthoritativeOnCreateAndPassesOtherDefaultsToTheSource() {
        DocTypeConfigDto config = config("TEST", "USER_UNIT", "ALWAYS");
        DocTypeFieldConfigDto year = new DocTypeFieldConfigDto();
        year.setFieldKey("YEAR");
        year.setDefaultExpr("'2026'");
        config.setFields(List.of(year, config.getFields().get(0)));
        when(options.getOptions(eq("TEST"), eq("USER_UNIT"), isNull(), anyMap()))
                .thenReturn(List.of(DocFieldOptionDto.builder().value("ACTUAL").build()));
        DocHeaderDto dto = dto(Map.of("USER_UNIT", "client override"));
        policy.apply(config, dto, Map.of(), "EXPORT", false);
        assertEquals("ACTUAL", dto.getAttrs().get("USER_UNIT"));
        verify(options).getOptions(eq("TEST"), eq("USER_UNIT"), isNull(), argThat(ctx -> "2026".equals(ctx.get("YEAR"))));
    }

    @Test
    void editableDefaultKeepsExplicitlyEnteredValue() {
        DocHeaderDto dto = dto(Map.of("USER_UNIT", "user value"));
        policy.apply(config("TEST", "USER_UNIT", null), dto, Map.of(), "IMPORT", false);
        assertEquals("user value", dto.getAttrs().get("USER_UNIT"));
        verifyNoInteractions(options);
    }

    @Test
    void editingReadonlySourceKeepsStoredValueEvenIfItIsMissing() {
        for (Map<String, String> stored : List.of(Map.of("USER_UNIT", "OLD"), Map.<String, String>of())) {
            DocHeaderDto dto = dto(Map.of("USER_UNIT", "new login value", "NOTE", "new note"));
            policy.apply(config("TEST", "USER_UNIT", "ALWAYS"), dto, stored, "EXPORT", true);
            assertFalse(dto.getAttrs().containsKey("USER_UNIT"));
            assertEquals("new note", dto.getAttrs().get("NOTE"));
        }
        verifyNoInteractions(options);
    }

    @Test
    void editableSourceOnEditDoesNotQueryLoginDefault() {
        DocHeaderDto dto = dto(Map.of("USER_UNIT", "edited value"));
        policy.apply(config("TEST", "USER_UNIT", null), dto, Map.of("USER_UNIT", "OLD"), "IMPORT", true);
        assertEquals("edited value", dto.getAttrs().get("USER_UNIT"));
        verifyNoInteractions(options);
    }

    @Test
    void emptyOrAmbiguousSourceDoesNotPickAnArbitraryResult() {
        for (List<DocFieldOptionDto> results : List.of(List.<DocFieldOptionDto>of(),
                List.of(DocFieldOptionDto.builder().value("A").build(), DocFieldOptionDto.builder().value("B").build()))) {
            when(options.getOptions(eq("TEST"), eq("USER_UNIT"), isNull(), anyMap())).thenReturn(results);
            DocHeaderDto dto = dto(Map.of());
            policy.apply(config("TEST", "USER_UNIT", null), dto, Map.of(), "IMPORT", false);
            assertFalse(dto.getAttrs().containsKey("USER_UNIT"));
        }
    }

    @Test
    void sourceExpressionHasExplicitSignatureAndIsDeferredByPureEvaluator() {
        assertTrue(DocFieldExpressionEvaluator.isSourceDefault(" source_value ( ) "));
        assertFalse(DocFieldExpressionEvaluator.isSourceDefault("SOURCE_VALUE(X)"));
        assertTrue(DocFieldExpressionEvaluator.evalDefault("SOURCE_VALUE()", Map.of(), Map.of()).isEmpty());
    }
}
