package com.fis.configengine.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fis.approval.sim.SimSignClient;
import com.fis.approval.sim.SimSignConfig;
import com.fis.approval.sim.SimSignEndpoint;
import com.fis.approval.sim.SimSignException;
import com.fis.approval.sim.SimSignExceptionAdvice;
import com.fis.approval.sim.SimSignService;
import com.fis.configengine.config.SimSignRawBodyFilter;
import com.fis.core.helper.MessageHelper;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Proxy ký số SIM: lọc tiền tố, bỏ X-Sim-Pin khi không pinOnWeb, chỉ chuyển 4 header, multipart nguyên văn. */
class SimSignControllerTest {

    private static final String TX = "7f6c2d90-1e0a-4c5b-8a77-0123456789ab";

    private final SimSignService service = mock(SimSignService.class);
    private final SimSignClient client = mock(SimSignClient.class);
    private final NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
    private final MessageHelper messages = mock(MessageHelper.class);

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(i -> i.getArgument(0));
        // Mặc định: proxy trả HTTP 200 với thân JSON rỗng
        when(client.forward(anyString(), anyString(), anyMap(), any(), anyInt()))
                .thenReturn(new SimSignClient.Upstream(200, "application/json", null, null, "{}".getBytes(StandardCharsets.UTF_8)));
    }

    /** Dòng ITG_ENDPOINT giả qua JDBC mock — SimSignEndpoint thật để kiểm đúng luật PIN. */
    @SuppressWarnings("unchecked")
    private void configure(int active, String headerTemplate) {
        when(jdbc.query(anyString(), anyMap(), any(RowMapper.class))).thenAnswer(inv -> {
            ResultSet rs = mock(ResultSet.class);
            when(rs.getInt("ACTIVE")).thenReturn(active);
            when(rs.getString("BASE_URL")).thenReturn("http://fake-sign-service:8110/sign/api/sign");
            when(rs.getString("HEADER_TEMPLATE")).thenReturn(headerTemplate);
            return List.of(((RowMapper<Object>) inv.getArgument(2)).mapRow(rs, 0));
        });
        SimSignEndpoint endpoint = new SimSignEndpoint(jdbc, "SIGN_SIM", "DTNN");
        SimSignController controller = new SimSignController(service, endpoint, client);
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new SimSignExceptionAdvice(messages)).build();
    }

    private Map<String, String> forwardedHeaders(String method, String path) {
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(client).forward(eq(method), eq(path), headers.capture(), any(), anyInt());
        return headers.getValue();
    }

    @Test
    void config_traBaTruong() throws Exception {
        configure(1, "{\"X-Sim-Pin\":\"${pin}\"}");
        when(service.config()).thenReturn(new SimSignConfig(true, true, "DTNN"));

        mvc.perform(get("/sim-sign/config").accept(MediaType.APPLICATION_JSON)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true))
                .andExpect(jsonPath("$.data.pinOnWeb").value(true))
                .andExpect(jsonPath("$.data.sourceSystem").value("DTNN"));
    }

    @Test
    void proxy_duongHopLe_chuyenTiepNguyenVanStatusVaBody_khongBocEnvelope() throws Exception {
        configure(1, null);
        when(client.forward(eq("GET"), eq("/signer-profile/me"), anyMap(), any(), anyInt()))
                .thenReturn(new SimSignClient.Upstream(200, "application/json", null, null,
                        "{\"hasPhone\":true}".getBytes(StandardCharsets.UTF_8)));

        mvc.perform(get("/sim-sign/proxy/signer-profile/me")).andExpect(status().isOk())
                .andExpect(content().json("{\"hasPhone\":true}", true))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void proxy_giuQueryString() throws Exception {
        configure(1, null);

        mvc.perform(get("/sim-sign/proxy/transactions").queryParam("sourceSystem", "DTNN").queryParam("page", "0"))
                .andExpect(status().isOk());

        verify(client).forward(eq("GET"), eq("/transactions?sourceSystem=DTNN&page=0"), anyMap(), any(), anyInt());
    }

    @Test
    void proxy_pinOnWebTat_boXSimPinCuaFe_chiChuyenBonHeaderDacTa() throws Exception {
        configure(1, null);

        mvc.perform(post("/sim-sign/proxy/transactions/" + TX + "/cancel").contentType(MediaType.APPLICATION_JSON).content("{}")
                .header("Idempotency-Key", "7f6c2d90-1e0a-4c5b-8a77-0123456789ab").header("Accept", "application/json")
                .header("X-Sim-Pin", "123456").header("Cookie", "SSO=1").header("Origin", "http://evil")
                .header("X-Forwarded-For", "1.2.3.4")).andExpect(status().isOk());

        Map<String, String> sent = forwardedHeaders("POST", "/transactions/" + TX + "/cancel");
        assertThat(sent).containsOnlyKeys("Idempotency-Key", "Content-Type", "Accept")
                .doesNotContainKey("X-Sim-Pin").doesNotContainKey("Authorization").doesNotContainKey("Cookie");
    }

    @Test
    void proxy_pinOnWebBat_chuyenPinQuaHeaderTheoCauHinh() throws Exception {
        configure(1, "{\"X-Sim-Pin\":\"${pin}\"}");

        mvc.perform(post("/sim-sign/proxy/transactions/" + TX + "/cancel").contentType(MediaType.APPLICATION_JSON).content("{}")
                .header("X-Sim-Pin", "654321")).andExpect(status().isOk());

        assertThat(forwardedHeaders("POST", "/transactions/" + TX + "/cancel")).containsEntry("X-Sim-Pin", "654321");
    }

    @Test
    void proxy_pinCoKyTuDieuKhien_400_khongGoiSignService() throws Exception {
        configure(1, "{\"X-Sim-Pin\":\"${pin}\"}");

        mvc.perform(post("/sim-sign/proxy/transactions/" + TX + "/cancel").contentType(MediaType.APPLICATION_JSON).content("{}")
                .header("X-Sim-Pin", "12 34")).andExpect(status().isBadRequest());

        verify(client, never()).forward(anyString(), anyString(), anyMap(), any(), anyInt());
    }

    @Test
    void proxy_taoGiaoDich_bi405_duocTaoQuaApiCuaChungTu_khongChuyenGiLenSignService() throws Exception {
        for (String ym : new String[] {null, "{\"X-Sim-Pin\":\"${pin}\"}"}) {
            configure(1, ym);
            mvc.perform(post("/sim-sign/proxy/transactions").contentType(MediaType.APPLICATION_JSON).content("{}")
                    .header("Idempotency-Key", "7f6c2d90-1e0a-4c5b-8a77-0123456789ab").header("X-Sim-Pin", "1234"))
                    .andExpect(status().isMethodNotAllowed())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                    .andExpect(jsonPath("$.errorCode").value("SIM_CREATE_VIA_DOCUMENT"))
                    .andExpect(jsonPath("$.detail").value("approval.sim.createViaDocument"));
        }
        // multipart (kiểu trình duyệt cũ đẩy PDF lên) cũng bị chặn, kể cả có query
        mvc.perform(post("/sim-sign/proxy/transactions").queryParam("x", "1").contentType(MediaType.APPLICATION_OCTET_STREAM)
                .content("--zz--".getBytes(StandardCharsets.UTF_8))
                .requestAttr(SimSignRawBodyFilter.REAL_CONTENT_TYPE, "multipart/form-data; boundary=zz"))
                .andExpect(status().isMethodNotAllowed());
        verify(client, never()).forward(anyString(), anyString(), anyMap(), any(), anyInt());
    }

    @Test
    void proxy_cacDuongConLai_vanChay_huyGiaoDichVaDocGiaoDich() throws Exception {
        configure(1, null);

        mvc.perform(post("/sim-sign/proxy/transactions/" + TX + "/cancel")).andExpect(status().isOk());
        mvc.perform(get("/sim-sign/proxy/transactions/" + TX)).andExpect(status().isOk());
        mvc.perform(get("/sim-sign/proxy/transactions")).andExpect(status().isOk());
        mvc.perform(get("/sim-sign/proxy/signature-templates")).andExpect(status().isOk());
        verify(client).forward(eq("POST"), eq("/transactions/" + TX + "/cancel"), anyMap(), any(), anyInt());
    }

    @Test
    void proxy_pinOnWebBat_nhungKhongPhaiTaoGiaoDich_khongBatBuocPin() throws Exception {
        configure(1, "{\"X-Sim-Pin\":\"${pin}\"}");

        mvc.perform(get("/sim-sign/proxy/transactions/7f6c2d90-1e0a-4c5b-8a77-0123456789ab")).andExpect(status().isOk());
        mvc.perform(post("/sim-sign/proxy/verify").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
    }

    @Test
    void proxy_multipart_chuyenNguyenVanThanVaContentTypeCoBoundary() throws Exception {
        configure(1, null);
        byte[] body = "--zz\r\nContent-Disposition: form-data; name=\"request\"\r\n\r\n{}\r\n--zz--".getBytes(StandardCharsets.UTF_8);

        mvc.perform(post("/sim-sign/proxy/verify").contentType(MediaType.APPLICATION_OCTET_STREAM).content(body)
                .requestAttr(SimSignRawBodyFilter.REAL_CONTENT_TYPE, "multipart/form-data; boundary=zz"))
                .andExpect(status().isOk());

        ArgumentCaptor<byte[]> sentBody = ArgumentCaptor.forClass(byte[].class);
        ArgumentCaptor<Map<String, String>> headers = ArgumentCaptor.forClass(Map.class);
        verify(client).forward(eq("POST"), eq("/verify"), headers.capture(), sentBody.capture(), anyInt());
        assertThat(headers.getValue()).containsEntry("Content-Type", "multipart/form-data; boundary=zz");
        assertThat(sentBody.getValue()).isEqualTo(body);
    }

    @Test
    void proxy_duongNgoaiDanhSach_404ProblemJson_khongGoiSignService() throws Exception {
        configure(1, null);

        for (String path : new String[] {"/sim-sign/proxy/actuator/env", "/sim-sign/proxy/admin/users",
                "/sim-sign/proxy/transactions/x/events"}) {
            mvc.perform(get(path)).andExpect(status().isNotFound())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                    .andExpect(jsonPath("$.errorCode").value("SIM_PATH_DENIED"))
                    .andExpect(jsonPath("$.detail").value("approval.sim.pathDenied"));
        }
        mvc.perform(get(URI.create("/sim-sign/proxy/transactions/%2e%2e/admin"))).andExpect(status().isNotFound());
        verify(client, never()).forward(anyString(), anyString(), anyMap(), any(), anyInt());
    }

    @Test
    void proxy_simTat_404() throws Exception {
        configure(0, null);

        mvc.perform(get("/sim-sign/proxy/signer-profile/me")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("SIM_DISABLED"));
        verify(client, never()).forward(anyString(), anyString(), anyMap(), any(), anyInt());
    }

    @Test
    void proxy_thanVuot25MB_413() throws Exception {
        configure(1, null);

        mvc.perform(post("/sim-sign/proxy/verify").contentType(MediaType.APPLICATION_OCTET_STREAM).content(new byte[SimSignController.MAX_BODY + 1]))
                .andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.errorCode").value("SIM_BODY_TOO_LARGE"));
        verify(client, never()).forward(anyString(), anyString(), anyMap(), any(), anyInt());
    }

    @Test
    void proxy_signServiceLoi401_traVe502CuaSignService_khongPhaiLoi401ChoFe() throws Exception {
        configure(1, null);
        when(client.forward(anyString(), anyString(), anyMap(), any(), anyInt()))
                .thenReturn(new SimSignClient.Upstream(502, "application/problem+json", null, null,
                        "{\"detail\":\"token hết hạn\"}".getBytes(StandardCharsets.UTF_8)));

        mvc.perform(delete("/sim-sign/proxy/signature-templates/abc")).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value("token hết hạn"));
    }

    @Test
    void proxy_loiTuClient_duocAdviceDoiMaDung() throws Exception {
        configure(1, null);
        when(client.forward(anyString(), anyString(), anyMap(), any(), anyInt()))
                .thenThrow(new SimSignException(HttpStatus.BAD_GATEWAY, "SIM_UNREACHABLE", "approval.sim.unreachable"));

        mvc.perform(get("/sim-sign/proxy/verify")).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.errorCode").value("SIM_UNREACHABLE"));
    }
}
