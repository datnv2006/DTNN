package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Tệp mẫu nhập Excel của một lưới ({@code POST /business-minutes/grid-template}). FE dựng nội dung từ cấu hình đang hiện
 * (tiêu đề = tên cột nhập được của lưới, cột của lưới con sinh theo cột lưới này, sheet phụ = các dòng nguồn để điền đúng mã);
 * BE chỉ ghi ra .xlsx sau khi kiểm lưới bật {@code ALLOW_IMPORT_XLS}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocGridTemplateRequestDto {

    private String code;
    private String gridKey;
    /** Sheet đầu là sheet nhập (đúng thứ tự cột); các sheet sau chỉ để tra cứu. */
    private List<Sheet> sheets;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Sheet {
        private String name;
        private List<String> headers;
        private List<List<String>> rows;
    }
}
