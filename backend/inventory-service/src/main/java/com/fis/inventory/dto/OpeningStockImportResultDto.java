package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Kết quả "Nhập từ file" của màn Tồn kho ban đầu Bộ/Ngành.
 *
 * <p>Dòng lỗi KHÔNG chặn cả file: dòng hợp lệ vẫn được nhập. Có dòng lỗi thì kèm file "kết quả nhập" (file gốc + cột
 * Ghi chú lỗi) dạng base64 để FE tự tải về.</p>
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class OpeningStockImportResultDto {

    /** Tổng số dòng dữ liệu trong file. */
    private int total;

    /** Số dòng đã nhập. */
    private int imported;

    /** Số dòng lỗi không được nhập. */
    private int skipped;

    /** Lỗi từng dòng ("Dòng 5: ..."). */
    private List<String> errors;

    /** Thông báo hiển thị cho người dùng. */
    private String message;

    /** Tên file "kết quả nhập" — null khi không có dòng lỗi. */
    private String resultFileName;

    /** Nội dung file "kết quả nhập" (base64) — null khi không có dòng lỗi. */
    private String resultFileBase64;
}
