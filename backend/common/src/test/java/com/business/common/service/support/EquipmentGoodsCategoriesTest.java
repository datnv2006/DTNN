package com.business.common.service.support;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Loại hàng thiết bị đọc từ AP_DOMAIN EQUIPMENT_GOODS_CATEGORY: so mã không phân biệt hoa/thường; chưa khai ⇒ không loại nào. */
class EquipmentGoodsCategoriesTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

    @SuppressWarnings("unchecked")
    private EquipmentGoodsCategories with(String... codes) {
        when(jdbc.query(anyString(), any(RowMapper.class), eq(EquipmentGoodsCategories.TYPE)))
                .thenReturn(Arrays.stream(codes).map(c -> new ApDomainCatalog.Entry(c, null, null)).toList());
        return new EquipmentGoodsCategories(new ApDomainCatalog(jdbc));
    }

    @Test
    void matchesConfiguredCodesIgnoringCaseAndSpaces() {
        EquipmentGoodsCategories equipment = with("VT", "vt-chcn");
        assertThat(equipment.isEquipment(" vt ")).isTrue();
        assertThat(equipment.isEquipment("VT-CHCN")).isTrue();
        assertThat(equipment.isEquipment("LT")).isFalse();
        assertThat(equipment.isEquipment("SPECIAL")).as("không đoán theo tiền tố — SPECIAL chưa khai").isFalse();
        assertThat(equipment.isEquipment(null)).isFalse();
        assertThat(equipment.codeList()).containsExactlyInAnyOrder("VT", "VT-CHCN");
    }

    @Test
    void noRowsMeansNothingIsEquipment() {
        EquipmentGoodsCategories equipment = with();
        assertThat(equipment.isEquipment("VT")).isFalse();
        assertThat(equipment.codeList()).isEqualTo(List.of());
    }
}
