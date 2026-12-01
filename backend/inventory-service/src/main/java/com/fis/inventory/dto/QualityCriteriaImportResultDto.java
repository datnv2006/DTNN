package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Kết quả nhập bộ chỉ tiêu từ file Excel.
 *
 * <p>Trả về cả phần BỎ QUA kèm lý do từng dòng thay vì chỉ đếm: người nhập cần biết dòng nào hỏng
 * để sửa đúng dòng đó, chứ "nhập 8/10" không nói được gì.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class QualityCriteriaImportResultDto {

    /** Số dòng đã ghi (thêm mới hoặc cập nhật theo mã bộ chỉ tiêu). */
    private int imported;

    /** Số dòng bị bỏ qua vì thiếu/sai dữ liệu. */
    private int skipped;

    /** Lý do bỏ qua, kèm số dòng trong file. */
    private List<String> errors;
}
