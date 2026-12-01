package com.fis.category.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fis.category.dto.WarehouseMinistryDto;
import com.fis.category.entity.Warehouse;
import com.fis.category.repository.WarehouseRepository;
import com.fis.core.helper.MessageHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/** Kiểm luật Bộ/ngành của Danh mục kho (spec 004 Bảng T1, giả định 1.4.8). */
@ExtendWith(MockitoExtension.class)
class WarehouseMinistryResolverTest {
    @Mock WarehouseRepository repository;
    @Mock ApDomainRepository apDomainRepository;
    @Mock MessageHelper messageHelper;
    WarehouseMinistryResolver resolver;

    private final Warehouse bca = Warehouse.builder().id(253L).code("BCA").name("Bộ Công an").build();
    private final Warehouse cucBca = Warehouse.builder().id(300L).code("CUC_BCA_1").parentId(253L).whLevel("DEPT").build();
    private final Warehouse loBca = Warehouse.builder().id(301L).code("LO_1").parentId(300L).whLevel("LOT").build();
    private final Warehouse cucBtc = Warehouse.builder().id(120L).code("WH_CUC_01").whLevel("DEPT").build();
    private final Warehouse legacyRoot = Warehouse.builder().id(141L).code("CC-SON-TAY").whLevel("BRANCH").build();

    @BeforeEach
    void setUp() {
        resolver = new WarehouseMinistryResolver(repository, apDomainRepository, messageHelper);
    }

    @Test
    void isMinistryNode_onlyRootWithoutLevel() {
        assertThat(WarehouseMinistryResolver.isMinistryNode(bca)).isTrue();
        assertThat(WarehouseMinistryResolver.isMinistryNode(cucBca)).isFalse();
        assertThat(WarehouseMinistryResolver.isMinistryNode(cucBtc)).isFalse();
        Warehouse nullLevelChild = Warehouse.builder().id(295L).code("E2E_KHO_BCA").parentId(253L).build();
        assertThat(WarehouseMinistryResolver.isMinistryNode(nullLevelChild)).isFalse();
    }

    @Test
    void ministryOf_followsTableT1() {
        Map<Long, Warehouse> byId = Map.of(253L, bca, 300L, cucBca, 301L, loBca, 120L, cucBtc, 141L, legacyRoot);

        assertThat(resolver.ministryOf(bca, byId)).isEqualTo("BCA");
        assertThat(resolver.ministryOf(cucBca, byId)).isEqualTo("BCA");
        assertThat(resolver.ministryOf(loBca, byId)).isEqualTo("BCA");
        assertThat(resolver.ministryOf(cucBtc, byId)).isEqualTo("BTC");
        assertThat(resolver.ministryOf(legacyRoot, byId)).isEqualTo("BTC");
    }

    @Test
    void ministryOf_stopsOnParentCycle() {
        Warehouse a = Warehouse.builder().id(1L).code("A").parentId(2L).whLevel("DEPT").build();
        Warehouse b = Warehouse.builder().id(2L).code("B").parentId(1L).whLevel("BRANCH").build();

        assertThat(resolver.ministryOf(a, Map.of(1L, a, 2L, b))).isEqualTo("BTC");
    }

    @Test
    void options_btcFirstThenDtqgOnly() {
        when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(List.of(
                domain("BCA", "Bộ Công an", "DTQG"),
                domain("BGTVT", "Bộ Giao thông vận tải", "BGTVT"),
                domain("BTC", "Bộ Tài chính", "BTC"),
                domain("BYT", "Bộ Y tế", "DTQG")));

        List<WarehouseMinistryDto> options = resolver.options();

        assertThat(options).extracting(WarehouseMinistryDto::getCode).containsExactly("BTC", "BCA", "BYT");
        assertThat(options.get(0).getName()).isEqualTo("Bộ Tài chính");
    }

    @Test
    void options_btcNameFallbackWhenNotInDomain() {
        when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(List.of(
                domain("BQP", "Bộ Quốc phòng", "DTQG")));

        List<WarehouseMinistryDto> options = resolver.options();

        assertThat(options).extracting(WarehouseMinistryDto::getCode).containsExactly("BTC", "BQP");
        assertThat(options.get(0).getName()).isEqualTo("Bộ Tài chính");
    }

    @Test
    void parentIdFor_btcHasNoParent_otherMinistryUsesItsNode() {
        when(repository.findFirstByCodeAndParentIdIsNullAndWhLevelIsNull("BCA")).thenReturn(java.util.Optional.of(bca));

        assertThat(resolver.parentIdFor("BTC")).isNull();
        assertThat(resolver.parentIdFor("BCA")).isEqualTo(253L);
    }

    @Test
    void parentIdFor_ministryWithoutNode_rejectsWithoutCreatingNode() {
        when(repository.findFirstByCodeAndParentIdIsNullAndWhLevelIsNull("BTN")).thenReturn(java.util.Optional.empty());
        when(messageHelper.getMessage("warehouse.validation.ministry.notInitialized", "BTN"))
                .thenReturn("warehouse.validation.ministry.notInitialized");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> resolver.parentIdFor("BTN"))
                .isInstanceOf(jakarta.validation.ValidationException.class)
                .hasMessage("warehouse.validation.ministry.notInitialized");
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void requireOption_rejectsUnknownAndNonDtqgMinistry() {
        when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(List.of(
                domain("BCA", "Bộ Công an", "DTQG"),
                domain("BGTVT", "Bộ Giao thông vận tải", "BGTVT")));
        when(messageHelper.getMessage("warehouse.validation.ministry.invalid"))
                .thenReturn("warehouse.validation.ministry.invalid");

        resolver.requireOption("BCA");
        resolver.requireOption("BTC");
        for (String code : List.of("XYZ", "BGTVT")) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> resolver.requireOption(code))
                    .as(code)
                    .isInstanceOf(jakarta.validation.ValidationException.class)
                    .hasMessage("warehouse.validation.ministry.invalid");
        }
    }

    @Test
    void matchImportValue_acceptsCodeNameOrDisplayLabel_blankIsBtc() {
        when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(List.of(
                domain("BCA", "Bộ Công an", "DTQG"),
                domain("BTC", "Bộ Tài chính", "BTC")));

        assertThat(resolver.matchImportValue(null)).isEqualTo("BTC");
        assertThat(resolver.matchImportValue("  ")).isEqualTo("BTC");
        for (String value : List.of("BCA", "bca", "bộ  công an", "BCA — Bộ Công an", "BCA - Bộ Công an")) {
            assertThat(resolver.matchImportValue(value)).as(value).isEqualTo("BCA");
        }
        assertThat(resolver.matchImportValue("Bộ Tài chính")).isEqualTo("BTC");
    }

    @Test
    void matchImportValue_unknownMinistry_rejects() {
        when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(List.of(
                domain("BCA", "Bộ Công an", "DTQG"),
                domain("BGTVT", "Bộ Giao thông vận tải", "BGTVT")));
        when(messageHelper.getMessage("warehouse.import.ministry.notFound", "Bộ ABC"))
                .thenReturn("warehouse.import.ministry.notFound");

        for (String value : List.of("Bộ ABC")) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> resolver.matchImportValue(value))
                    .isInstanceOf(jakarta.validation.ValidationException.class)
                    .hasMessage("warehouse.import.ministry.notFound");
        }
    }

    @Test
    void displayLabels_codeDashName() {
        when(apDomainRepository.findByTypeActive("MINISTRY")).thenReturn(List.of(
                domain("BCA", "Bộ Công an", "DTQG")));

        assertThat(resolver.displayLabels())
                .containsEntry("BTC", "BTC — Bộ Tài chính")
                .containsEntry("BCA", "BCA — Bộ Công an");
    }

    private static ApDomain domain(String code, String name, String value) {
        return ApDomain.builder().type("MINISTRY").code(code).name(name).value(value).status(1).build();
    }
}
