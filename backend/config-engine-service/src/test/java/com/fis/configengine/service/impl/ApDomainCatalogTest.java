package com.fis.configengine.service.impl;

import com.business.common.service.support.ApDomainCatalog;
import com.business.common.service.support.DocExecutionConfig;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Danh mục AP_DOMAIN dùng thay hằng mã: đọc theo TYPE, đệm 60s, các hàm tiện ích trên cấu hình luồng thực hiện và hình thức xuất. */
class ApDomainCatalogTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ApDomainCatalog catalog = new ApDomainCatalog(jdbc);

    @SuppressWarnings("unchecked")
    private void rows(String type, ApDomainCatalog.Entry... entries) {
        when(jdbc.query(anyString(), any(RowMapper.class), eq(type))).thenReturn(List.of(entries));
    }

    @Test
    @SuppressWarnings("unchecked")
    void entriesAreCachedPerTypeAndBlankCodesDropped() {
        rows("T", new ApDomainCatalog.Entry(" A ", "n", "x,y"), new ApDomainCatalog.Entry(" ", null, null));
        assertThat(catalog.entries("T")).containsExactly(new ApDomainCatalog.Entry("A", "n", "x,y"));
        catalog.entries("T");
        verify(jdbc, times(1)).query(anyString(), any(RowMapper.class), eq("T"));
    }

    @Test
    void codesAreUpperCasedAndValuesSplitOnComma() {
        rows("T", new ApDomainCatalog.Entry("a", null, "p, q"), new ApDomainCatalog.Entry("b", null, null));
        assertThat(catalog.codes("T")).containsExactlyInAnyOrder("A", "B");
        assertThat(catalog.values("T")).containsExactlyInAnyOrder("p", "q");
    }

    @Test
    void executionConfigReadsTextAndListAndMissingKeyFails() {
        rows(DocExecutionConfig.TYPE, new ApDomainCatalog.Entry("doc-type-codes", null, "QDNH, QDXH,"),
                new ApDomainCatalog.Entry("legacy-start-before", null, "2026-10-29T00:00:00"));
        var exec = new DocExecutionConfig(catalog);
        assertThat(exec.list("doc-type-codes")).containsExactly("QDNH", "QDXH");
        assertThat(exec.text("legacy-start-before")).isEqualTo("2026-10-29T00:00:00");
        // khoá chưa khai ⇒ lỗi rõ, không tắt im lặng (chi tiết ở DocExecutionConfigTest)
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> exec.text("missing"))
                .hasMessage("Thiếu cấu hình DOC_EXECUTION_CONFIG.missing");
    }

    @Test
    void serviceMethodsComeFromTheCatalogCaseInsensitively() {
        rows(ExportServiceMethods.TYPE, new ApDomainCatalog.Entry("XUAT_BHANH", null, null));
        var methods = new ExportServiceMethods(catalog);
        assertThat(methods.isService(" xuat_bhanh ")).isTrue();
        assertThat(methods.isService("XUAT_BAN")).isFalse();
        assertThat(methods.isService(null)).isFalse();
    }

    @Test
    void noRowsMeansNoServiceMethod() {
        rows(ExportServiceMethods.TYPE);
        assertThat(new ExportServiceMethods(catalog).isService("XUAT_BHANH")).isFalse();
    }
}
