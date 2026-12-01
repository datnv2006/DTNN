package com.fis.notify.dto;

import java.time.Instant;

import lombok.Builder;
import lombok.Getter;

/**
 * Một thông báo trong hộp thư, dạng người dùng cuối được thấy.
 *
 * <p><b>Vì sao không trả thẳng {@code NotifySendLog}:</b> document đó là bản ghi VẬN HÀNH, chứa
 * {@code errorMessage} (nguyên văn lỗi FreeMarker), {@code providerResponse} (response thô của
 * gateway), {@code templateId}, {@code orgUnitCode}, {@code requestId}, {@code variables}. Không
 * có lý do gì để người nhận thông báo thấy những thứ đó, và {@code variables} có thể mang dữ liệu
 * nghiệp vụ không nằm trong nội dung đã render.
 *
 * <p>Màn tra cứu QUẢN TRỊ ({@code /notify-send-log/search}) thì vẫn trả document đầy đủ — ở đó
 * chính những field này là thứ người vận hành cần.
 *
 * @since 2026-09-10
 */
@Getter
@Builder
public class InboxItemDto {

    private final String id;

    /** Mã sự kiện — FE dùng để chọn icon / điều hướng. */
    private final String eventCode;

    private final String title;
    private final String body;

    /** HTML hoặc TEXT. Nội dung HTML đã được escape giá trị nội suy lúc render. */
    private final String contentType;

    /** Nối về nghiệp vụ gốc — FE dùng để mở đúng hồ sơ/phiếu. */
    private final String correlationId;
    /** Đường dẫn tương đối mở màn nghiệp vụ khi bấm thông báo; {@code null} = không bấm mở được. */
    private final String link;

    private final Instant createdAt;

    /** {@code null} = chưa đọc. */
    private final Instant readAt;
}
