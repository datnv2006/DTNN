package com.fis.core.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.common.util.MapperUtils;
import com.fis.core.util.EncryptionUtils;
import lombok.RequiredArgsConstructor;
import org.jasypt.encryption.StringEncryptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * @author Phuc Vu Minh
 * @since 28/07/2025
 */
@Configuration
@EnableScheduling
@RequiredArgsConstructor
public class CoreConfig {
    
    /**
     * ObjectMapper của tầng web — <b>đây là mapper mà Spring MVC thật sự dùng</b> để đọc/ghi JSON
     * của mọi API trong repo này.
     *
     * <p>Vì bean này tồn tại, {@code JacksonAutoConfiguration} của Spring Boot lùi
     * ({@code @ConditionalOnMissingBean}) và <b>không</b> gọi tới
     * {@code Jackson2ObjectMapperBuilderCustomizer}. Nên định dạng ngày chuẩn liên danh phải được
     * gắn <b>ở đây</b>; khai riêng ở {@link JacksonDateConfig#dtnnDateTimeCustomizer()} là không
     * đủ — đó là lý do bản 27/08 vẫn trả {@code dd/MM/yyyy} dù test xanh.</p>
     *
     * <p>Hai chi tiết bắt buộc, đừng "dọn" mất:</p>
     * <ol>
     *   <li>{@link MapperUtils#copyObjectMapper()} chứ <b>KHÔNG</b> {@code getObjectMapper()}:
     *       hàm sau trả về <b>singleton static dùng chung</b>. Đăng ký module lên nó là đổi luôn
     *       JSON của {@code JsonUtils}, payload Kafka và JSON lưu trong DB — vượt xa phạm vi
     *       "định dạng ngày của API", và có thể làm vỡ dữ liệu cũ.</li>
     *   <li>Đăng ký {@code rfcDateModule()} <b>SAU</b> khi copy: bản copy đã mang JavaTimeModule
     *       của {@code MapperUtils} với {@code dd/MM/yyyy}; Jackson lấy serializer của module
     *       đăng ký sau, nên thứ tự này mới là thứ ghi đè được.</li>
     * </ol>
     */
    @Bean
    public ObjectMapper objectMapper() {
        return MapperUtils.copyObjectMapper()
                .registerModule(JacksonDateConfig.rfcDateModule());
    }
    
    /**
     * The default bean name is <i>jasyptStringEncryptor</i>.<br/>
     * But one can also override this by defining property "jasypt.encryptor.bean=encryptorBean"<br>
     * <a href="https://github.com/ulisesbocchio/jasypt-spring-boot">https://github.com/ulisesbocchio/jasypt-spring-boot</a>
     */
    @Bean(name = "jasyptStringEncryptor")
    public StringEncryptor stringEncryptor() {
        return EncryptionUtils.DEFAULT_ENCRYPTOR;
    }
}
