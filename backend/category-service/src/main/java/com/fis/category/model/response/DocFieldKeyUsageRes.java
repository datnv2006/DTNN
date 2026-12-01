package com.fis.category.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Một dòng của popup "Dùng ở" (mục VI của đặc tả từ điển trường) — một loại chứng từ đang dùng
 * khoá trường đang xem, kèm vị trí sử dụng (đầu form / lưới nào).
 *
 * @author system
 * @since 2026-09-22
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class DocFieldKeyUsageRes {

    private Long docTypeId;
    private String docTypeCode;
    private String docTypeName;

    /** true = khoá được khai ở vùng đầu form của chứng từ này. */
    private boolean inHeader;

    /** Mã các lưới (GRID_KEY) của chứng từ này có cột dùng khoá này; rỗng nếu không ở lưới nào. */
    private List<String> gridKeys;
}
