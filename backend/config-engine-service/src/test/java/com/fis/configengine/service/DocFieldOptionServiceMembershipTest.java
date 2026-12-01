package com.fis.configengine.service;

import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DocFieldOptionServiceMembershipTest {
    private final EntityManager entityManager = mock(EntityManager.class);
    private final Query query = mock(Query.class);
    private final DocFieldOptionService service = new DocFieldOptionService(mock(DocTypeRepository.class),
            mock(DocTypeFieldRepository.class), mock(DocFieldKeyRepository.class), mock(MessageHelper.class),
            mock(DocFieldApiOptionLoader.class), mock(PlatformTransactionManager.class), mock(UserDirectory.class));
    private final DocTypeField field = DocTypeField.builder().fieldKey("GOODS_ID").sourceKind("SQL")
            .sourceRef("SELECT GOODS_ID VALUE FROM SYNC_DECISION_DETAIL WHERE DECISION_ID=:DECISION_ID ORDER BY GOODS_ID")
            .build();

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "entityManager", entityManager);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
    }

    @Test
    void checksTheValueInsideTheWholeSourceBeforeApplyingTheResultLimit() {
        when(query.getResultList()).thenReturn(List.of(1));
        assertTrue(service.containsSqlOption(field, null, Map.of("DECISION_ID", "146"), "2"));
        verify(entityManager).createNativeQuery(contains(
                ") allowed_options WHERE CAST(allowed_options.VALUE AS VARCHAR2(4000)) = :validatedOptionValue"));
        verify(query).setParameter("DECISION_ID", "146");
        verify(query).setParameter("validatedOptionValue", "2");
        verify(query).setMaxResults(1);
    }

    @Test
    void rejectsAnIdThatIsAbsentFromTheSource() {
        when(query.getResultList()).thenReturn(List.of());
        assertFalse(service.containsSqlOption(field, null, Map.of("DECISION_ID", "146"), "56"));
    }

    @Test
    void doesNotOverwriteAParameterAlreadyUsedByTheConfiguredSource() {
        field.setSourceRef("SELECT GOODS_ID VALUE FROM SYNC_DECISION_DETAIL WHERE DECISION_ID=:validatedOptionValue");
        service.containsSqlOption(field, null, Map.of("validatedOptionValue", "146"), "2");
        verify(query).setParameter("validatedOptionValue", "146");
        verify(query).setParameter("validatedOptionValueX", "2");
    }

    @Test
    void failsClosedWhenTheSourceQueryFails() {
        when(query.getResultList()).thenThrow(new IllegalStateException("unavailable"));
        assertThrows(ValidationException.class, () -> service.containsSqlOption(field, null, Map.of(), "56"));
    }
}
