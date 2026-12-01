package com.fis.audit.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response diff một cột (giá trị cũ -&gt; mới) cho modal chi tiết S11.
 * Dựng từ {@link com.fis.audit.document.ColumnLog}.
 *
 * <p>Theo Rule 4: INSERT -&gt; oldValue = null; DELETE -&gt; newValue = null; FE hiển thị '—' khi null.</p>
 *
 * @author system
 * @since 2026-07-01
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ColumnDiffRes {

    // Tên cột thay đổi
    private String columnName;

    // Giá trị cũ (null khi INSERT)
    private String oldValue;

    // Giá trị mới (null khi DELETE)
    private String newValue;
}
