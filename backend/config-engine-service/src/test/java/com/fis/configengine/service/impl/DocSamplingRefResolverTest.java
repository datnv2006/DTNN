package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeFieldConfigDto;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DocSamplingRefResolverTest {
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final com.fis.configengine.service.DocTypePolicyService policies =
            mock(com.fis.configengine.service.DocTypePolicyService.class);
    private final DocSamplingRefResolver resolver = new DocSamplingRefResolver(jdbc, policies);

    /** ACTION_POLICY.derivedRefDocTypes seed 30/10: SAMPLING_MINUTES_NO ← BBLM, BBLM_VT. */
    private static final Map<String, List<String>> DERIVED = Map.of("SAMPLING_MINUTES_NO", List.of("BBLM", "BBLM_VT"));

    @org.junit.jupiter.api.BeforeEach
    void configured() {
        when(policies.derivedRefDocTypes(any(), any())).thenReturn(DERIVED);
    }

    private static DocTypeConfigDto config(String readonlyWhen) {
        DocTypeFieldConfigDto field = new DocTypeFieldConfigDto();
        field.setFieldKey("SAMPLING_MINUTES_NO");
        field.setReadonlyWhen(readonlyWhen);
        DocTypeConfigDto config = new DocTypeConfigDto();
        config.setFields(List.of(field));
        return config;
    }

    private static DocHeaderDto dto(Map<String, String> attrs) {
        DocHeaderDto dto = new DocHeaderDto();
        dto.setAttrs(attrs);
        return dto;
    }

    @Test
    void emptyLockedFieldTakesTheLatestSamplingMinutesOfTheSameFlow() {
        when(jdbc.queryForList(anyString(), eq(Map.of("pid", "p1", "types", List.of("BBLM", "BBLM_VT"))), eq(String.class)))
                .thenReturn(List.of("BBLM-0004-2026-CCKVX-QLCL", "BBLM-0001-2026-CCKVX-QLCL"));
        DocHeaderDto dto = dto(Map.of("DOC_NO", "12/PNK"));

        resolver.fill(config("ALWAYS"), "p1", dto);

        assertEquals("BBLM-0004-2026-CCKVX-QLCL", dto.getAttrs().get("SAMPLING_MINUTES_NO"));
        assertEquals("12/PNK", dto.getAttrs().get("DOC_NO"));
    }

    @Test
    void storedValueIsKept() {
        DocHeaderDto dto = dto(Map.of("SAMPLING_MINUTES_NO", "OLD"));

        resolver.fill(config("ALWAYS"), "p1", dto);

        assertEquals("OLD", dto.getAttrs().get("SAMPLING_MINUTES_NO"));
        verifyNoInteractions(jdbc);
    }

    @Test
    void userSelectableFieldOrMissingFlowIsNotDerived() {
        DocHeaderDto dto = dto(Map.of());

        resolver.fill(config(null), "p1", dto);
        resolver.fill(config("ALWAYS"), null, dto);

        assertFalse(dto.getAttrs().containsKey("SAMPLING_MINUTES_NO"));
        verifyNoInteractions(jdbc);
    }

    @Test
    void withoutDerivedRefDocTypesNothingIsDerived() {
        when(policies.derivedRefDocTypes(any(), any())).thenReturn(Map.of());
        DocHeaderDto dto = dto(Map.of());

        resolver.fill(config("ALWAYS"), "p1", dto);

        assertFalse(dto.getAttrs().containsKey("SAMPLING_MINUTES_NO"));
        verifyNoInteractions(jdbc);
    }

    @Test
    void noSamplingMinutesYetLeavesTheFieldEmpty() {
        when(jdbc.queryForList(anyString(), anyMap(), eq(String.class))).thenReturn(List.of());
        DocHeaderDto dto = dto(null);

        resolver.fill(config("ALWAYS"), "p1", dto);

        assertNull(dto.getAttrs());
    }
}
