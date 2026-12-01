package com.fis.core.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.common.util.MapperUtils;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Canh định dạng ngày trên <b>ĐÚNG bean {@code ObjectMapper} mà Spring MVC dùng</b>, dựng bằng
 * context Spring thật thay vì tự gọi {@code Jackson2ObjectMapperBuilder}.
 *
 * <p><b>Vì sao phải có test này, khi đã có {@link JacksonDateConfigTest}:</b> test kia tự dựng
 * mapper qua {@code Jackson2ObjectMapperBuilder} rồi áp customizer bằng tay. Cách đó bỏ lọt đúng
 * cái làm vỡ thật: {@code CoreConfig} khai một bean {@code ObjectMapper} tường minh, nên
 * {@code JacksonAutoConfiguration} lùi ({@code @ConditionalOnMissingBean}) và
 * {@code Jackson2ObjectMapperBuilderCustomizer} <b>không bao giờ được gọi</b>. Kết quả: 27/08 API
 * vẫn trả {@code dd/MM/yyyy} trong khi cả 8 test đều xanh.</p>
 *
 * <p>Nên test ở đây nạp {@code JacksonAutoConfiguration} + {@code CoreConfig} +
 * {@code JacksonDateConfig} cùng lúc — y như lúc service chạy — rồi lấy bean ra mà đo.</p>
 *
 * @since 27/08/2026
 */
class WebObjectMapperDateFormatTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
            .withUserConfiguration(CoreConfig.class, JacksonDateConfig.class);

    private static final LocalDateTime MOC = LocalDateTime.of(2026, 8, 22, 14, 45, 25);

    @Test
    @DisplayName("bean ObjectMapper của context ghi LocalDateTime theo RFC 3339 có offset")
    void beanCuaContext_ghiLocalDateTime_theoRfc3339() {
        context.run(ctx -> {
            ObjectMapper mapper = ctx.getBean(ObjectMapper.class);

            String json = mapper.writeValueAsString(MOC);

            assertThat(json).isEqualTo("\"2026-08-22T14:45:25+07:00\"");
            // Chốt tường minh: KHÔNG được quay về dd/MM/yyyy của MapperUtils.
            assertThat(json).doesNotContain("22/08/2026");
        });
    }

    @Test
    @DisplayName("bean ObjectMapper của context ghi LocalDate theo yyyy-MM-dd")
    void beanCuaContext_ghiLocalDate_theoIso() {
        context.run(ctx -> {
            ObjectMapper mapper = ctx.getBean(ObjectMapper.class);

            assertThat(mapper.writeValueAsString(LocalDate.of(2026, 8, 22)))
                    .isEqualTo("\"2026-08-22\"");
        });
    }

    @Test
    @DisplayName("đọc lại được cả chuỗi có offset lẫn chuỗi không offset")
    void beanCuaContext_docDuocCaHaiDang() {
        context.run(ctx -> {
            ObjectMapper mapper = ctx.getBean(ObjectMapper.class);

            assertThat(mapper.readValue("\"2026-08-22T14:45:25+07:00\"", LocalDateTime.class))
                    .isEqualTo(MOC);
            assertThat(mapper.readValue("\"2026-08-22T14:45:25\"", LocalDateTime.class))
                    .isEqualTo(MOC);
        });
    }

    /**
     * Ca đối chứng — chứng minh cơ chế gây lỗi thật sự tồn tại.
     *
     * <p>Mapper gốc của {@code MapperUtils} (thứ mà {@code CoreConfig} TỪNG trả về nguyên vẹn) ghi
     * {@code dd/MM/yyyy HH:mm:ss}. Đúng chuỗi mà API production trả về sáng 27/08.</p>
     */
    @Test
    @DisplayName("đối chứng: mapper gốc MapperUtils vẫn là dd/MM/yyyy — đó là nguồn của lỗi")
    void doiChung_mapperGoc_vanLaDdMmYyyy() throws Exception {
        String json = MapperUtils.getObjectMapper().writeValueAsString(MOC);

        assertThat(json).isEqualTo("\"22/08/2026 14:45:25\"");
    }

    /**
     * Chốt phạm vi ảnh hưởng: bean web phải là <b>bản copy</b>.
     *
     * <p>{@code MapperUtils.getObjectMapper()} trả singleton static dùng chung cho
     * {@code JsonUtils}, payload Kafka và JSON lưu trong DB. Nếu {@code CoreConfig} đăng ký module
     * thẳng lên nó thì đổi luôn định dạng ngày của mọi thứ đó — vượt xa phạm vi "ngày của API" và
     * có thể làm vỡ dữ liệu cũ. Test này vỡ ngay nếu ai đổi {@code copyObjectMapper()} thành
     * {@code getObjectMapper()}.</p>
     */
    @Test
    @DisplayName("bean web là bản copy — không làm bẩn singleton dùng chung của MapperUtils")
    void beanWeb_khongLamBan_singletonDungChung() {
        context.run(ctx -> {
            ObjectMapper web = ctx.getBean(ObjectMapper.class);

            assertThat(web).isNotSameAs(MapperUtils.getObjectMapper());
            // Singleton vẫn giữ định dạng cũ sau khi context đã dựng bean web.
            assertThat(MapperUtils.getObjectMapper().writeValueAsString(MOC))
                    .isEqualTo("\"22/08/2026 14:45:25\"");
        });
    }
}
