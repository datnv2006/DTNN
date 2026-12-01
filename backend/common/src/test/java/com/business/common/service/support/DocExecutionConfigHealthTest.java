package com.business.common.service.support;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Health: DOWN khi thiếu khoá DOC_EXECUTION_CONFIG hoặc TYPE AP_DOMAIN mà service khai bắt buộc; UP khi đủ. */
class DocExecutionConfigHealthTest {

    private static final DocExecutionRequiredKeys REQUIRED = new DocExecutionRequiredKeys() {
        @Override
        public List<String> keys() {
            return List.of("k1");
        }

        @Override
        public List<String> apDomainTypes() {
            return List.of("T1");
        }
    };

    @SuppressWarnings("unchecked")
    private static DocExecutionConfigHealth health(List<ApDomainCatalog.Entry> config, List<ApDomainCatalog.Entry> t1) {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(RowMapper.class), eq(DocExecutionConfig.TYPE))).thenReturn(config);
        when(jdbc.query(anyString(), any(RowMapper.class), eq("T1"))).thenReturn(t1);
        ApDomainCatalog catalog = new ApDomainCatalog(jdbc);
        var beans = new StaticListableBeanFactory(Map.of("keys", REQUIRED));
        return new DocExecutionConfigHealth(new DocExecutionConfig(catalog), catalog,
                beans.getBeanProvider(DocExecutionRequiredKeys.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void downWhenKeyOrApDomainTypeIsMissing() {
        var down = health(List.of(), List.of()).health();
        assertThat(down.getStatus().getCode()).isEqualTo("DOWN");
        assertThat((List<Object>) down.getDetails().get("missing")).containsExactly("k1");
        assertThat((List<Object>) down.getDetails().get("missingApDomainTypes")).containsExactly("T1");
    }

    @Test
    void upWhenComplete() {
        var up = health(List.of(new ApDomainCatalog.Entry("k1", null, "x")), List.of(new ApDomainCatalog.Entry("a", null, null)));
        assertThat(up.health().getStatus().getCode()).isEqualTo("UP");
    }

    @Test
    void serviceWithoutRequiredKeysIsUpWithoutTouchingTheDatabase() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ApDomainCatalog catalog = new ApDomainCatalog(jdbc);
        var empty = new StaticListableBeanFactory(Map.of());
        var health = new DocExecutionConfigHealth(new DocExecutionConfig(catalog), catalog,
                empty.getBeanProvider(DocExecutionRequiredKeys.class));
        assertThat(health.health().getStatus().getCode()).isEqualTo("UP");
        health.logMissingOnStartup();
        org.mockito.Mockito.verifyNoInteractions(jdbc);
    }

    @Test
    void malformedKeyOfAnotherServiceDoesNotTakeThisServiceDown() {
        var up = health(List.of(new ApDomainCatalog.Entry("k1", null, "x"),
                new ApDomainCatalog.Entry("legacy-start-before", null, "29/10/2026")), List.of(new ApDomainCatalog.Entry("a", null, null)));
        assertThat(up.health().getStatus().getCode()).as("khoá định dạng của config-engine, không thuộc service này").isEqualTo("UP");
    }
}
