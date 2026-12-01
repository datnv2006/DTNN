package com.fis.audit.service;

import com.fis.audit.entity.AuditClientApp;
import com.fis.audit.repository.jpa.AuditClientAppRepository;
import com.fis.audit.service.AuditClientAppRegistry.Verdict;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Bộ đệm mã ứng dụng của consumer: phân loại ACTIVE/INACTIVE/UNKNOWN, nạp lại theo TTL, nạp lại ngay
 * khi gặp mã mới (có giãn), và giữ bản cũ khi Oracle lỗi.
 */
class AuditClientAppRegistryTest {

    private final AuditClientAppRepository repository = mock(AuditClientAppRepository.class);
    private final MutableClock clock = new MutableClock();
    private final List<AuditClientApp> rows = new ArrayList<>();
    private AuditClientAppRegistry registry;

    @BeforeEach
    void setUp() {
        rows.add(app("FPT", 1));
        rows.add(app("QLVB", 0));
        when(repository.findAllByOrderByAppCodeAsc()).thenAnswer(inv -> List.copyOf(rows));
        registry = new AuditClientAppRegistry(repository, clock);
    }

    @Test
    void phan_loai_ma_khong_phan_biet_hoa_thuong() {
        assertThat(registry.check("fpt ")).isEqualTo(Verdict.ACTIVE);
        assertThat(registry.check("QLVB")).isEqualTo(Verdict.INACTIVE);
        assertThat(registry.check(null)).isEqualTo(Verdict.UNKNOWN);
        assertThat(registry.check(" ")).isEqualTo(Verdict.UNKNOWN);
    }

    @Test
    void doc_tu_bo_dem_trong_TTL_khong_query_lai() {
        registry.check("FPT");
        clock.plus(Duration.ofSeconds(30));
        registry.check("FPT");

        verify(repository, times(1)).findAllByOrderByAppCodeAsc();
    }

    @Test
    void het_TTL_thi_nap_lai_va_thay_app_vua_ngung() {
        assertThat(registry.check("FPT")).isEqualTo(Verdict.ACTIVE);
        rows.set(0, app("FPT", 0));
        clock.plus(AuditClientAppRegistry.TTL.plusSeconds(1));

        assertThat(registry.check("FPT")).isEqualTo(Verdict.INACTIVE);
    }

    @Test
    void ma_moi_tao_o_service_khac_duoc_nhan_ngay_sau_khoang_gian() {
        registry.check("FPT");
        rows.add(app("HDDT", 1));

        // ngay lập tức: chưa quá khoảng giãn -> chưa nạp lại, vẫn UNKNOWN
        assertThat(registry.check("HDDT")).isEqualTo(Verdict.UNKNOWN);
        clock.plus(AuditClientAppRegistry.MISS_RELOAD_GAP.plusSeconds(1));
        assertThat(registry.check("HDDT")).isEqualTo(Verdict.ACTIVE);
    }

    @Test
    void invalidate_thi_lan_tra_sau_nap_lai() {
        registry.check("FPT");
        rows.add(app("HDDT", 1));
        registry.invalidate();

        assertThat(registry.check("HDDT")).isEqualTo(Verdict.ACTIVE);
    }

    @Test
    void oracle_loi_thi_dung_ban_cu_chua_tung_nap_thi_nem() {
        registry.check("FPT");
        when(repository.findAllByOrderByAppCodeAsc()).thenThrow(new IllegalStateException("db down"));
        clock.plus(AuditClientAppRegistry.TTL.plusSeconds(1));
        assertThat(registry.check("FPT")).isEqualTo(Verdict.ACTIVE);

        AuditClientAppRegistry fresh = new AuditClientAppRegistry(repository, clock);
        assertThatThrownBy(() -> fresh.check("FPT")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void chua_tung_nap_duoc_thi_gian_cach_khong_query_lai_cho_tung_ban_tin() {
        when(repository.findAllByOrderByAppCodeAsc()).thenThrow(new IllegalStateException("db down"));

        for (int i = 0; i < 50; i++) {
            assertThatThrownBy(() -> registry.check("FPT")).isInstanceOf(IllegalStateException.class);
        }
        verify(repository, times(1)).findAllByOrderByAppCodeAsc();

        // hết khoảng giãn thì thử lại Oracle
        clock.plus(AuditClientAppRegistry.MISS_RELOAD_GAP.plusSeconds(1));
        assertThatThrownBy(() -> registry.check("FPT")).isInstanceOf(IllegalStateException.class);
        verify(repository, times(2)).findAllByOrderByAppCodeAsc();
    }

    private static AuditClientApp app(String code, int status) {
        return AuditClientApp.builder().appCode(code).appName(code).status(status).build();
    }

    /** Đồng hồ chỉnh tay để thử TTL mà không phải ngủ. */
    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-10-16T08:00:00Z");

        void plus(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
