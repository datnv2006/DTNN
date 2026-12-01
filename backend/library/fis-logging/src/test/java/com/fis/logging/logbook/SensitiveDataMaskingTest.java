package com.fis.logging.logbook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.zalando.logbook.BodyFilter;
import org.zalando.logbook.HeaderFilter;
import org.zalando.logbook.HttpHeaders;
import org.zalando.logbook.QueryFilter;
import org.zalando.logbook.autoconfigure.LogbookProperties;

class SensitiveDataMaskingTest {

    private final LogbookProperties props = new LogbookProperties();

    private HttpHeaders headers(boolean enabled, String name, String value) {
        HeaderFilter f = SensitiveDataMasking.headerFilter(props, enabled);
        return f.filter(HttpHeaders.of(name, value));
    }

    @Test
    void cookie_giuTenCheGiaTri() {
        HttpHeaders out = headers(true, "Cookie", "access_token=eyJabc; refresh_token=eyJxyz; theme=dark");
        assertThat(out.get("Cookie")).containsExactly("access_token=XXX; refresh_token=XXX; theme=XXX");
    }

    @Test
    void setCookie_cheGiaTriDau_giuThuocTinh() {
        HttpHeaders out = headers(true, "Set-Cookie", "access_token=eyJabc; Path=/; HttpOnly; Max-Age=300");
        assertThat(out.get("Set-Cookie")).containsExactly("access_token=XXX; Path=/; HttpOnly; Max-Age=300");
    }

    @Test
    void headerCredential_biCheKhiBat() {
        for (String h : List.of("Authorization", "authorization", "Proxy-Authorization", "X-Fake-Admin-Key", "X-Sim-Pin")) {
            assertThat(headers(true, h, "secret").get(h)).as(h).containsExactly("XXX");
        }
    }

    @Test
    void headerKhac_giuNguyen() {
        assertThat(headers(true, "Accept", "application/json").get("Accept")).containsExactly("application/json");
    }

    @Test
    void tat_cookieLoXongNhungXSimPinVanChe() {
        assertThat(headers(false, "Cookie", "access_token=eyJabc").get("Cookie")).containsExactly("access_token=eyJabc");
        assertThat(headers(false, "X-Fake-Admin-Key", "k").get("X-Fake-Admin-Key")).containsExactly("k");
        assertThat(headers(false, "X-Sim-Pin", "482915").get("X-Sim-Pin")).containsExactly("XXX");
    }

    @Test
    void tat_authorizationVeMacDinhLogbook() {
        // Tat cong tac = hanh vi cu: Logbook van che Authorization.
        assertThat(headers(false, "Authorization", "Bearer abc").get("Authorization")).containsExactly("XXX");
    }

    @Test
    void query_cheTokenKhongPhanBietHoaThuong() {
        QueryFilter f = SensitiveDataMasking.queryFilter(props, true);
        String out = f.filter("Access_Token=a1&code=c1&x=1&id_token=i1&refresh_token=r1&client_secret=s&password=p&pin=9");
        assertThat(out).isEqualTo("Access_Token=XXX&code=XXX&x=1&id_token=XXX&refresh_token=XXX&client_secret=XXX&password=XXX&pin=XXX");
    }

    @Test
    void query_tat_chiChePinVaMacDinh() {
        QueryFilter f = SensitiveDataMasking.queryFilter(props, false);
        assertThat(f.filter("code=c1&pin=9&x=1")).isEqualTo("code=c1&pin=XXX&x=1");
    }

    @Test
    void jsonBody_cheMoiKhoaCredential_keCaLongVaCamelCase() {
        BodyFilter f = SensitiveDataMasking.bodyFilter(true);
        String body = "{\"access_token\":\"A\",\"data\":{\"Refresh_Token\" : \"R\",\"n\":1},\"refreshToken\":\"R2\","
                + "\"id_token\":\"I\",\"client_secret\":\"S\",\"password\":\"P\",\"token\":\"T\",\"pin\":482915,\"keep\":\"ok\"}";
        String out = f.filter("application/json;charset=UTF-8", body);
        assertThat(out).doesNotContain("\"A\"", "\"R\"", "\"R2\"", "\"I\"", "\"S\"", "\"P\"", "\"T\"", "482915")
                .contains("\"keep\":\"ok\"", "\"n\":1");
    }

    @Test
    void jsonBody_giaTriCoDauNhayEscape_cheTron() {
        String out = SensitiveDataMasking.bodyFilter(true).filter("application/json", "{\"password\":\"a\\\"b\",\"k\":\"v\"}");
        assertThat(out).isEqualTo("{\"password\":\"XXX\",\"k\":\"v\"}");
    }

    @Test
    void jsonBody_tat_chiChePin() {
        String out = SensitiveDataMasking.bodyFilter(false)
                .filter("application/json", "{\"token\":\"A\",\"pin\":\"1234\"}");
        assertThat(out).contains("\"token\":\"A\"").doesNotContain("1234");
    }

    @Test
    void formBody_cheCredential() {
        String out = SensitiveDataMasking.bodyFilter(true)
                .filter("application/x-www-form-urlencoded", "grant_type=refresh_token&refresh_token=R&code=C");
        assertThat(out).isEqualTo("grant_type=refresh_token&refresh_token=XXX&code=XXX");
    }

    @Test
    void bodyKhongPhaiJson_giuNguyen() {
        assertThat(SensitiveDataMasking.bodyFilter(true).filter("text/plain", "password is here")).isEqualTo("password is here");
    }
}
