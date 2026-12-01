package com.fis.configengine.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Dòng ánh xạ placeholder ↔ trường của mẫu in đang bật ({@code DOC_TEMPLATE_FIELD}, {@code STATUS<>0}),
 * thứ tự theo {@code SORT_ORDER}.
 */
@Data
@NoArgsConstructor
public class DocTemplateFieldConfigDto {

    /** Chuỗi {@code ${KEY}} literal trong file .docx. */
    private String placeholder;

    /** HEADER|ATTR|GRID_ATTR|SIGNATURE|SYSTEM. */
    private String sourceKind;

    /** DOC_FIELD_KEY.FIELD_KEY (ATTR) hoặc tên cột (HEADER). */
    private String fieldKey;

    /** Khác NULL = placeholder nằm trong vùng lặp của lưới này. */
    private String gridKey;

    private String formatPattern;

    /**
     * UPPER|LOWER|NUMBER_TO_WORDS|DATE_VI|ROW_INDEX|OPTION_LABEL|MARK:x|JOIN:sep; ghép bằng "+" (vd OPTION_LABEL+UPPER).
     * JOIN:sep (dòng có GRID_KEY) gom mọi dòng lưới vào một placeholder đầu văn bản — xem AppConstants.TemplateFieldTransform#JOIN.
     */
    private String transform;

    private String defaultText;
}
