package com.fis.approval.sign;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlaceholderSignerGuardTest {

    private static MockEnvironment env(String profile, String allow) {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles(profile);
        if (allow != null) {
            env.setProperty(PlaceholderSignerGuard.ALLOW_PROPERTY, allow);
        }
        return env;
    }

    @Test
    void prod_khong_dat_co_thi_chan() {
        var prodEnv = env("prod", null);
        assertThatThrownBy(() -> PlaceholderSignerGuard.check(prodEnv, "PdfSigner"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prod");
    }

    @Test
    void prod_co_false_thi_van_chan() {
        var uatEnv = env("uat", "false");
        assertThatThrownBy(() -> PlaceholderSignerGuard.check(uatEnv, "PdfSigner"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void may_dev_profile_prod_bat_co_thi_cho_ky_gia() {
        assertThatCode(() -> PlaceholderSignerGuard.check(env("prod", "true"), "PdfSigner"))
                .doesNotThrowAnyException();
    }

    @Test
    void profile_dev_luon_cho_qua() {
        assertThatCode(() -> PlaceholderSignerGuard.check(env("dev", null), "PdfSigner"))
                .doesNotThrowAnyException();
    }
}
