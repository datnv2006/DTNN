package com.business.common.enums;

import lombok.Getter;

/**
 * Loại quyết định đồng bộ từ hệ thống nguồn — khớp CHECK constraint
 * {@code CK_SYNC_DECISION_2} trên cột {@code DECISION_TYPE} của bảng {@code SYNC_DECISION}.
 *
 * <p>Phân loại theo nguồn dữ liệu (xem comment bảng):
 * <ul>
 *   <li>{@link #XUAT_CAP}, {@link #XUAT_BAN}, {@link #NHAP_DAU_THAU} — từ Quản lý kế hoạch
 *       (có dòng giao kho ở {@code SYNC_DECISION_DETAIL}).</li>
 *   <li>{@link #KHAC} — từ Quản lý văn bản (không có dòng).</li>
 * </ul>
 * </p>
 *
 * @author system
 */
@Getter
public enum DecisionType {

    /** Xuất cấp — từ Quản lý kế hoạch. */
    XUAT_CAP("XUAT_CAP", "Xuất cấp"),

    /** Xuất bán — từ Quản lý kế hoạch. */
    XUAT_BAN("XUAT_BAN", "Xuất bán"),

    /** Nhập hàng đấu thầu — từ Quản lý kế hoạch. */
    NHAP_DAU_THAU("NHAP_DAU_THAU", "Nhập đấu thầu"),

    /** Quyết định khác (văn bản) — từ Quản lý văn bản, không có dòng giao kho. */
    KHAC("KHAC", "Khác");

    private final String code;
    private final String description;

    DecisionType(String code, String description) {
        this.code = code;
        this.description = description;
    }

    /** Tra enum từ giá trị DB — không khớp ném {@link IllegalArgumentException}. */
    public static DecisionType fromCode(String code) {
        for (DecisionType type : DecisionType.values()) {
            if (type.code.equals(code)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown decision type: " + code);
    }
}