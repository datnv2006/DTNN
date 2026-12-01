package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Kết quả Nhập từ file: dòng lỗi không chặn cả file, file kết quả (base64) có cột Ghi chú lỗi. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MinistryExportImportResultDto {
    /** Tên file tải về cho file kết quả: {@code bn-xuat-hang_ket-qua-nhap.xlsx}. */
    public static final String RESULT_FILE_NAME = "bn-xuat-hang_ket-qua-nhap.xlsx";

    private int total;
    private int success;
    private int failed;
    /** Tên file kết quả theo hợp đồng chung hai màn (= {@link #resultFileName}). */
    private String fileName;
    private String resultFileName;
    /** .xlsx dạng base64; null khi mọi dòng đều nhập được. */
    private String resultFileBase64;
}
