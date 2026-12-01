package com.fis.notify.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.fis.notify.document.NotifyDeviceToken;
import com.fis.notify.entity.NtfClientApp;
import com.fis.notify.repository.jpa.NtfClientAppRepository;
import com.fis.notify.repository.mongo.NotifyDeviceTokenRepository;

class MobileDeviceTokenServiceTest {

    private NotifyDeviceTokenRepository repo;
    private NtfClientAppRepository apps;
    private MobileDeviceTokenService service;

    @BeforeEach
    void setUp() {
        repo = mock(NotifyDeviceTokenRepository.class);
        apps = mock(NtfClientAppRepository.class);
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(apps.findByAppCode("APP_A")).thenReturn(Optional.of(app("MOBILE", 1)));
        service = new MobileDeviceTokenService(repo, apps);
    }

    private static NtfClientApp app(String channel, Integer status) {
        return NtfClientApp.builder().id(1L).appCode("APP_A").channelCode(channel).status(status).build();
    }

    @Test
    @DisplayName("Token mới -> tạo dòng, gắn appCode, platform viết hoa, token trim")
    void token_moi() {
        when(repo.findByToken("abc")).thenReturn(Optional.empty());
        NotifyDeviceToken d = service.register("u1", " abc ", "android", " APP_A ");
        assertThat(d.getToken()).isEqualTo("abc");
        assertThat(d.getUsername()).isEqualTo("u1");
        assertThat(d.getAppCode()).isEqualTo("APP_A");
        assertThat(d.getPlatform()).isEqualTo("ANDROID");
        assertThat(d.getCreatedAt()).isNotNull();
        assertThat(d.getLastSeenAt()).isNotNull();
    }

    @Test
    @DisplayName("appCode viết thường được chuẩn hoá HOA trước khi tra và lưu")
    void app_code_chu_thuong() {
        when(repo.findByToken("abc")).thenReturn(Optional.empty());
        assertThat(service.register("u1", "abc", null, " app_a ").getAppCode()).isEqualTo("APP_A");
        verify(apps).findByAppCode("APP_A");
    }

    @Test
    @DisplayName("Platform tuỳ chọn: bỏ trống vẫn đăng ký được")
    void khong_platform() {
        when(repo.findByToken("abc")).thenReturn(Optional.empty());
        assertThat(service.register("u1", "abc", null, "APP_A").getPlatform()).isNull();
    }

    @Test
    @DisplayName("Token đã gắn người khác -> chuyển sang người đăng ký sau, đổi cả appCode")
    void token_doi_chu() {
        NotifyDeviceToken old = NotifyDeviceToken.builder().id("1").token("abc").username("u0").appCode("APP_OLD").build();
        when(repo.findByToken("abc")).thenReturn(Optional.of(old));
        NotifyDeviceToken d = service.register("u1", "abc", null, "APP_A");
        assertThat(d.getUsername()).isEqualTo("u1");
        assertThat(d.getAppCode()).isEqualTo("APP_A");
    }

    @Test
    @DisplayName("Token rỗng -> IllegalArgumentException, không ghi")
    void token_rong() {
        assertThatThrownBy(() -> service.register("u1", "  ", null, "APP_A"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(repo, never()).save(any());
    }

    @Test
    @DisplayName("appCode thiếu / lạ / ngừng / không phải MOBILE -> IllegalArgumentException (400), không ghi")
    void app_code_khong_hop_le() {
        when(apps.findByAppCode("APP_STOP")).thenReturn(Optional.of(app("MOBILE", 0)));
        when(apps.findByAppCode("APP_WEB")).thenReturn(Optional.of(app("WEB", 1)));
        when(apps.findByAppCode("APP_NONE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.register("u1", "abc", null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("appCode là bắt buộc");
        assertThatThrownBy(() -> service.register("u1", "abc", null, "  "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.register("u1", "abc", null, "APP_NONE"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("chưa được khai báo");
        assertThatThrownBy(() -> service.register("u1", "abc", null, "APP_STOP"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("đã ngừng");
        assertThatThrownBy(() -> service.register("u1", "abc", null, "APP_WEB"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("không phải app MOBILE");
        verify(repo, never()).save(any());
    }

    @Test
    @DisplayName("Vượt MAX_DEVICES_PER_USER trong CÙNG app -> xoá máy cũ nhất, giữ đủ hạn")
    @SuppressWarnings("unchecked")
    void cat_bot_may_cu() {
        when(repo.findByToken("t9")).thenReturn(Optional.empty());
        List<NotifyDeviceToken> seven = IntStream.range(0, 7)
                .mapToObj(i -> NotifyDeviceToken.builder().token("t" + i).username("u1").appCode("APP_A").build())
                .toList();
        when(repo.findByUsernameAndAppCodeOrderByLastSeenAtDesc("u1", "APP_A")).thenReturn(seven);

        service.register("u1", "t9", "android", "APP_A");

        ArgumentCaptor<Iterable<NotifyDeviceToken>> removed = ArgumentCaptor.forClass(Iterable.class);
        verify(repo).deleteAll(removed.capture());
        assertThat(removed.getValue()).extracting(NotifyDeviceToken::getToken).containsExactly("t5", "t6");
    }

    @Test
    @DisplayName("Hạn số máy tính theo (người × app): app khác không bị cắt")
    void han_tinh_theo_app() {
        when(repo.findByToken("t1")).thenReturn(Optional.empty());
        when(repo.findByUsernameAndAppCodeOrderByLastSeenAtDesc("u1", "APP_A")).thenReturn(List.of());

        service.register("u1", "t1", null, "APP_A");

        verify(repo, never()).findByUsername(any());
        verify(repo, never()).deleteAll(any(Iterable.class));
    }

    @Test
    @DisplayName("Gỡ: chỉ xoá kèm username của chính mình")
    void go_dang_ky() {
        when(repo.deleteByTokenAndUsername("abc", "u1")).thenReturn(1L);
        assertThat(service.unregister("u1", "abc")).isTrue();
        assertThat(service.unregister("u1", " ")).isFalse();
    }
}
