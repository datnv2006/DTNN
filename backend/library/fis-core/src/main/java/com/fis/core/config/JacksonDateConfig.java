package com.fis.core.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Định dạng ngày/giờ của MỌI API theo chuẩn REST dùng chung liên danh.
 *
 * <ul>
 *   <li>Ngày: {@code yyyy-MM-dd} — vd {@code 2026-08-27}</li>
 *   <li>Thời điểm: RFC 3339 CÓ offset — vd {@code 2026-08-27T09:50:48+07:00}</li>
 * </ul>
 *
 * <p><b>Vì sao phải viết serializer riêng thay vì dùng lại
 * {@code DateTimeUtils.createJavaTimeModule(dateFormat, dateTimeFormat)}:</b> hàm đó nhận pattern
 * dạng chuỗi rồi gọi {@code DateTimeFormatter.ofPattern}. Nhưng {@link LocalDateTime} KHÔNG mang
 * offset, nên pattern RFC 3339 (có {@code XXX}) sẽ ném
 * {@code UnsupportedTemporalTypeException} lúc chạy — build vẫn xanh, chỉ vỡ khi có request thật.
 * Ở đây gắn múi giờ vào rồi mới format.
 *
 * <p><b>Vì sao KHÔNG đổi 522 field sang {@code OffsetDateTime}:</b> cột trong Oracle là {@code DATE},
 * không lưu múi giờ; toàn bộ dữ liệu vốn đã ngầm là {@code +07:00}. Gắn múi ở biên serialize cho
 * kết quả đúng mà không phải sửa entity, JPA mapping và kiểu cột.
 *
 * <p>Bean này phủ toàn bộ ObjectMapper của tầng web. Vì vậy <b>cấm</b> khai {@code @JsonFormat}
 * cho trường ngày ở DTO — annotation thắng cấu hình toàn cục, thêm một cái là có một API lệch chuẩn
 * mà không ai thấy.
 */
@Configuration
public class JacksonDateConfig {

    /** Trùng với {@code spring.jackson.time-zone: GMT+7} khai trong application.yml các service. */
    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    /** {@code 2026-08-27} */
    public static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    /** {@code 2026-08-27T09:50:48+07:00} */
    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    /**
     * Module chứa toàn bộ serializer/deserializer ngày theo chuẩn liên danh.
     *
     * <p><b>Public và static vì có HAI đường vào phải dùng chung một nguồn format:</b></p>
     * <ol>
     *   <li>{@link #dtnnDateTimeCustomizer()} — cho ObjectMapper do Spring Boot tự dựng;</li>
     *   <li>{@code CoreConfig.objectMapper()} — bean tường minh, <b>đây mới là mapper tầng web
     *       thật sự dùng</b> trong các service của repo này.</li>
     * </ol>
     *
     * <p>⚠️ Chỉ có customizer là <b>không đủ</b>: hễ tồn tại một bean {@code ObjectMapper} tường
     * minh thì {@code JacksonAutoConfiguration} của Boot lùi ({@code @ConditionalOnMissingBean}),
     * kéo theo customizer không bao giờ được gọi. Đó chính là lý do bản 27/08 vẫn trả
     * {@code dd/MM/yyyy} dù test xanh — test tự dựng mapper qua
     * {@code Jackson2ObjectMapperBuilder} nên không thấy bean kia che mất.</p>
     *
     * <p>⚠️⚠️ <b>Trả về {@link SimpleModule}, KHÔNG phải {@code JavaTimeModule} — đừng đổi lại.</b>
     * {@code MapperFeature.IGNORE_DUPLICATE_MODULE_REGISTRATIONS} bật sẵn theo mặc định, và Jackson
     * so trùng module bằng {@code Module.getTypeId()} — mặc định là <b>tên lớp</b>. Vì
     * {@code MapperUtils} đã đăng ký một {@code JavaTimeModule} (với {@code dd/MM/yyyy}), nếu ở đây
     * cũng trả {@code JavaTimeModule} thì lần đăng ký thứ hai bị <b>bỏ qua im lặng</b>: không lỗi,
     * không cảnh báo, ngày vẫn ra {@code dd/MM/yyyy}. Đã dính đúng bẫy này ngày 27/08.</p>
     */
    public static SimpleModule rfcDateModule() {
        // Đặt tên riêng và KHÔNG dùng JavaTimeModule — xem cảnh báo ở javadoc trên.
        SimpleModule module = new SimpleModule("dtnn-rfc-date");

        module.addSerializer(LocalDate.class, new LocalDateRfcSerializer());
        module.addDeserializer(LocalDate.class, new LocalDateRfcDeserializer());

        module.addSerializer(LocalDateTime.class, new LocalDateTimeRfcSerializer());
        module.addDeserializer(LocalDateTime.class, new LocalDateTimeRfcDeserializer());

        module.addSerializer(OffsetDateTime.class, new OffsetDateTimeRfcSerializer());
        module.addSerializer(Instant.class, new InstantRfcSerializer());

        return module;
    }

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer dtnnDateTimeCustomizer() {
        return builder -> {
            builder.modulesToInstall(modules -> modules.add(rfcDateModule()));
            builder.timeZone(java.util.TimeZone.getTimeZone(ZONE));
        };
    }

    // region Serializers

    private static class LocalDateRfcSerializer extends JsonSerializer<LocalDate> {
        @Override
        public void serialize(LocalDate value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
            gen.writeString(DATE.format(value));
        }
    }

    /** Gắn múi {@code Asia/Ho_Chi_Minh} rồi mới format — {@code LocalDateTime} tự nó không có offset. */
    private static class LocalDateTimeRfcSerializer extends JsonSerializer<LocalDateTime> {
        @Override
        public void serialize(LocalDateTime value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
            gen.writeString(DATE_TIME.format(value.atZone(ZONE).toOffsetDateTime()));
        }
    }

    private static class OffsetDateTimeRfcSerializer extends JsonSerializer<OffsetDateTime> {
        @Override
        public void serialize(OffsetDateTime value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
            gen.writeString(DATE_TIME.format(value.atZoneSameInstant(ZONE).toOffsetDateTime()));
        }
    }

    private static class InstantRfcSerializer extends JsonSerializer<Instant> {
        @Override
        public void serialize(Instant value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
            gen.writeString(DATE_TIME.format(value.atZone(ZONE).toOffsetDateTime()));
        }
    }

    // endregion

    // region Deserializers

    private static class LocalDateRfcDeserializer extends JsonDeserializer<LocalDate> {
        @Override
        public LocalDate deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            String text = p.getText();
            if (text == null || text.isBlank()) {
                return null;
            }
            // Nhận cả "2026-08-27" lẫn "2026-08-27T09:50:48+07:00" — bên gọi hay gửi nguyên thời
            // điểm vào một trường vốn chỉ cần ngày; cắt phần giờ còn hơn ném lỗi 400.
            return LocalDate.parse(text.trim().substring(0, Math.min(10, text.trim().length())), DATE);
        }
    }

    private static class LocalDateTimeRfcDeserializer extends JsonDeserializer<LocalDateTime> {
        @Override
        public LocalDateTime deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            String text = p.getText();
            if (text == null || text.isBlank()) {
                return null;
            }
            String value = text.trim();
            // Có offset -> quy về giờ Việt Nam rồi bỏ offset. Không có -> hiểu luôn là giờ Việt Nam.
            if (value.length() > 19) {
                return OffsetDateTime.parse(value, DATE_TIME).atZoneSameInstant(ZONE).toLocalDateTime();
            }
            return LocalDateTime.parse(value);
        }
    }

    // endregion
}
