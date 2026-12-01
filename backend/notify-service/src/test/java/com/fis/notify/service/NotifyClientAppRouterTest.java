package com.fis.notify.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.fis.notify.entity.NtfClientApp;
import com.fis.notify.entity.NtfClientAppModule;
import com.fis.notify.repository.jpa.NtfClientAppModuleRepository;
import com.fis.notify.repository.jpa.NtfClientAppRepository;

class NotifyClientAppRouterTest {

    private NtfClientAppRepository repo;
    private NtfClientAppModuleRepository moduleRepo;
    private NotifyClientAppRouter router;

    @BeforeEach
    void setUp() {
        repo = mock(NtfClientAppRepository.class);
        moduleRepo = mock(NtfClientAppModuleRepository.class);
        router = new NotifyClientAppRouter(repo, moduleRepo);
    }

    private static NtfClientApp app(String code) {
        return NtfClientApp.builder().id(1L).appCode(code).appName(code).channelCode("MOBILE").baseUrl("dtnn://")
                .fcmProjectId("p").fcmCredentialEnc("ENC").status(1).build();
    }

    @Test
    @DisplayName("Tra theo (kênh × phân hệ) chuẩn hoá HOA, cache trong TTL, evictAll thì hỏi lại DB")
    void cache_va_evict() {
        when(repo.findActiveByChannelAndModule("MOBILE", "DOC")).thenReturn(List.of(app("APP_A")));

        assertThat(router.activeApps("mobile", " doc ")).extracting(NotifyClientAppRouter.Route::appCode)
                .containsExactly("APP_A");
        router.activeApps("MOBILE", "DOC");
        verify(repo, times(1)).findActiveByChannelAndModule("MOBILE", "DOC");

        router.evictAll();
        router.activeApps("MOBILE", "DOC");
        verify(repo, times(2)).findActiveByChannelAndModule("MOBILE", "DOC");
    }

    @Test
    @DisplayName("Thiếu kênh/phân hệ -> rỗng, không truy vấn")
    void thieu_khoa() {
        assertThat(router.activeApps(null, "DOC")).isEmpty();
        assertThat(router.activeApps("WEB", " ")).isEmpty();
        verify(repo, times(0)).findActiveByChannelAndModule(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("Ghép link: base '<scheme>://' bỏ '/' đầu; base có tiền tố nối thẳng; không base giữ path; không path -> null")
    void ghep_link() {
        assertThat(NotifyClientAppRouter.join("dtnn://", "/doc/1")).isEqualTo("dtnn://doc/1");
        assertThat(NotifyClientAppRouter.join("dtnn://app", "/doc/1")).isEqualTo("dtnn://app/doc/1");
        assertThat(NotifyClientAppRouter.join("https://dtnn.vn/web", "/report/x?a=1"))
                .isEqualTo("https://dtnn.vn/web/report/x?a=1");
        assertThat(NotifyClientAppRouter.join(null, "/doc/1")).isEqualTo("/doc/1");
        assertThat(NotifyClientAppRouter.join("  ", "/doc/1")).isEqualTo("/doc/1");
        assertThat(NotifyClientAppRouter.join("dtnn://", null)).isNull();
    }

    @Test
    @DisplayName("Route.toString không lộ credential (dù đã mã hoá)")
    void to_string_khong_lo_credential() {
        NotifyClientAppRouter.Route r = new NotifyClientAppRouter.Route("A", "n", "MOBILE", "x://", "p", "SECRET-ENC");
        assertThat(r.toString()).doesNotContain("SECRET-ENC");
        assertThat(r.hasCredential()).isTrue();
    }

    @Test
    @DisplayName("activeWebApp: chỉ app WEB đang dùng, kèm phân hệ; MOBILE / đã ngừng / sai mã -> rỗng")
    void active_web_app() {
        NtfClientApp web = NtfClientApp.builder().id(6L).appCode("DTNN_WEB").appName("Web").channelCode("WEB")
                .baseUrl("http://10.15.24.72:8095").status(1).build();
        NtfClientApp stopped = NtfClientApp.builder().id(7L).appCode("OLD_WEB").channelCode("WEB").status(0).build();
        when(repo.findByAppCode("DTNN_WEB")).thenReturn(java.util.Optional.of(web));
        when(repo.findByAppCode("OLD_WEB")).thenReturn(java.util.Optional.of(stopped));
        when(repo.findByAppCode("APP_A")).thenReturn(java.util.Optional.of(app("APP_A")));
        when(moduleRepo.findByClientAppId(6L)).thenReturn(List.of(
                NtfClientAppModule.builder().moduleCode("DOC").build(), NtfClientAppModule.builder().moduleCode("REPORT").build()));

        var app = router.activeWebApp(" DTNN_WEB ").orElseThrow();
        assertThat(app.modules()).containsExactlyInAnyOrder("DOC", "REPORT");
        assertThat(app.link("/doc/1")).isEqualTo("http://10.15.24.72:8095/doc/1");
        assertThat(app.link("http://khac/x")).as("link tuyệt đối cũ giữ nguyên").isEqualTo("http://khac/x");
        assertThat(router.activeWebApp("OLD_WEB")).isEmpty();
        assertThat(router.activeWebApp("APP_A")).isEmpty();
        assertThat(router.activeWebApp("KHONG_CO")).isEmpty();
        assertThat(router.activeWebApp(null)).isEmpty();
    }
}
