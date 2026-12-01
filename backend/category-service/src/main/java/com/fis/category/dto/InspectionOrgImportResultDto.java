package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Kết quả import Tổ chức đánh giá sự phù hợp từ Excel (partial success + file log theo từng dòng).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InspectionOrgImportResultDto {

    private int totalRows;
    private int successCount;
    private int errorCount;
    /** File Excel log (Base64): file gốc + 2 cột Trạng thái / Chi tiết lỗi. */
    private String fileContent;
    private String fileName;

    @Builder.Default
    private List<String> errorDetails = new ArrayList<>();

    @Builder.Default
    private List<InspectionOrgDto> successList = new ArrayList<>();
}
