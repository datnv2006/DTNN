package com.fis.configengine.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.zalando.logbook.BodyFilter;
import org.zalando.logbook.autoconfigure.LogbookAutoConfiguration;
import org.zalando.logbook.autoconfigure.LogbookProperties;

/**
 * Body JSON {"pin": "..."} của các API Phê duyệt/Ký cũ không được lọt vào log HTTP: dựng BodyFilter đúng như Logbook
 * autoconfigure dựng từ CHÍNH backend.yml của service (không giả lập cấu hình).
 */
class LogbookPinObfuscationTest {

    private static BodyFilter jsonBodyFilterFromBackendYml() throws IOException {
        List<PropertySource<?>> loaded = new YamlPropertySourceLoader().load("backend", new ClassPathResource("backend.yml"));
        MutablePropertySources sources = new MutablePropertySources();
        loaded.forEach(sources::addLast);
        LogbookProperties props = new Binder(ConfigurationPropertySources.from(sources))
                .bind("logbook", Bindable.of(LogbookProperties.class)).orElseThrow(() -> new IllegalStateException("backend.yml thieu logbook"));
        return new LogbookAutoConfiguration(props).jsonBodyFieldsFilter();
    }

    @Test
    void bodyJsonCoTruongPin_giaTriBiChe_truongKhacGiuNguyen() throws IOException {
        String logged = jsonBodyFilterFromBackendYml().filter("application/json", "{\"pin\":\"482915\",\"reason\":\"ok\"}");

        assertThat(logged).doesNotContain("482915").contains("\"pin\"").contains("\"reason\":\"ok\"");
    }

    @Test
    void pinLongTrongDoiTuong_vaCoKhoangTrang_vanBiChe() throws IOException {
        String logged = jsonBodyFilterFromBackendYml()
                .filter("application/json;charset=UTF-8", "{\"data\": {\"id\": 7, \"pin\" :  \"73051\"}}");

        assertThat(logged).doesNotContain("73051").contains("\"id\":7").contains("XXX");
    }
}
