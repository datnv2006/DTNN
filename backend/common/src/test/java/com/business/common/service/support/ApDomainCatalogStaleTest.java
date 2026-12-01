package com.business.common.service.support;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Lỗi DB khi nạp lại: giữ snapshot cũ (cùng instance), thử lại sau 30s; lần nạp đầu lỗi thì ném. */
class ApDomainCatalogStaleTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ApDomainCatalog catalog = new ApDomainCatalog(jdbc);
    private final AtomicLong now = new AtomicLong(1_000_000_000_000L);

    @Test
    @SuppressWarnings("unchecked")
    void expiredCacheWithDbFailureKeepsOldSnapshotAndRetriesAfter30s() {
        catalog.clock = now::get;
        when(jdbc.query(anyString(), any(RowMapper.class), eq("T")))
                .thenReturn(List.of(new ApDomainCatalog.Entry("A", null, "1")))
                .thenThrow(new IllegalStateException("db down"))
                .thenReturn(List.of(new ApDomainCatalog.Entry("B", null, "2")));
        var first = catalog.entries("T");
        now.addAndGet(TimeUnit.SECONDS.toNanos(61));
        assertThat(catalog.entries("T")).isSameAs(first);           // lỗi ⇒ giữ cũ
        now.addAndGet(TimeUnit.SECONDS.toNanos(10));
        assertThat(catalog.entries("T")).isSameAs(first);           // chưa tới 30s ⇒ không dội DB
        verify(jdbc, times(2)).query(anyString(), any(RowMapper.class), eq("T"));
        now.addAndGet(TimeUnit.SECONDS.toNanos(25));
        assertThat(catalog.entries("T")).extracting(ApDomainCatalog.Entry::code).containsExactly("B");
    }

    @Test
    @SuppressWarnings("unchecked")
    void firstLoadFailureThrows() {
        when(jdbc.query(anyString(), any(RowMapper.class), eq("T"))).thenThrow(new IllegalStateException("db down"));
        assertThatThrownBy(() -> catalog.entries("T")).isInstanceOf(IllegalStateException.class);
    }
}
