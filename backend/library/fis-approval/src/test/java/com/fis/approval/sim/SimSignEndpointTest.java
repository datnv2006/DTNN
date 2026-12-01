package com.fis.approval.sim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/** Cấu hình ký SIM = 1 dòng ITG_ENDPOINT: bật/tắt, PIN trên web, header mở rộng. */
class SimSignEndpointTest {

    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);

    @SuppressWarnings("unchecked")
    private SimSignEndpoint endpointWith(boolean active, String baseUrl, String headerTemplate) {
        when(jdbc.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenReturn(List.of(new SimSignEndpoint.Snapshot(System.currentTimeMillis(), active, baseUrl, headerTemplate)));
        return new SimSignEndpoint(jdbc, "SIGN_SIM", "DTNN");
    }

    @Test
    void dongFake_pinTrenWeb_headerMangPin() {
        SimSignEndpoint e = endpointWith(true, "http://fake-sign-service:8110/sign/api/sign/", "{\"X-Sim-Pin\":\"${pin}\"}");

        assertThat(e.enabled()).isTrue();
        assertThat(e.pinOnWeb()).isTrue();
        assertThat(e.baseUrl()).isEqualTo("http://fake-sign-service:8110/sign/api/sign");
        assertThat(e.extraHeaders("123456")).containsExactly(Map.entry("X-Sim-Pin", "123456"));
        assertThat(e.extraHeaders(null)).isEmpty();
        assertThat(e.extraHeaders("  ")).isEmpty();
    }

    @Test
    void dongBenThuBa_headerNull_pinKhongRaNgoai() {
        SimSignEndpoint e = endpointWith(true, "https://dtnn-test.dttt.vn/sign/api/sign", null);

        assertThat(e.enabled()).isTrue();
        assertThat(e.pinOnWeb()).isFalse();
        assertThat(e.extraHeaders("123456")).isEmpty();
    }

    @Test
    void headerTemplateKhongCoPin_pinTuFeBiBo_vaKhongBiKiemHopLe() {
        SimSignEndpoint e = endpointWith(true, "http://x", "{\"X-Tenant\":\"dtnn\"}");

        assertThat(e.pinOnWeb()).isFalse();
        assertThat(e.extraHeaders("pin\r\nX-Evil: 1")).containsExactly(Map.entry("X-Tenant", "dtnn"));
    }

    @Test
    void pinCoKyTuDieuKhien_biTuChoi400() {
        SimSignEndpoint e = endpointWith(true, "http://x", "{\"X-Sim-Pin\":\"${pin}\"}");

        assertThatThrownBy(() -> e.extraHeaders("12\r\nX-Evil: 1")).isInstanceOf(SimSignException.class)
                .satisfies(t -> assertThat(((SimSignException) t).status()).isEqualTo(HttpStatus.BAD_REQUEST));
        String tooLong = "a".repeat(33);
        assertThatThrownBy(() -> e.extraHeaders(tooLong)).isInstanceOf(SimSignException.class);
    }

    @Test
    void pin4Den8ChuSo_moiHopLe_conLaSai400SimPinInvalid() {
        SimSignEndpoint e = endpointWith(true, "http://x", "{\"X-Sim-Pin\":\"${pin}\"}");

        for (String ok : new String[] {"1234", "123456", "12345678"}) {
            assertThat(e.extraHeaders(ok)).containsEntry("X-Sim-Pin", ok);
            e.requirePinIfOnWeb(ok);
        }
        for (String bad : new String[] {"123", "123456789", "12a456", "12 34", "１２３４", "abcd", "-1234"}) {
            assertThatThrownBy(() -> e.extraHeaders(bad)).as(bad).isInstanceOf(SimSignException.class)
                    .satisfies(t -> assertThat(((SimSignException) t).code()).isEqualTo("SIM_PIN_INVALID"));
            assertThatThrownBy(() -> e.requirePinIfOnWeb(bad)).as(bad).isInstanceOf(SimSignException.class)
                    .satisfies(t -> {
                        assertThat(((SimSignException) t).status()).isEqualTo(HttpStatus.BAD_REQUEST);
                        assertThat(((SimSignException) t).code()).isEqualTo("SIM_PIN_INVALID");
                    });
        }
    }

    @Test
    void pinOnWebBat_thieuHoacRongPin_400SimPinRequired() {
        SimSignEndpoint e = endpointWith(true, "http://x", "{\"X-Sim-Pin\":\"${pin}\"}");

        for (String missing : new String[] {null, "", "   "}) {
            assertThatThrownBy(() -> e.requirePinIfOnWeb(missing)).isInstanceOf(SimSignException.class)
                    .satisfies(t -> {
                        assertThat(((SimSignException) t).status()).isEqualTo(HttpStatus.BAD_REQUEST);
                        assertThat(((SimSignException) t).code()).isEqualTo("SIM_PIN_REQUIRED");
                        assertThat(((SimSignException) t).messageKey()).isEqualTo("approval.sim.pinRequired");
                    });
        }
    }

    @Test
    void pinOnWebTat_khongBatBuocPin() {
        SimSignEndpoint noTemplate = endpointWith(true, "http://x", null);
        SimSignEndpoint noPinToken = endpointWith(true, "http://x", "{\"X-Tenant\":\"dtnn\"}");

        assertThatCode(() -> noTemplate.requirePinIfOnWeb(null)).doesNotThrowAnyException();
        assertThatCode(() -> noPinToken.requirePinIfOnWeb("")).doesNotThrowAnyException();
    }

    @Test
    void tenHeaderLa_biBo() {
        SimSignEndpoint e = endpointWith(true, "http://x", "{\"Bad Name\":\"v\",\"X-Ok\":\"v\"}");

        assertThat(e.extraHeaders(null)).containsExactly(Map.entry("X-Ok", "v"));
    }

    @Test
    void acTiveBang0_hoacKhongCoDong_thiTat_va404() {
        SimSignEndpoint off = endpointWith(false, "http://x", null);
        assertThat(off.enabled()).isFalse();
        assertThat(off.pinOnWeb()).isFalse();
        assertThatThrownBy(off::requireEnabled).isInstanceOf(SimSignException.class)
                .satisfies(t -> assertThat(((SimSignException) t).status()).isEqualTo(HttpStatus.NOT_FOUND));
        // tắt thì đường PIN cũ chạy bình thường
        off.requireLegacyApproveAllowed();
    }

    @Test
    void batThi_duongPheDuyetCuBiChan409() {
        SimSignEndpoint on = endpointWith(true, "http://x", null);

        assertThatThrownBy(on::requireLegacyApproveAllowed).isInstanceOf(SimSignException.class)
                .satisfies(t -> {
                    assertThat(((SimSignException) t).status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(((SimSignException) t).code()).isEqualTo("SIM_ENABLED");
                });
    }

    @Test
    @SuppressWarnings("unchecked")
    void docCauHinhLoiChuaCoBanNao_thiCoiNhuTat_demTrongThoiGianCache() {
        when(jdbc.query(anyString(), anyMap(), any(RowMapper.class))).thenThrow(new DataAccessResourceFailureException("db down"));
        SimSignEndpoint e = new SimSignEndpoint(jdbc, "SIGN_SIM", "DTNN");

        assertThat(e.enabled()).isFalse();
        assertThat(e.enabled()).isFalse();
        // lỗi cũng được nhớ trong CACHE_MS — không đập DB mỗi request
        verify(jdbc, times(1)).query(anyString(), anyMap(), any(RowMapper.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void docCauHinhLoiSauKhiDaDocDuoc_giuBanCuGanNhat_vaGuardPheDuyetCuVanChan() {
        // bản đọc được đã quá hạn cache ⇒ lần gọi kế đọc lại; lần đọc lại gặp lỗi DB
        long stale = System.currentTimeMillis() - SimSignEndpoint.CACHE_MS - 1_000;
        when(jdbc.query(anyString(), anyMap(), any(RowMapper.class)))
                .thenReturn(List.of(new SimSignEndpoint.Snapshot(stale, true, "http://x/sign", "{\"X-Sim-Pin\":\"${pin}\"}")))
                .thenThrow(new DataAccessResourceFailureException("db down"));
        SimSignEndpoint e = new SimSignEndpoint(jdbc, "SIGN_SIM", "DTNN");
        assertThat(e.enabled()).isTrue();

        // DB lỗi ⇒ vẫn bật, cùng bản cho mọi nơi dùng (enabled / pinOnWeb / baseUrl / guard Phê duyệt cũ)
        assertThat(e.enabled()).isTrue();
        assertThat(e.pinOnWeb()).isTrue();
        assertThat(e.baseUrl()).isEqualTo("http://x/sign");
        assertThatThrownBy(e::requireLegacyApproveAllowed).isInstanceOf(SimSignException.class)
                .satisfies(t -> assertThat(((SimSignException) t).code()).isEqualTo("SIM_ENABLED"));
        // lần lỗi được nhớ trong CACHE_MS: 1 lần đọc đầu + 1 lần đọc lỗi, không đập DB mỗi request
        verify(jdbc, times(2)).query(anyString(), anyMap(), any(RowMapper.class));
    }
}
