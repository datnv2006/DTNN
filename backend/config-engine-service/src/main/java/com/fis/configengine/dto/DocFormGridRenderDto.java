package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * DTO mô tả lưới chi tiết trên form động (hàng hóa, vật tư...) kèm danh sách cột.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocFormGridRenderDto {
    private String gridKey;
    private String name;
    /** Vị trí khối chứa lưới trên form = SORT_ORDER của khối đó (cùng thang với {@code sections[].sortOrder}). */
    private Integer sortOrder;
    /** Điều kiện hiện lưới = VISIBLE_WHEN của khối chứa nó; rỗng = luôn hiện. */
    private String visibleWhen;
    /** Khối chứa lưới ({@code sections[].sectionCode}); một khối trộn trường + nhiều lưới. NULL = cuối form. */
    private String sectionCode;
    /** Vị trí trong khối = số trường của khối đứng trước lưới (0 = đầu khối); NULL = cuối khối. */
    private Integer orderInSection;
    /** FIELD_KEY một cột: mỗi giá trị vẽ thành 1 bảng con, cột đó ẩn khỏi bảng. */
    private String groupByField;
    /** Khác NULL = vẽ dòng đầu (vd dòng I của BBDC) trước các dòng; giá trị = chữ ở ô STT. Ô lấy theo {@code cols[].leadRowFrom}. */
    private String leadRowLabel;
    /** Khác NULL (cùng groupByField) = mỗi bảng con là thẻ gập/mở, huy hiệu "<nhãn>: đã nhập/tổng". */
    private String groupBadgeLabel;
    private Integer allowAddRow;
    private Integer allowDelRow;
    private Integer minRows;
    private Integer maxRows;
    private Integer hasTotalRow;
    /** 1 = cho nhập dòng từ Excel ({@code POST /business-minutes/grid-import}). */
    private Integer allowImportXls;
    private Integer status;
    /** Nguồn sinh dòng: {@code SQL} = lưới có nguồn (gọi {@code POST /grid-rows}); trống = nhập tay. */
    private String sourceKind;
    /** FIELD_KEY các ô cha của nguồn lưới — đổi giá trị ô nào thì sinh lại dòng; rỗng = sinh một lần lúc Thêm mới. */
    private List<String> sourceParams;
    private List<DocFormFieldRenderDto> cols;
    /** Dữ liệu các dòng đã lưu (nếu xem/sửa bản ghi cũ) */
    private List<Map<String, String>> rows;
}
