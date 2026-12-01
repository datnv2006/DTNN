package com.fis.inventory.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UnitNameLookupTest {

    private static ApDomain unit(String code, String name) {
        ApDomain row = new ApDomain();
        row.setType("UNIT");
        row.setCode(code);
        row.setName(name);
        return row;
    }

    @Test
    void names_docTheoMaCuaNhomUnit() {
        ApDomainRepository repository = mock(ApDomainRepository.class);
        when(repository.findByTypeActive("UNIT")).thenReturn(List.of(
                unit("5", "kg"), unit(" 11 ", "Tấn"), unit("12", " "), unit(null, "x")));

        Map<String, String> names = new UnitNameLookup(repository).names();

        assertThat(names).containsExactlyInAnyOrderEntriesOf(Map.of("5", "kg", "11", "Tấn"));
    }

    @Test
    void name_theoMa_chuaKhaiGiuMa_trongLaNull() {
        Map<String, String> names = Map.of("5", "kg");

        assertThat(UnitNameLookup.name(names, " 5 ")).isEqualTo("kg");
        assertThat(UnitNameLookup.name(names, "99")).isEqualTo("99");
        assertThat(UnitNameLookup.name(names, "  ")).isNull();
        assertThat(UnitNameLookup.name(names, null)).isNull();
    }
}
