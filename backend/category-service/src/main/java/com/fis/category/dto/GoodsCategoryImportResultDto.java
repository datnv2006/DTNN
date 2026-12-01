package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * DTO trả về kết quả import danh mục loại hàng hóa (partial success + file log theo STT 45).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoodsCategoryImportResultDto {

    private int totalRows;
    private int successCount;
    private int errorCount;
    private String fileContent; // Chuỗi Base64 của file Excel log kết quả
    private String fileName;    // Tên file log

    @Builder.Default
    private List<String> errorDetails = new ArrayList<>();

    @Builder.Default
    private List<GoodsCategoryDto> successList = new ArrayList<>();
}