package com.fis.category.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.category.model.mapper.DataPermissionRuleMapper;
import com.fis.category.repository.DataPermissionAssignmentRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DataPermissionUserScopeValidationTest {
    final EntityManager em=mock(EntityManager.class);
    final Query columns=mock(Query.class);
    final Query entities=mock(Query.class);
    final ApDomainRepository apDomains=mock(ApDomainRepository.class);
    final DataPermissionRuleServiceImpl service=new DataPermissionRuleServiceImpl(mock(MessageHelper.class),
            mock(DataPermissionRuleMapper.class),mock(DataPermissionAssignmentRepository.class),
            mock(DataPermissionCacheHelper.class),new ObjectMapper(),em,apDomains);
    @BeforeEach void setup() {
        // Toán tử dùng được do AP_DOMAIN DP_RULE_OPERATOR bật
        when(apDomains.findByTypeActive("DP_RULE_OPERATOR"))
                .thenReturn(List.of(ApDomain.builder().code("IN_USER_SCOPE").value("inUserScope").build()));
        when(apDomains.findByTypeActive("DP_RULE_COMBINATOR"))
                .thenReturn(List.of(ApDomain.builder().code("AND").value("and").build()));
        when(em.createNativeQuery(anyString())).thenReturn(columns);
        when(columns.setParameter(anyString(),any())).thenReturn(columns);
        when(columns.getResultList()).thenReturn(List.of(new Object[]{"USER_ID","VARCHAR2"},new Object[]{"RECORD_ID","NUMBER"}));
        when(em.createNativeQuery(anyString(),eq(String.class))).thenReturn(entities);
        when(entities.getResultList()).thenReturn(List.of("MY_SCOPE"));
    }
    String validate(String source) {
        return ReflectionTestUtils.invokeMethod(service,"validateRuleJson",
                "{\"combinator\":\"and\",\"rules\":[{\"field\":\"DOC_HEADER_ID\",\"operator\":\"inUserScope\",\"value\":\""+source+"\"}]}",
                "DOC_HEADER",Map.of("DOC_HEADER_ID","NUMBER"));
    }
    @Test void validatesAndNormalizesAConfiguredUserRelation() {
        assertThat(validate("my_scope.record_id")).contains("MY_SCOPE.RECORD_ID");
    }
    @Test void rejectsUnknownOrMismatchedColumnsAndSqlInsteadOfAReference() {
        assertThatThrownBy(()->validate("MY_SCOPE.MISSING")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(()->validate("MY_SCOPE.USER_ID")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(()->validate("MY_SCOPE.RECORD_ID) OR 1=1")).isInstanceOf(ValidationException.class);
    }
}
