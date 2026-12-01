package com.fis.report.dto;

/**
 * Một đơn vị trên sơ đồ tổ chức {@code SYNC_ORG_UNIT} (Cục / Chi cục / Điểm kho / Kho) dùng cho màn Báo cáo
 * chất lượng.
 * Dùng chung cho mọi báo cáo chất lượng, không riêng báo cáo nào.
 *
 * @param id       {@code ORG_UNIT_ID}
 * @param code     mã đơn vị
 * @param name     tên đơn vị
 * @param level    cấp đơn vị, đổi từ {@code ORG_LEVEL}: DEPT (Cục) / BRANCH (Chi cục) / SITE (Điểm kho) /
 *                 BUILDING (Kho)
 * @param parentId đơn vị cha; {@code null} ở nút gốc
 * @param province địa điểm in ở dòng ngày ký của biểu mẫu; trống khi đơn vị chưa nối với cây kho
 */
public record ReportQualityUnitDto(
        Long id,
        String code,
        String name,
        String level,
        Long parentId,
        String province) {

    /**
     * Dựng từ một dòng kết quả native của {@code ReportQualityRepository}, theo đúng thứ tự cột
     * {@code [ORG_UNIT_ID, CODE, NAME, cấp, PARENT_ID, PROVINCE]}.
     */
    public static ReportQualityUnitDto fromRow(Object[] row) {
        return new ReportQualityUnitDto(
                toLong(row[0]),
                toText(row[1]),
                toText(row[2]),
                toText(row[3]),
                toLong(row[4]),
                toText(row[5]));
    }

    /** Oracle trả cột NUMBER về {@code BigDecimal}; {@code null} giữ nguyên là {@code null}. */
    private static Long toLong(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private static String toText(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
