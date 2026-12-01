package com.fis.approval.sign;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fis.integration.model.IntegrationResult;
import com.fis.integration.service.IntegrationService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/** API ký số đi theo dòng ITG_ENDPOINT; không có dòng ACTIVE thì dùng cài đặt ký của service. */
class SignApiClientTest {

    private final IntegrationService integration = mock(IntegrationService.class);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final SignApiClient client = new SignApiClient(integration, jdbc, "SIGN_PDF");

    private static SignRequest request() {
        return SignRequest.builder().objectKey("report/instance/1/v0.pdf").displayCode("BC-1").signRole("nguoiLap")
                .anchorText("Người lập biểu").signOrder(1).username("hanx4").build();
    }

    private void configured(int rows) {
        when(jdbc.queryForObject(anyString(), anyMap(), eq(Integer.class))).thenReturn(rows);
    }

    @Test
    @SuppressWarnings("unchecked")
    void kyQuaItgEndpoint_truyenInputVaLaySignedFileKey() {
        when(integration.execute(eq("SIGN_PDF"), any(Map.class)))
                .thenReturn(IntegrationResult.ok(Map.of("signedFileKey", "report/x-signed.pdf"), "{}"));

        assertThat(client.sign(request())).isEqualTo("report/x-signed.pdf");

        ArgumentCaptor<Map<String, Object>> input = ArgumentCaptor.forClass(Map.class);
        verify(integration).execute(eq("SIGN_PDF"), input.capture());
        assertThat(input.getValue()).containsEntry("fileKey", "report/instance/1/v0.pdf")
                .containsEntry("anchorText", "Người lập biểu").containsEntry("signerName", "hanx4")
                .containsEntry("signOrder", 1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void apiBaoLoiHoacThieuKhoa_thiNemLoi() {
        when(integration.execute(eq("SIGN_PDF"), any(Map.class)))
                .thenReturn(IntegrationResult.fail("CALL_FAILED", "timeout"))
                .thenReturn(IntegrationResult.ok(Map.of(), "{}"));
        assertThatThrownBy(() -> client.sign(request())).hasMessageContaining("CALL_FAILED");
        assertThatThrownBy(() -> client.sign(request())).hasMessageContaining("signedFileKey");
    }

    @Test
    void registry_coDongActiveThiGoiApi_khongCoThiDungCaiDatCuaService() {
        DocumentSigner local = mock(DocumentSigner.class);
        when(local.mode()).thenReturn(SignMode.PDF);
        when(local.sign(any())).thenReturn(SignResult.builder().objectKey("local.pdf").build());
        DocumentSignerRegistry registry = new DocumentSignerRegistry(List.of(local), client, "PDF");

        configured(0);
        assertThat(registry.sign(null, request()).getObjectKey()).isEqualTo("local.pdf");
        verify(integration, never()).execute(anyString(), any(Map.class));

        configured(1);
        when(integration.execute(eq("SIGN_PDF"), any(Map.class)))
                .thenReturn(IntegrationResult.ok(Map.of("signedFileKey", "api.pdf"), "{}"));
        assertThat(registry.sign("PDF", request()).getObjectKey()).isEqualTo("api.pdf");
    }

    @Test
    void registry_khongCoCachKyNao_thiBaoRo() {
        configured(0);
        DocumentSignerRegistry registry = new DocumentSignerRegistry(List.of(), client, "PDF");
        assertThatThrownBy(() -> registry.sign(null, request())).hasMessageContaining("ITG_ENDPOINT SIGN_PDF");
    }

    @Test
    void isConfigured_loiDb_coiLaKhongKhaDung_khongNemLoi_strictThiNem() {
        when(jdbc.queryForObject(anyString(), anyMap(), eq(Integer.class)))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("db down"));

        assertThat(client.isConfigured()).isFalse();
        assertThatThrownBy(client::isConfiguredStrict)
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
    }

    @Test
    void isConfigured_nhoKetQuaNgan_khongDapDbMoiLanGoi_loiKhongDuocNho() {
        when(jdbc.queryForObject(anyString(), anyMap(), eq(Integer.class)))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("db down"))
                .thenReturn(1);

        assertThat(client.isConfigured()).isFalse();   // lỗi: không nhớ
        assertThat(client.isConfigured()).isTrue();    // thử lại được ngay
        assertThat(client.isConfigured()).isTrue();    // lần này từ bộ nhớ
        verify(jdbc, times(2)).queryForObject(anyString(), anyMap(), eq(Integer.class));
    }
}
