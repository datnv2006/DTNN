package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Kết quả "Nhập từ file" của màn "Quản lý chứng thư".
 *
 * <p>Trả cả phần BỎ QUA kèm lý do từng dòng: người nhập cần biết dòng nào hỏng để sửa đúng dòng đó. Dòng đúng vẫn được
 * lưu (nhập từng dòng, không hủy cả file).</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocRegisterImportResultDto {

    /** Số dòng đã thêm mới. */
    private int imported;

    /** Số dòng bị bỏ qua vì thiếu/sai dữ liệu. */
    private int skipped;

    /** Lý do bỏ qua, mỗi phần tử kèm số dòng trong file ("Dòng 5: ..."). */
    private List<String> errors;
}
