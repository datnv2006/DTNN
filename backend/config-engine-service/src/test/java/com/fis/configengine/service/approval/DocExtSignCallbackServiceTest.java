package com.fis.configengine.service.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.approval.store.SignatureStore;
import com.fis.bpm.client.dto.EndResultDto;
import com.fis.bpm.client.service.WorkflowStartService;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.configengine.service.StockPostingService;
import com.fis.integration.model.EndpointConfig;
import com.fis.integration.service.EndpointConfigService;
import com.fis.integration.spi.SecretResolver;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/** QLVB gọi lại (hanx 12/10): HMAC đúng khoá endpoint, chỉ chứng từ đang chờ, Đã duyệt / Từ chối. */
class DocExtSignCallbackServiceTest {

    private static final String SECRET = "khoa-qlvb";

    private final DocHeaderRepository repo = mock(DocHeaderRepository.class);
    private final DocExtSignService sender = mock(DocExtSignService.class);
    private final EndpointConfigService endpoints = mock(EndpointConfigService.class);
    private final SecretResolver secrets = mock(SecretResolver.class);
    private final SignatureStore signatures = mock(SignatureStore.class);
    private final DocApprovalEngineAdapter adapter = mock(DocApprovalEngineAdapter.class);
    private final WorkflowStartService workflow = mock(WorkflowStartService.class);
    private final DocTypePolicyService policies = mock(DocTypePolicyService.class);
    private final DocAttrService attrs = mock(DocAttrService.class);
    private final DocExtSignCallbackService service = new DocExtSignCallbackService(repo, sender, endpoints, secrets,
            signatures, adapter, mock(StockPostingService.class), workflow, new ObjectMapper(), policies, attrs);
    private DocHeader doc;

    @BeforeEach
    void setUp() {
        doc = new DocHeader();
        doc.setDocHeaderId(636L);
        doc.setDocNo("QDNH-1");
        doc.setDocTypeCode("QDNH");
        doc.setSignSubmitMode(AppConstants.SignSubmitMode.EXT_SYSTEM);
        doc.setApprovalStatus(AppConstants.ApprovalStatus.PENDING);
        doc.setExtSendRef("QLVB-9");
        when(repo.findByIdForUpdate(636L)).thenReturn(Optional.of(doc));
        when(sender.endpointOf(doc)).thenReturn("QLVB_SEND");
        EndpointConfig cfg = new EndpointConfig();
        cfg.setCredentialEnc("ENC(x)");
        when(endpoints.resolve("QLVB_SEND")).thenReturn(cfg);
        when(secrets.resolve("ENC(x)")).thenReturn(SECRET);
        EndResultDto ended = new EndResultDto();
        ended.setProcessInstanceIds(List.of("pi-1"));
        when(workflow.endByBusinessKey(anyString(), anyString(), any(), any())).thenReturn(ended);
    }

    private static String hmac(String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void daDuyet_ghiFileDaKy_soNgayVanBan_vaKetThucFlowable() throws Exception {
        String body = "{\"ref\":\"DOC_HEADER:636\",\"extRef\":\"QLVB-9\",\"result\":\"APPROVED\",\"docNo\":\"12/QĐ-CDT\","
                + "\"signDate\":\"2026-10-12\",\"signedFileKey\":\"qlvb/636-signed.pdf\"}";

        service.handle(body, hmac(body));

        assertThat(doc.getCurrentFileKey()).isEqualTo("qlvb/636-signed.pdf");
        assertThat(doc.getExtApprovalNo()).isEqualTo("12/QĐ-CDT");
        assertThat(doc.getExtApprovalDate()).isEqualTo(LocalDate.of(2026, 10, 12));
        assertThat(doc.getProcessInstanceId()).isEqualTo("pi-1");
        verify(workflow).endByBusinessKey(eq("DOC_HEADER:636"), eq("EXT_SYSTEM_APPROVED|12/QĐ-CDT"), any(), any());
        verify(signatures).saveSignature(eq("DOC_HEADER"), eq(636L), any(), eq("qlvb-callback"));
        verify(repo).save(doc);
    }

    @Test
    void daDuyet_khongBatExternalDocNo_thiGiuSoTam() throws Exception {
        String body = "{\"ref\":\"DOC_HEADER:636\",\"extRef\":\"QLVB-9\",\"result\":\"APPROVED\",\"docNo\":\"12/QĐ-CDT\","
                + "\"signedFileKey\":\"qlvb/636-signed.pdf\"}";
        service.handle(body, hmac(body));
        assertThat(doc.getDocNo()).isEqualTo("QDNH-1");
        verify(attrs, never()).upsertAttrs(any(), any());
    }

    @Test
    void daDuyet_batExternalDocNo_thiSoQlvbThaySoTam() throws Exception {
        when(policies.externalDocNo("QDNH")).thenReturn(true);
        doc.setDirection("IMPORT");
        String body = "{\"ref\":\"DOC_HEADER:636\",\"extRef\":\"QLVB-9\",\"result\":\"APPROVED\",\"docNo\":\"12/QĐ-CDT\","
                + "\"signedFileKey\":\"qlvb/636-signed.pdf\"}";
        service.handle(body, hmac(body));
        assertThat(doc.getDocNo()).isEqualTo("12/QĐ-CDT");
        assertThat(doc.getExtApprovalNo()).isEqualTo("12/QĐ-CDT");
        verify(attrs).upsertAttrs(636L, java.util.Map.of("DOC_NO", "12/QĐ-CDT"));
    }

    @Test
    void daDuyet_soQlvbDaThuocChungTuKhac_thiGiuSoTamVanDuyet() throws Exception {
        when(policies.externalDocNo("QDNH")).thenReturn(true);
        doc.setDirection("IMPORT");
        DocHeader other = new DocHeader();
        other.setDocHeaderId(999L);
        other.setStatus(1);
        when(repo.findByDirectionAndDocNoOrderByDocHeaderIdDesc("IMPORT", "12/QĐ-CDT")).thenReturn(List.of(other));
        String body = "{\"ref\":\"DOC_HEADER:636\",\"extRef\":\"QLVB-9\",\"result\":\"APPROVED\",\"docNo\":\"12/QĐ-CDT\","
                + "\"signedFileKey\":\"qlvb/636-signed.pdf\"}";
        service.handle(body, hmac(body));
        assertThat(doc.getDocNo()).isEqualTo("QDNH-1");
        assertThat(doc.getExtApprovalNo()).isEqualTo("12/QĐ-CDT");
        verify(adapter).apply(eq(doc), any());
        verify(attrs, never()).upsertAttrs(any(), any());
    }

    @Test
    void sai_chu_ky_hoac_thieu_header_thi_401_khong_doi_gi() {
        String body = "{\"ref\":\"DOC_HEADER:636\",\"result\":\"APPROVED\",\"docNo\":\"x\",\"signedFileKey\":\"y\"}";
        assertThatThrownBy(() -> service.handle(body, "deadbeef")).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("401");
        assertThatThrownBy(() -> service.handle(body, null)).hasMessageContaining("401");
        verify(repo, never()).save(any());
    }

    @Test
    void chungTuKhongCho_hoacMaHoSoKhac_thi_409() {
        String other = "{\"ref\":\"DOC_HEADER:636\",\"extRef\":\"QLVB-KHAC\",\"result\":\"APPROVED\"}";
        assertThatThrownBy(() -> service.handle(other, hmac(other))).hasMessageContaining("409");
        doc.setApprovalStatus(AppConstants.ApprovalStatus.APPROVED);
        String again = "{\"ref\":\"DOC_HEADER:636\",\"extRef\":\"QLVB-9\",\"result\":\"APPROVED\"}";
        assertThatThrownBy(() -> service.handle(again, hmac(again))).hasMessageContaining("409");
        verify(repo, never()).save(any());
    }

    @Test
    void traLai_thanhTuChoi_kemLyDo() throws Exception {
        String body = "{\"ref\":\"DOC_HEADER:636\",\"extRef\":\"QLVB-9\",\"result\":\"REJECTED\",\"reason\":\"Sai trích yếu\"}";
        service.handle(body, hmac(body));
        verify(adapter).apply(eq(doc), any());
        verify(signatures).saveSignature(eq("DOC_HEADER"), eq(636L), any(), eq("qlvb-callback"));
        verify(workflow, never()).endByBusinessKey(anyString(), anyString(), any(), any());
    }
}
