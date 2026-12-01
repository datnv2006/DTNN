package com.fis.category.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một chỗ đang trỏ vào điểm kết nối (cột "Dùng ở" của màn Điểm kết nối).
 *
 * <p>Thứ tự tham số của constructor được dùng trong câu JPQL {@code select new ...} của
 * {@code EndpointUsageRepository} — đổi thứ tự field là vỡ query, và vỡ lúc CHẠY chứ không phải
 * lúc biên dịch.
 *
 * @author system
 * @since 2026-09-23
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class EndpointUsageRes {

    /** FIELD_KEY · DOC_TYPE_FIELD · DOC_TYPE_GRID · DOC_TYPE_LOOKUP. */
    private String usageType;

    /** Mã của chỗ đang dùng: khóa trường, hoặc mã loại chứng từ. */
    private String refCode;

    /** Tên đọc được của chỗ đó, để hiện cho người dùng. */
    private String refName;
}
