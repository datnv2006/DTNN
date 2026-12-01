package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * DTO trả về kết quả import danh mục thuộc tính hàng hóa (partial success + file log).
 *
 * @author system
 * @since 2026-09-08
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoodsAttributeImportResultDto {

    private int totalRows;
    private int successCount;
    private int errorCount;
    private String fileContent; // Chuỗi Base64 của file Excel log kết quả
    private String fileName;    // Tên file log (VD: log_import_thuoc_tinh_VTTB_20260908.xlsx)

    @Builder.Default
    private List<String> errorDetails = new ArrayList<>();

    @Builder.Default
    private List<GoodsAttributeDto> successList = new ArrayList<>();
}
