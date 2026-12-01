package com.business.common.enums;

/**
 * @author AI Generated
 * @since 2025-01-09
 */
public enum ContactType {
    REP("REP", "Người đại diện"),
    ATHREP("ATHREP", "Người ủy quyền"),
    INVOICE("INVOICE", "Địa chỉ hóa đơn"),
    PAY("PAY", "Thông tin thanh toán"),
    OTHER("OTHER", "Khác");

    private final String code;
    private final String description;

    ContactType(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public String getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public static ContactType fromCode(String code) {
        for (ContactType type : ContactType.values()) {
            if (type.getCode().equals(code)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown contact type: " + code);
    }
}
