package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Kết quả Nhập từ file; {@code errorFileBase64} chỉ có khi có dòng lỗi (file "kết quả nhập" .xlsx). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MinistryImportResultDto {
    /** Tên file tải về cho file kết quả: {@code bn-nhap-hang_ket-qua-nhap.xlsx}. */
    public static final String RESULT_FILE_NAME = "bn-nhap-hang_ket-qua-nhap.xlsx";

    private int total;
    private int imported;
    private int failed;
    private String fileName;
    private String errorFileBase64;
}
