package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Một lưới trong form (tab "Lưới trong form"). {@code cols} chỉ mang danh sách FIELD_KEY —
 * khớp đúng hình dạng draft của FE ({@code grid.cols: string[]}); mỗi khoá được lưu đầy đủ ở
 * tầng {@code DOC_TYPE_FIELD} (widget/label suy mặc định) khi ghi, service không đòi FE gửi
 * thêm thông tin cột nào khác ngoài khoá.
 *
 * @author system
 * @since 2026-09-22
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocTypeGridDto {

    private Long docTypeGridId;
    private String gridKey;
    private String name;
    /** Khối chứa lưới (DOC_TYPE_SECTION.SECTION_CODE); một khối trộn trường + nhiều lưới. NULL = cuối form. */
    private String sectionCode;
    /** Vị trí trong khối = số trường của khối đứng trước lưới (0 = đầu khối); NULL = cuối khối. */
    private Integer sortOrder;
    /** FIELD_KEY một cột của lưới: mỗi giá trị vẽ thành 1 bảng con. */
    private String groupByField;
    /** Điều kiện hiện riêng của lưới (cùng cú pháp VISIBLE_WHEN của khối); rỗng = luôn hiện. */
    private String visibleWhen;
    /** Khác NULL = dòng đầu của lưới (vd dòng I), giá trị = chữ ở ô STT. */
    private String leadRowLabel;
    /** Khác NULL (cùng groupByField) = bảng con là thẻ gập/mở có huy hiệu "<nhãn>: đã nhập/tổng". */
    private String groupBadgeLabel;
    private Integer allowAddRow;
    private Integer allowDelRow;
    private Integer minRows;
    private Integer maxRows;
    private Integer allowImportXls;
    private String sourceKind;
    private String sourceRef;
    private Integer hasTotalRow;
    private Integer status;

    /** Mã các khoá trường làm cột của lưới, theo đúng thứ tự hiển thị. */
    private List<String> cols;

    /**
     * {@code DOC_TYPE_FIELD.LEAD_ROW_FROM} của từng cột (khoá = FIELD_KEY cột, giá trị = khoá ô đầu form cấp giá trị
     * cho dòng đầu). Đọc: chỉ cột có giá trị. Ghi: {@code null} = giữ giá trị đang lưu của cột (client cũ, tệp nhập
     * cấu hình cũ); khác {@code null} = ghi đúng theo map, cột không có trong map ⇒ để trống.
     */
    private Map<String, String> colLeadRowFrom;

    private List<DocTypeGridParamDto> params;
}
