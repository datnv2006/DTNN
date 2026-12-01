package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO mô tả 1 trường thuộc tính trên form động trả về cho FE.
 * Kèm trường `value` nếu client truyền id/key của bản ghi.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocFormFieldRenderDto {
    private Long docTypeFieldId;
    private String fieldKey;
    private String sectionCode;
    private Integer sortOrder;
    private Integer colSpan;
    private String label;
    private String placeholder;
    private String widget;
    private String sourceKind;
    private String sourceRef;
    private String dependsOn;
    private Integer clearOnParentChange;
    private String visibleWhen;
    private String readonlyWhen;
    /** Cột lưới có dòng đầu: FIELD_KEY ô đầu form cấp giá trị cho cột này ở dòng đầu. */
    private String leadRowFrom;
    private String defaultExpr;
    private Integer status;
    private String dataType;
    /** Vai liên kết của trường (DOC_FIELD_KEY.LINK_TYPE, vd DECISION) — FE dùng để điền sẵn số chứng từ cha. */
    private String linkType;

    /** Cờ bắt buộc nhập suy từ DOC_FIELD_RULE (RULE_KIND = REQUIRED) */
    private Boolean isRequired;

    /** Giá trị điền sẵn khi mở xem/sửa bản ghi (hoặc null nếu tạo mới). */
    private Object value;
}
