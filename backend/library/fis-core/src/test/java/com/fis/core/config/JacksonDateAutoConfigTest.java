package com.fis.core.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm {@link JacksonDateConfig} thực sự ĐƯỢC Spring nạp và thắng cấu hình mặc định của Boot.
 *
 * <p>Khác với {@code JacksonDateConfigTest} — bài đó dựng ObjectMapper bằng tay nên chỉ chứng minh
 * logic serializer đúng. Bài này kiểm mắt xích dễ đứt hơn: nếu bean không được nạp (bị gỡ khỏi
 * component scan, hay bị một cấu hình Jackson khác đè), ngày sẽ ra ISO mặc định
 * {@code 2026-08-27T09:50:48} — THIẾU offset, sai chuẩn liên danh, mà không có lỗi nào báo.
 */
class JacksonDateAutoConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
            .withUserConfiguration(JacksonDateConfig.class);

    @Test
    @DisplayName("Bean được nạp và ObjectMapper của Spring dùng đúng định dạng liên danh")
    void customizerIsAppliedToSpringManagedMapper() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(JacksonDateConfig.class);

            ObjectMapper mapper = context.getBean(ObjectMapper.class);

            assertThat(mapper.writeValueAsString(LocalDate.of(2026, 8, 27)))
                    .isEqualTo("\"2026-08-27\"");

            // Điểm mấu chốt: PHẢI có offset. Mặc định của Boot ra "2026-08-27T09:50:48" (thiếu +07:00).
            assertThat(mapper.writeValueAsString(LocalDateTime.of(2026, 8, 27, 9, 50, 48)))
                    .isEqualTo("\"2026-08-27T09:50:48+07:00\"");
        });
    }

    @Test
    @DisplayName("Không có bean thì Boot ra định dạng THIẾU offset — chứng minh bean là thứ tạo khác biệt")
    void withoutBeanBootProducesNonCompliantFormat() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
                .run(context -> {
                    ObjectMapper mapper = context.getBean(ObjectMapper.class);
                    assertThat(mapper.writeValueAsString(LocalDateTime.of(2026, 8, 27, 9, 50, 48)))
                            .doesNotContain("+07:00");
                });
    }
}
