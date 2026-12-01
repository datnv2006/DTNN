package com.fis.category.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fis.category.dto.DocFieldKeyDto;
import com.fis.core.helper.MessageHelper;
import com.fis.integration.entity.ItgEndpoint;
import com.fis.integration.repository.ItgEndpointRepository;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class DocFieldKeySourceValidatorTest {
    private final ApDomainRepository domains = mock(ApDomainRepository.class);
    private final ItgEndpointRepository endpoints = mock(ItgEndpointRepository.class);
    private final DocFieldKeySourceValidator validator = new DocFieldKeySourceValidator(domains, endpoints, mock(MessageHelper.class));

    @ParameterizedTest
    @ValueSource(strings = {
        "SELECT 1 AS VALUE, 'Một' AS LABEL FROM DUAL",
        "select VALUE, LABEL from OPTIONS where ID = :parentId",
        "SELECT ID VALUE, NAME LABEL FROM GOODS UNION ALL SELECT ID, NAME FROM OLD_GOODS",
        "SELECT ID AS VALUE, 'DELETE' AS LABEL FROM GOODS WHERE PARENT_ID=:id",
        "SELECT ID AS \"VALUE\", NAME AS \"LABEL\" FROM GOODS START WITH PARENT_ID IS NULL CONNECT BY PRIOR ID=PARENT_ID"
    })
    void acceptsSelectWithNamedOutputAndParameters(String sql) { assertThat(DocFieldKeySourceValidator.allowedSql(sql)).isTrue(); }

    @ParameterizedTest
    @ValueSource(strings = {"DELETE FROM GOODS", "SELECT 1 VALUE, 2 LABEL FROM DUAL;", "SELECT * FROM GOODS",
        "SELECT ID VALUE FROM GOODS", "SELECT ( FROM DUAL", "SELECT DBMS_RANDOM.VALUE VALUE, NAME LABEL FROM GOODS",
        "SELECT ID VALUE, NAME LABEL FROM GOODS FOR UPDATE", "SELECT ID VALUE, NAME LABEL FROM GOODS -- comment",
        "WITH X AS (SELECT 1 FROM DUAL) SELECT 1 VALUE, 2 LABEL FROM X"})
    void rejectsInvalidSourceSqlAtSave(String sql) { assertThat(DocFieldKeySourceValidator.allowedSql(sql)).isFalse(); }

    @Test
    void requiresAnActiveLookupAndExistingDomainAndRole() {
        var dto = DocFieldKeyDto.builder().fieldKey("KEY").sourceKind("API").sourceRef("EP").build();
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        when(endpoints.findByCodeAndActive("EP", 1)).thenReturn(Optional.of(ItgEndpoint.builder().endpointType("EXTERNAL_SEND").build()));
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        when(endpoints.findByCodeAndActive("EP", 1)).thenReturn(Optional.of(ItgEndpoint.builder().endpointType("INTERNAL_LOOKUP").build()));
        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
        dto.setSourceKind("AP_DOMAIN"); dto.setSourceRef("UNIT");
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        when(domains.findByTypeActive("UNIT")).thenReturn(List.of(ApDomain.builder().code("5").build()));
        dto.setLinkType("DECISION");
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        when(domains.findByTypeActive("LINK_TYPE")).thenReturn(List.of(ApDomain.builder().code("DECISION").build()));
        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @Test
    void noneIsNotAllowedAsASharedKeyRoleEvenWhenTheCatalogHasIt() {
        when(domains.findByTypeActive("LINK_TYPE")).thenReturn(List.of(ApDomain.builder().code("NONE").build(),
                ApDomain.builder().code("DECISION").build()));
        var dto = DocFieldKeyDto.builder().fieldKey("KEY").linkType("NONE").build();
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        dto.setLinkType("none");
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        dto.setLinkType("DECISION");
        assertThatCode(() -> validator.validate(dto)).doesNotThrowAnyException();
    }

    @Test
    void enforcesRequiredReferenceAndUtf8ByteLimitWithoutExecutingSql() {
        var dto = DocFieldKeyDto.builder().fieldKey("KEY").sourceKind("SQL").build();
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        dto.setSourceRef("SELECT 1 VALUE, '" + "ệ".repeat(700) + "' LABEL FROM DUAL");
        assertThatThrownBy(() -> validator.validate(dto)).isInstanceOf(ValidationException.class);
        verifyNoInteractions(endpoints, domains);
    }
}
