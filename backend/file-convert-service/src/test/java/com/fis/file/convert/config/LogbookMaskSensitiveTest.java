package com.fis.file.convert.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.zalando.logbook.BodyFilter;
import org.zalando.logbook.HeaderFilter;
import org.zalando.logbook.HttpHeaders;
import org.zalando.logbook.QueryFilter;
import org.zalando.logbook.autoconfigure.LogbookProperties;

import com.fis.logging.logbook.SensitiveDataMasking;

/**
 * Credential (cookie access_token/refresh_token, Authorization, token trong query/body) khong duoc lot vao log HTTP:
 * dung filter nhu {@code LogbookMaskingConfig} dung tu CHINH backend.yml cua service (gom ca vien noi
 * {@code fis.logging.mask-sensitive.enabled: ${LOG_MASK_SENSITIVE:true}}). PIN luon che ke ca khi tat.
 */
class LogbookMaskSensitiveTest {

    private static final String COOKIE = "access_token=eyJaaa.bbb; refresh_token=eyJccc.ddd";

    private record Filters(HeaderFilter header, QueryFilter query, BodyFilter body) {}

    /** @param envMask gia tri env LOG_MASK_SENSITIVE (null = khong dat -> mac dinh cua backend.yml). */
    private static Filters filtersFromBackendYml(String envMask) throws IOException {
        List<PropertySource<?>> loaded = new YamlPropertySourceLoader().load("backend", new ClassPathResource("backend.yml"));
        MutablePropertySources sources = new MutablePropertySources();
        if (envMask != null) {
            sources.addFirst(new MapPropertySource("env", Map.of("LOG_MASK_SENSITIVE", envMask)));
        }
        loaded.forEach(sources::addLast);
        Binder binder = new Binder(ConfigurationPropertySources.from(sources), new PropertySourcesPlaceholdersResolver(sources));
        LogbookProperties props = binder.bind("logbook", Bindable.of(LogbookProperties.class))
                .orElseThrow(() -> new IllegalStateException("backend.yml thieu logbook"));
        boolean enabled = binder.bind("fis.logging.mask-sensitive.enabled", Boolean.class)
                .orElseThrow(() -> new IllegalStateException("backend.yml thieu fis.logging.mask-sensitive.enabled"));
        return new Filters(SensitiveDataMasking.headerFilter(props, enabled), SensitiveDataMasking.queryFilter(props, enabled),
                SensitiveDataMasking.bodyFilter(enabled));
    }

    private static List<String> header(Filters f, String name, String value) {
        return f.header().filter(HttpHeaders.of(name, value)).get(name);
    }

    @Test
    void macDinh_cookieAuthorizationQueryBodyDeuBiChe() throws IOException {
        Filters f = filtersFromBackendYml(null);

        // Service co khai logbook.obfuscate.headers: Cookie thi che CA header ("XXX") — van khong lo token.
        assertThat(String.join(",", header(f, "Cookie", COOKIE))).doesNotContain("eyJaaa", "eyJccc");
        assertThat(String.join(",", header(f, "Set-Cookie", "access_token=eyJaaa.bbb; Path=/; HttpOnly")))
                .doesNotContain("eyJaaa");
        assertThat(header(f, "Authorization", "Bearer eyJaaa.bbb")).containsExactly("XXX");
        assertThat(f.query().filter("access_token=eyJaaa&page=1")).isEqualTo("access_token=XXX&page=1");
        assertThat(f.body().filter("application/json", "{\"refresh_token\":\"eyJccc\",\"token\":\"t0k\",\"ok\":1}"))
                .doesNotContain("eyJccc", "t0k").contains("\"ok\":1");
    }

    @Test
    void tat_credentialLoRaNhungPinVanBiChe() throws IOException {
        Filters f = filtersFromBackendYml("false");

        assertThat(f.body().filter("application/json", "{\"token\":\"t0k\",\"pin\":\"482915\"}"))
                .contains("t0k").doesNotContain("482915");
        assertThat(header(f, "X-Sim-Pin", "482915")).containsExactly("XXX");
    }

    @Test
    void bat_xSimPinVaPinBiChe() throws IOException {
        Filters f = filtersFromBackendYml("true");

        assertThat(header(f, "X-Sim-Pin", "482915")).containsExactly("XXX");
        assertThat(f.body().filter("application/json", "{\"pin\":\"482915\"}")).doesNotContain("482915");
    }
}
