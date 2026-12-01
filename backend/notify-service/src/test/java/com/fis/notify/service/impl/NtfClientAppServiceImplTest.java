package com.fis.notify.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.notify.dto.NtfClientAppDto;
import com.fis.notify.entity.NtfClientApp;
import com.fis.notify.entity.NtfClientAppModule;
import com.fis.notify.model.mapper.NtfClientAppMapperImpl;
import com.fis.notify.repository.jpa.NtfClientAppModuleRepository;
import com.fis.notify.repository.jpa.NtfClientAppRepository;
import com.fis.notify.sender.FcmClient;
import com.fis.notify.service.ClientAppCredentialCipher;
import com.fis.notify.service.NotifyClientAppRouter;

import jakarta.validation.ValidationException;

/**
 * CRUD ứng dụng nhận thông báo: validate mã/URL/credential, luật 1 app WEB / phân hệ, appCode bất biến,
 * và credential KHÔNG BAO GIỜ ra khỏi service dạng rõ.
 */
class NtfClientAppServiceImplTest {

    private static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();

    private static String credentialJson;

    private NtfClientAppRepository repo;
    private NtfClientAppModuleRepository moduleRepo;
    private NotifyClientAppRouter router;
    private FcmClient fcm;
    private ClientAppCredentialCipher cipher;
    private NtfClientAppServiceImpl service;

    @BeforeAll
    static void taoCredentialThat() throws Exception {
        // Khoá RSA sinh tại chỗ: kiểm đúng đường fromStream của google-auth mà không dính khoá thật.
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        String pem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(g.generateKeyPair().getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n";
        credentialJson = json("service_account", "proj-1", pem);
    }

    private static String json(String type, String projectId, String privateKey) throws Exception {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", type);
        if (projectId != null) {
            m.put("project_id", projectId);
        }
        m.put("private_key_id", "kid");
        m.put("private_key", privateKey);
        m.put("client_email", "sa@proj-1.iam.gserviceaccount.com");
        m.put("client_id", "123");
        return new ObjectMapper().writeValueAsString(m);
    }

    @BeforeEach
    void setUp() {
        repo = mock(NtfClientAppRepository.class);
        moduleRepo = mock(NtfClientAppModuleRepository.class);
        router = mock(NotifyClientAppRouter.class);
        fcm = mock(FcmClient.class);
        cipher = mock(ClientAppCredentialCipher.class);
        when(cipher.encrypt(any())).thenAnswer(inv -> "ENC(" + inv.<String>getArgument(0).hashCode() + ")");
        service = new NtfClientAppServiceImpl(new NtfClientAppMapperImpl(), moduleRepo, router, fcm, cipher);
        ReflectionTestUtils.setField(service, "repo", repo);
        when(repo.save(any())).thenAnswer(inv -> {
            NtfClientApp a = inv.getArgument(0);
            if (a.getId() == null) {
                a.setId(7L);
            }
            return a;
        });
        when(moduleRepo.findByClientAppId(anyLong())).thenReturn(List.of());
    }

    private static NtfClientAppDto mobile() {
        return NtfClientAppDto.builder().appCode("APP_A").appName("App A").channelCode("MOBILE").baseUrl("dtnn://")
                .moduleCodes(List.of("doc", "REPORT")).build();
    }

    private static NtfClientAppDto web() {
        return NtfClientAppDto.builder().appCode("WEB_MAIN").appName("Web").channelCode("WEB")
                .baseUrl("https://dtnn.vn/app").moduleCodes(List.of("DOC")).build();
    }

    private static NtfClientApp existing(String channel, String credEnc) {
        return NtfClientApp.builder().id(5L).appCode("APP_A").appName("old").channelCode(channel).status(1)
                .baseUrl("dtnn://").fcmProjectId(credEnc == null ? null : "old-proj").fcmCredentialEnc(credEnc).build();
    }

    // region Mã và trường chung

    @ParameterizedTest
    @ValueSource(strings = {"a", "app_a", "APP-A", "APP A", "A", " ", "XXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXX"})
    @DisplayName("appCode sai (thường, ký tự lạ, quá ngắn/dài) -> 400, không ghi")
    void app_code_sai(String code) {
        NtfClientAppDto dto = mobile();
        dto.setAppCode(code);
        assertThatThrownBy(() -> service.create(dto)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("appCode");
        verify(repo, never()).save(any());
    }

    @Test
    @DisplayName("appCode trùng (kể cả dòng đã ngừng) -> 400")
    void app_code_trung() {
        when(repo.existsByAppCode("APP_A")).thenReturn(true);
        NtfClientAppDto dto = mobile();
        assertThatThrownBy(() -> service.create(dto)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("đã tồn tại");
    }

    @Test
    @DisplayName("Kênh sai / thiếu tên / không chọn phân hệ / status lạ -> 400")
    void truong_chung_sai() {
        NtfClientAppDto a = mobile();
        a.setChannelCode("SMS");
        NtfClientAppDto b = mobile();
        b.setAppName(" ");
        NtfClientAppDto c = mobile();
        c.setModuleCodes(List.of(" ", ""));
        NtfClientAppDto d = mobile();
        d.setStatus(2);
        NtfClientAppDto e = mobile();
        e.setModuleCodes(List.of("DOC;DROP"));
        for (NtfClientAppDto dto : List.of(a, b, c, d, e)) {
            assertThatThrownBy(() -> service.create(dto)).isInstanceOf(ValidationException.class);
        }
        verify(repo, never()).save(any());
    }

    @Test
    @DisplayName("Tạo MOBILE: lưu đủ trường, phân hệ chuẩn hoá HOA + bỏ trùng, mặc định STATUS=1, xoá cache định tuyến + credential")
    @SuppressWarnings("unchecked")
    void tao_mobile_thanh_cong() {
        NtfClientAppDto dto = mobile();
        dto.setModuleCodes(List.of("doc", "DOC", "REPORT"));

        NtfClientAppDto out = service.create(dto);

        ArgumentCaptor<NtfClientApp> saved = ArgumentCaptor.forClass(NtfClientApp.class);
        verify(repo).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(1);
        assertThat(saved.getValue().getCreatedAt()).isNotNull();
        // Defect 870: UPDATED_AT NULL bị Oracle xếp lên đầu khi sort DESC ⇒ ghi bằng CREATED_AT lúc tạo.
        assertThat(saved.getValue().getUpdatedAt()).isEqualTo(saved.getValue().getCreatedAt());
        assertThat(saved.getValue().getUpdatedBy()).isEqualTo(saved.getValue().getCreatedBy());
        ArgumentCaptor<List<NtfClientAppModule>> mods = ArgumentCaptor.forClass(List.class);
        verify(moduleRepo).saveAll(mods.capture());
        assertThat(mods.getValue()).extracting(NtfClientAppModule::getModuleCode).containsExactly("DOC", "REPORT");
        assertThat(mods.getValue()).allSatisfy(m -> assertThat(m.getClientAppId()).isEqualTo(7L));
        assertThat(out.getId()).isEqualTo(7L);
        assertThat(out.getModuleCodes()).containsExactly("DOC", "REPORT");
        assertThat(out.isHasCredential()).isFalse();
        verify(router).evictAll();
        verify(fcm).evict("APP_A");
    }

    // endregion

    // region Base URL

    @ParameterizedTest
    @ValueSource(strings = {"https://dtnn.vn", "http://10.15.24.72:8001/app", "HTTPS://dtnn.vn/a/b"})
    @DisplayName("WEB baseUrl hợp lệ")
    void web_base_url_hop_le(String url) {
        NtfClientAppDto dto = web();
        dto.setBaseUrl(url);
        assertThatCode(() -> service.create(dto)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://dtnn.vn/", "ftp://dtnn.vn", "dtnn://", "https://dtnn.vn/a?x=1", "https://dtnn.vn/#f",
            "https://user@dtnn.vn", "dtnn.vn/app", "https://", "https://dtnn.vn/a b"})
    @DisplayName("WEB baseUrl sai: '/' cuối, scheme lạ, query, fragment, userinfo, không scheme")
    void web_base_url_sai(String url) {
        NtfClientAppDto dto = web();
        dto.setBaseUrl(url);
        assertThatThrownBy(() -> service.create(dto)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("Base URL");
    }

    @Test
    @DisplayName("WEB để trống baseUrl -> lưu NULL (link giữ tương đối)")
    void web_khong_base_url() {
        NtfClientAppDto dto = web();
        dto.setBaseUrl("  ");
        assertThat(service.create(dto).getBaseUrl()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"dtnn://", "dtnn://app", "my-app+x.y://sub/path"})
    @DisplayName("MOBILE baseUrl hợp lệ: <scheme>:// kèm tiền tố đường dẫn tuỳ chọn")
    void mobile_base_url_hop_le(String url) {
        NtfClientAppDto dto = mobile();
        dto.setBaseUrl(url);
        assertThat(service.create(dto).getBaseUrl()).isEqualTo(url);
    }

    @Test
    @DisplayName("MOBILE baseUrl: scheme chuẩn hoá chữ thường")
    void mobile_scheme_chu_thuong() {
        NtfClientAppDto dto = mobile();
        dto.setBaseUrl("DTNN://App");
        assertThat(service.create(dto).getBaseUrl()).isEqualTo("dtnn://App");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "dtnn", "dtnn:/x", "://x", "1abc://", "http://x", "https://x", "javascript://x", "data://x",
            "file://x", "vbscript://x", "dtnn://app/", "dtnn:///x", "dtnn://a?b=1", "dtnn://a#f", "dtnn://a b"})
    @DisplayName("MOBILE baseUrl sai: bắt buộc, scheme web/nguy hiểm, '/' thừa, query, fragment, khoảng trắng")
    void mobile_base_url_sai(String url) {
        NtfClientAppDto dto = mobile();
        dto.setBaseUrl(url);
        assertThatThrownBy(() -> service.create(dto)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("Base URL");
    }

    // endregion

    // region Credential

    @Test
    @DisplayName("Credential hợp lệ -> mã hoá rồi lưu, fcmProjectId lấy từ project_id; DTO trả về và JSON của nó KHÔNG chứa credential")
    void credential_hop_le_khong_lo_ra() throws Exception {
        NtfClientAppDto dto = mobile();
        dto.setCredentialJson(credentialJson);

        NtfClientAppDto out = service.create(dto);

        ArgumentCaptor<NtfClientApp> saved = ArgumentCaptor.forClass(NtfClientApp.class);
        verify(repo).save(saved.capture());
        verify(cipher).encrypt(credentialJson);
        assertThat(saved.getValue().getFcmCredentialEnc()).startsWith("ENC(").doesNotContain("PRIVATE KEY");
        assertThat(saved.getValue().getFcmProjectId()).isEqualTo("proj-1");
        assertThat(out.getFcmProjectId()).isEqualTo("proj-1");
        assertThat(out.isHasCredential()).isTrue();
        assertThat(out.getCredentialJson()).isNull();
        String wire = MAPPER.writeValueAsString(out);
        assertThat(wire).doesNotContain("credentialJson").doesNotContain("clearCredential")
                .doesNotContain("PRIVATE KEY").doesNotContain("ENC(").contains("\"hasCredential\":true");
        // Chiều vào vẫn đọc được credentialJson từ body JSON của client.
        NtfClientAppDto in = MAPPER.readValue("{\"appCode\":\"X\",\"credentialJson\":\"abc\"}",
                NtfClientAppDto.class);
        assertThat(in.getCredentialJson()).isEqualTo("abc");
    }

    @Test
    @DisplayName("Credential sai: không phải JSON, sai type, thiếu trường, private_key hỏng -> 400, message KHÔNG lặp lại credential")
    void credential_sai() throws Exception {
        String notService = json("external_account", "p", "k");
        String noProject = json("service_account", null, "k");
        String badKey = json("service_account", "p", "-----BEGIN PRIVATE KEY-----\nSECRET-BAD\n-----END PRIVATE KEY-----\n");
        for (String bad : List.of("không phải json SECRET-X", "[]", notService, noProject, badKey)) {
            NtfClientAppDto dto = mobile();
            dto.setCredentialJson(bad);
            assertThatThrownBy(() -> service.create(dto)).isInstanceOf(ValidationException.class)
                    .hasMessageNotContaining("SECRET");
        }
        verify(repo, never()).save(any());
    }

    @Test
    @DisplayName("Kênh WEB không nhận credential")
    void web_khong_nhan_credential() {
        NtfClientAppDto dto = web();
        dto.setCredentialJson(credentialJson);
        assertThatThrownBy(() -> service.create(dto)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("WEB");
    }

    // endregion

    // region Nhiều app WEB cùng phân hệ (14/10/2026)

    @Test
    @DisplayName("Hai app WEB đang dùng cùng phục vụ một phân hệ -> được phép (mỗi web một hộp thư)")
    void hai_app_web_cung_phan_he_duoc_phep() {
        service.create(web());
        NtfClientAppDto second = web();
        second.setAppCode("WEB_PORTAL");
        service.create(second);
        verify(repo, times(2)).save(any());
    }

    // endregion

    // region Race, cache sau commit, sort

    @Test
    @DisplayName("INSERT vi phạm unique (race) -> 400 cùng kiểu, không lộ lỗi Oracle; sửa cũng vậy")
    void vi_pham_rang_buoc_thanh_400() {
        doThrow(new org.springframework.dao.DataIntegrityViolationException("ORA-00001"))
                .when(repo).flush();
        NtfClientAppDto createDto = mobile();
        assertThatThrownBy(() -> service.create(createDto)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("đã tồn tại").hasMessageNotContaining("ORA-");
        verify(router, never()).evictAll();

        when(repo.findById(5L)).thenReturn(Optional.of(existing("MOBILE", null)));
        NtfClientAppDto updateDto = mobile();
        assertThatThrownBy(() -> service.update(5L, updateDto)).isInstanceOf(ValidationException.class)
                .hasMessageNotContaining("ORA-");
    }

    @Test
    @DisplayName("Trong transaction: cache chỉ bị xoá SAU commit")
    void evict_sau_commit() {
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            service.create(mobile());
            verify(router, never()).evictAll();
            verify(fcm, never()).evict(any());

            for (var sync : org.springframework.transaction.support.TransactionSynchronizationManager
                    .getSynchronizations()) {
                sync.afterCommit();
            }
            verify(router).evictAll();
            verify(fcm).evict("APP_A");
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("search: sort ngoài whitelist bị bỏ (rơi về id giảm dần); cỡ trang kẹp 1..100")
    @SuppressWarnings("unchecked")
    void search_whitelist_sort_va_kep_trang() {
        when(repo.findAll(any(org.springframework.data.jpa.domain.Specification.class),
                any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of()));
        com.fis.common.model.request.SearchRequest<com.fis.notify.model.request.NtfClientAppFilterRequest> req =
                new com.fis.common.model.request.SearchRequest<>();
        com.fis.common.model.SortField bad = new com.fis.common.model.SortField();
        bad.setField("fcmCredentialEnc");
        req.setSorts(List.of(bad));
        com.fis.common.model.Pagination pg = new com.fis.common.model.Pagination();
        pg.setPage(1);
        pg.setSize(100000);
        req.setPagination(pg);

        service.search(req);

        ArgumentCaptor<org.springframework.data.domain.Pageable> p =
                ArgumentCaptor.forClass(org.springframework.data.domain.Pageable.class);
        verify(repo).findAll(any(org.springframework.data.jpa.domain.Specification.class), p.capture());
        assertThat(p.getValue().getPageSize()).isEqualTo(100);
        assertThat(p.getValue().getSort().stream().map(o -> o.getProperty() + ":" + o.getDirection()))
                .containsExactly("id:DESC");
    }

    // endregion

    // region Sửa / xoá

    @Test
    @DisplayName("Sửa: đổi appCode -> 400; không có app -> 400")
    void sua_khong_duoc_doi_app_code() {
        when(repo.findById(5L)).thenReturn(Optional.of(existing("MOBILE", null)));
        NtfClientAppDto dto = mobile();
        dto.setAppCode("APP_B");
        assertThatThrownBy(() -> service.update(5L, dto)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("appCode");
        NtfClientAppDto unknownDto = mobile();
        assertThatThrownBy(() -> service.update(99L, unknownDto)).isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("Sửa không gửi credentialJson -> GIỮ credential hiện có (không mã hoá lại)")
    void sua_giu_credential() {
        NtfClientApp e = existing("MOBILE", "ENC-OLD");
        when(repo.findById(5L)).thenReturn(Optional.of(e));

        NtfClientAppDto out = service.update(5L, mobile());

        assertThat(e.getFcmCredentialEnc()).isEqualTo("ENC-OLD");
        assertThat(e.getFcmProjectId()).isEqualTo("old-proj");
        assertThat(e.getAppName()).isEqualTo("App A");
        assertThat(e.getUpdatedAt()).isNotNull();
        assertThat(out.isHasCredential()).isTrue();
        verify(cipher, never()).encrypt(any());
        verify(fcm).evict("APP_A");
        verify(router).evictAll();
    }

    @Test
    @DisplayName("Sửa gửi credentialJson mới -> thay credential + project")
    void sua_thay_credential() {
        NtfClientApp e = existing("MOBILE", "ENC-OLD");
        when(repo.findById(5L)).thenReturn(Optional.of(e));
        NtfClientAppDto dto = mobile();
        dto.setCredentialJson(credentialJson);

        service.update(5L, dto);

        assertThat(e.getFcmCredentialEnc()).startsWith("ENC(");
        assertThat(e.getFcmProjectId()).isEqualTo("proj-1");
    }

    @Test
    @DisplayName("clearCredential=true -> xoá credential + project; vừa gửi mới vừa xoá -> 400")
    void sua_xoa_credential() {
        NtfClientApp e = existing("MOBILE", "ENC-OLD");
        when(repo.findById(5L)).thenReturn(Optional.of(e));
        NtfClientAppDto dto = mobile();
        dto.setClearCredential(true);

        NtfClientAppDto out = service.update(5L, dto);

        assertThat(e.getFcmCredentialEnc()).isNull();
        assertThat(e.getFcmProjectId()).isNull();
        assertThat(out.isHasCredential()).isFalse();

        NtfClientAppDto both = mobile();
        both.setClearCredential(true);
        both.setCredentialJson(credentialJson);
        assertThatThrownBy(() -> service.update(5L, both)).isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("Đổi MOBILE -> WEB: credential cũ bị xoá khỏi DB")
    void doi_sang_web_xoa_credential() {
        NtfClientApp e = existing("MOBILE", "ENC-OLD");
        when(repo.findById(5L)).thenReturn(Optional.of(e));
        NtfClientAppDto dto = web();
        dto.setAppCode(null);

        service.update(5L, dto);

        assertThat(e.getChannelCode()).isEqualTo("WEB");
        assertThat(e.getFcmCredentialEnc()).isNull();
        assertThat(e.getFcmProjectId()).isNull();
    }

    @Test
    @DisplayName("Sửa phân hệ: xoá dòng thừa, thêm dòng thiếu, giữ dòng còn lại")
    @SuppressWarnings("unchecked")
    void sua_phan_he_theo_diff() {
        NtfClientApp e = existing("MOBILE", null);
        when(repo.findById(5L)).thenReturn(Optional.of(e));
        NtfClientAppModule keep = NtfClientAppModule.builder().id(1L).clientAppId(5L).moduleCode("DOC").build();
        NtfClientAppModule drop = NtfClientAppModule.builder().id(2L).clientAppId(5L).moduleCode("IMPORT").build();
        when(moduleRepo.findByClientAppId(5L)).thenReturn(List.of(keep, drop));
        NtfClientAppDto dto = mobile();
        dto.setModuleCodes(List.of("DOC", "REPORT"));

        service.update(5L, dto);

        ArgumentCaptor<List<NtfClientAppModule>> removed = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<NtfClientAppModule>> added = ArgumentCaptor.forClass(List.class);
        verify(moduleRepo).deleteAll(removed.capture());
        verify(moduleRepo).saveAll(added.capture());
        assertThat(removed.getValue()).containsExactly(drop);
        assertThat(added.getValue()).extracting(NtfClientAppModule::getModuleCode).containsExactly("REPORT");
    }

    @Test
    @DisplayName("Xoá mềm: STATUS=0, xoá cache định tuyến + credential; không có app -> 400")
    void xoa_mem() {
        NtfClientApp e = existing("MOBILE", "ENC");
        when(repo.findById(5L)).thenReturn(Optional.of(e));

        service.softDelete(5L);

        assertThat(e.getStatus()).isZero();
        verify(router).evictAll();
        verify(fcm).evict("APP_A");
        verify(repo, never()).delete(any(NtfClientApp.class));
        assertThatThrownBy(() -> service.softDelete(99L)).isInstanceOf(ValidationException.class);
    }

    @Test
    @DisplayName("PM-691: app Hết hiệu lực -> gọi thẳng API Sửa/Xoá đều 400, không ghi")
    void het_hieu_luc_chi_duoc_xem() {
        NtfClientApp e = existing("WEB", null);
        e.setStatus(0);
        when(repo.findById(5L)).thenReturn(Optional.of(e));
        NtfClientAppDto dto = web();
        dto.setAppName("Doi ten");
        dto.setStatus(1);

        assertThatThrownBy(() -> service.update(5L, dto)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("hết hiệu lực");
        assertThatThrownBy(() -> service.softDelete(5L)).isInstanceOf(ValidationException.class)
                .hasMessageContaining("hết hiệu lực");

        assertThat(e.getAppName()).isEqualTo("old");
        assertThat(e.getStatus()).isZero();
        verify(repo, never()).save(any());
        verify(router, never()).evictAll();
    }

    // endregion
}
