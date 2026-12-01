package com.fis.core.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.common.constants.ErrorCode;
import com.fis.common.model.response.ApiResponse;
import com.fis.common.model.response.ErrorResponse;
import com.fis.common.model.response.FieldErrorDetail;
import com.fis.common.model.response.ResponseMeta;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm hình dạng JSON thật sự đi ra khỏi API, theo chuẩn REST dùng chung của liên danh.
 *
 * <p>Đây là những thứ KHÔNG lỗi biên dịch khi làm sai: định dạng ngày sai một ký tự, thiếu offset,
 * hay thừa một trường trong envelope đều build xanh và chỉ lộ ra khi bên tích hợp gọi thật.
 */
class JacksonDateConfigTest {

    /** Dựng ObjectMapper đúng như Spring Boot dựng cho tầng web, có áp customizer của ta. */
    private final ObjectMapper mapper = buildWebMapper();

    private static ObjectMapper buildWebMapper() {
        Jackson2ObjectMapperBuilder builder = Jackson2ObjectMapperBuilder.json();
        new JacksonDateConfig().dtnnDateTimeCustomizer().customize(builder);
        return builder.build();
    }

    @Test
    @DisplayName("Ngày ra yyyy-MM-dd, thời điểm ra RFC 3339 có offset +07:00")
    void serialisesDatesPerLienDanhStandard() throws Exception {
        record Sample(LocalDate ngay, LocalDateTime thoiDiem, OffsetDateTime coOffset) {
        }

        String json = mapper.writeValueAsString(new Sample(
                LocalDate.of(2026, 8, 27),
                LocalDateTime.of(2026, 8, 27, 9, 50, 48),
                OffsetDateTime.parse("2026-08-27T09:50:48+07:00")));

        // LocalDateTime không mang offset -> phải được gắn Asia/Ho_Chi_Minh trước khi format
        assertThat(json)
                .contains("\"ngay\":\"2026-08-27\"")
                .contains("\"thoiDiem\":\"2026-08-27T09:50:48+07:00\"")
                .contains("\"coOffset\":\"2026-08-27T09:50:48+07:00\"")
                // Cấm quay lại định dạng cũ
                .doesNotContain("27/08/2026");
    }

    @Test
    @DisplayName("Đọc được cả chuỗi có offset lẫn chuỗi ISO không offset")
    void parsesBothOffsetAndPlainIso() throws Exception {
        record Sample(LocalDateTime thoiDiem) {
        }

        // Bên gọi gửi giờ UTC -> phải quy về giờ Việt Nam (+7), không được giữ nguyên số
        assertThat(mapper.readValue("{\"thoiDiem\":\"2026-08-27T02:50:48Z\"}", Sample.class).thoiDiem())
                .isEqualTo(LocalDateTime.of(2026, 8, 27, 9, 50, 48));

        // Không có offset -> hiểu luôn là giờ Việt Nam
        assertThat(mapper.readValue("{\"thoiDiem\":\"2026-08-27T09:50:48\"}", Sample.class).thoiDiem())
                .isEqualTo(LocalDateTime.of(2026, 8, 27, 9, 50, 48));
    }

    @Test
    @DisplayName("Trường chỉ cần ngày vẫn nhận được chuỗi có kèm giờ")
    void toleratesDateTimeSentIntoDateField() throws Exception {
        record Sample(LocalDate ngay) {
        }

        assertThat(mapper.readValue("{\"ngay\":\"2026-08-27T09:50:48+07:00\"}", Sample.class).ngay())
                .isEqualTo(LocalDate.of(2026, 8, 27));
    }

    @Test
    @DisplayName("Envelope thành công đúng 3 khoá: data · message · meta")
    void successEnvelopeShape() throws Exception {
        ApiResponse<Map<String, Object>> body = ApiResponse.<Map<String, Object>>builder()
                .data(Map.of("id", 1))
                .message("Thêm mới thành công")
                .meta(ResponseMeta.builder()
                        .traceId("f337433e-1ece-2d42-fd6c-8afb987981cf")
                        .timestamp(OffsetDateTime.parse("2026-08-27T09:50:48+07:00"))
                        .duration(97L)
                        .path("/category/api/ap-domain/create")
                        .build())
                .build();

        @SuppressWarnings("unchecked")
        Map<String, Object> json = mapper.readValue(mapper.writeValueAsString(body), Map.class);

        assertThat(json)
                .containsOnlyKeys("data", "message", "meta")
                // Các trường của envelope CŨ không được quay lại
                .doesNotContainKeys("status", "requestId", "startTime", "endTime", "path", "error");

        @SuppressWarnings("unchecked")
        Map<String, Object> meta = (Map<String, Object>) json.get("meta");
        assertThat(meta)
                .containsOnlyKeys("traceId", "timestamp", "duration", "path")
                .containsEntry("timestamp", "2026-08-27T09:50:48+07:00");
    }

    @Test
    @DisplayName("Envelope lỗi đúng 6 khoá, errors[] có field · code · message")
    void errorEnvelopeShape() throws Exception {
        ErrorResponse body = ErrorResponse.builder()
                .title("Dữ liệu không hợp lệ")
                .status(400)
                .detail("Số lượng yêu cầu vượt quá số lượng khả dụng.")
                .code(ErrorCode.VALIDATION_FAILED)
                .traceId("f337433e-1ece-2d42-fd6c-8afb987981cf")
                .errors(List.of(FieldErrorDetail.builder()
                        .field("quantity")
                        .code("EXCEEDS_AVAILABLE_QUANTITY")
                        .message("Số lượng yêu cầu là 1.000 kg, số lượng khả dụng là 800 kg.")
                        .build()))
                .build();

        @SuppressWarnings("unchecked")
        Map<String, Object> json = mapper.readValue(mapper.writeValueAsString(body), Map.class);

        assertThat(json)
                .containsOnlyKeys("title", "status", "detail", "code", "traceId", "errors")
                // Lỗi KHÔNG được dùng chung hình dạng với thành công
                .doesNotContainKeys("data", "message", "meta");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> errors = (List<Map<String, Object>>) json.get("errors");
        assertThat(errors).hasSize(1);
        assertThat(errors.get(0)).containsOnlyKeys("field", "code", "message");
    }

    @Test
    @DisplayName("Không có lỗi trường thì bỏ hẳn khoá errors, không trả mảng rỗng")
    void omitsEmptyErrorsArray() throws Exception {
        ErrorResponse body = ErrorResponse.builder()
                .title("Không tìm thấy dữ liệu")
                .status(404)
                .detail("Không tìm thấy bản ghi")
                .code(ErrorCode.NOT_FOUND)
                .traceId("abc")
                .build();

        assertThat(mapper.writeValueAsString(body)).doesNotContain("errors");
    }
}
