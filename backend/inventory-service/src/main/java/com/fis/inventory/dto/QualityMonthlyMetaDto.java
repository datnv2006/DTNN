package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Khai báo của màn "Import báo cáo chất lượng theo tháng" mà FE cần để vẽ bảng, popup Sửa/Xem và popup nhập file: mọi
 * mẫu (cột, tiêu đề nhiều tầng) + danh sách mã Kết luận. Nhãn đã thay biến Danh mục dùng chung (PADDY_SPEC, UNIT…).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QualityMonthlyMetaDto {

    private List<TemplateInfo> templates;
    /** Mã 0/1 theo Danh mục dùng chung CONC_OF_IND — nguồn ô mã cảm quan và Kết luận. */
    private List<CodeOption> conclusions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TemplateInfo {
        private String code;
        private String name;
        private String sheetName;
        private String templateFileName;
        /** Dòng "ĐVT: tấn" phía trên bảng. */
        private String unitLabel;
        private List<String> goodsNames;
        /** Cột file nhập theo thứ tự cột (gồm Mã Kho / Mã ngăn-lô). */
        private List<InputInfo> inputs;
        /** Tiêu đề bảng nhiều tầng — KHÔNG gồm cột TT và cột Thao tác (FE tự thêm). */
        private List<List<HeaderCellInfo>> tableHeader;
        /** Cột lá của bảng theo thứ tự hiển thị. */
        private List<ColumnInfo> tableColumns;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InputInfo {
        private String code;
        private String label;
        /** WAREHOUSE_CODE | LOT_CODE | NUMBER | TEXT | DATE | CODE. */
        private String type;
        private boolean required;
        private int maxLength;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HeaderCellInfo {
        private String label;
        private int colSpan;
        private int rowSpan;
        /** Chỉ có ở ô LÁ. */
        private String columnKey;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ColumnInfo {
        private String key;
        /** TEXT | NUMBER | DATE | CENTER. */
        private String kind;
        /** Số chữ số thập phân cố định; null = bỏ số 0 thừa. */
        private Integer decimals;
        /** Tô cảnh báo khi giá trị khác 0 (cột Không an toàn). */
        private boolean warning;
        /** Khoá ô hiện thành dòng chữ nhỏ dưới giá trị (mã ngăn/lô). */
        private String secondaryKey;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CodeOption {
        private String code;
        private String name;
    }
}
