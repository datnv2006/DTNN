package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Một trường vùng đầu form (tab "Trường trên form"). Luôn {@code GRID_KEY = NULL} ở tầng DB —
 * cột của lưới khai riêng trong {@link DocTypeGridDto#getCols()}, không lặp lại ở đây.
 *
 * @author system
 * @since 2026-09-22
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocTypeFieldDto {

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
    /** null = giữ cờ đang lưu (FE chưa có ô này). */
    private Integer clearOnClone;
    private String visibleWhen;
    private String readonlyWhen;
    /** Cột lưới: FIELD_KEY ô đầu form cấp giá trị cho dòng đầu của lưới. */
    private String leadRowFrom;
    private String defaultExpr;
    /** Vai liên kết riêng loại chứng từ (rỗng = theo DOC_FIELD_KEY, {@code NONE} = không liên kết, hoặc CODE AP_DOMAIN LINK_TYPE). */
    private String linkType;
    private Integer status;

    private List<DocTypeFieldParamDto> params;

    /**
     * Đọc kèm từ DOC_FIELD_KEY để FE không phải gọi thêm API — set tay ở service, KHÔNG lưu
     * DB ở bảng này, bỏ qua khi ghi.
     */
    private String dataType;

    /** Giá trị của trường khi mở xem/sửa bản ghi (nếu truyền id hoặc key). */
    private Object value;
}
