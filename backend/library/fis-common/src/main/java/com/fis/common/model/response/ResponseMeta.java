package com.fis.common.model.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Khối {@code meta} của response thành công, theo chuẩn REST dùng chung của liên danh.
 *
 * <p>Sheet chuẩn chỉ nêu {@code traceId}. Ba trường còn lại giữ lại từ {@code ApiResponse} cũ vì
 * đang dùng để truy vết hiệu năng; sheet mô tả {@code meta} là một object nên thêm trường không
 * lệch chuẩn.
 *
 * <p>{@code startTime}/{@code endTime} của bản cũ bị bỏ — đã có {@code duration} thay thế, giữ cả
 * ba chỉ làm response dài thêm mà không thêm thông tin.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ResponseMeta {

    /**
     * Định danh cả chuỗi gọi, dạng UUID. Cùng giá trị với {@code traceId} trong log JSON và với
     * header {@code X-Request-Id} — dùng nó để tra ra đúng các dòng log của request này.
     */
    private String traceId;

    /** Thời điểm trả response, RFC 3339 có offset (vd {@code 2026-08-27T09:50:48+07:00}). */
    private OffsetDateTime timestamp;

    /** Thời gian xử lý phía server, tính bằng mili giây. */
    private Long duration;

    /** Đường dẫn đã gọi, kèm query string nếu có. */
    private String path;
}
