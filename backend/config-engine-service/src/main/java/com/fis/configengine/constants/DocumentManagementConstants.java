package com.fis.configengine.constants;

import java.util.List;

/**
 * Hằng số của danh sách Quản lý văn bản. Văn bản được lập bằng form chứng từ động (Nhập → {@code QDNH}, Xuất →
 * {@code QDXH}), nên danh sách đọc thẳng hai loại chứng từ đó; mỗi loại đặt số văn bản, cấp, văn bản căn cứ ở một khoá
 * {@code DOC_ATTR} khác nhau (xem {@code DocumentManagementMapper}).
 */
public final class DocumentManagementConstants {

    private DocumentManagementConstants() {
    }

    /** Quyết định/công văn nhập hàng. */
    public static final String DOC_TYPE_NHAP = "QDNH";
    /** Quyết định xuất hàng. */
    public static final String DOC_TYPE_XUAT = "QDXH";
    public static final List<String> DOC_TYPE_CODES = List.of(DOC_TYPE_NHAP, DOC_TYPE_XUAT);

    /**
     * Danh mục Phân loại (Quyết định · Tờ trình · Công văn) theo chiều, ở {@code AP_DOMAIN}: CODE = mã phân loại, VALUE = mã
     * chứng từ dựng form. Danh sách đọc thêm mọi mã chứng từ khai ở đây — thêm phân loại mới không phải sửa code.
     */
    public static final List<String> PHAN_LOAI_DOMAIN_TYPES = List.of("VB_PHAN_LOAI_NHAP", "VB_PHAN_LOAI_XUAT");
    /** Khoá {@code DOC_ATTR} lưu mã Phân loại (ô ẩn của form, chọn ở thanh trên màn Quản lý văn bản). */
    public static final String ATTR_PHAN_LOAI = "PHAN_LOAI";
    /** Bản ghi lập trước khi có Phân loại (chưa có attr) coi là Quyết định. */
    public static final String PHAN_LOAI_DEFAULT = "QD";

    /** Chiều ở FE ↔ {@link AppConstants.Direction}. */
    public static final String NHAP = "nhap";
    public static final String XUAT = "xuat";

    public static String directionOf(String nhapXuat) {
        if (NHAP.equals(nhapXuat)) {
            return AppConstants.Direction.IMPORT;
        }
        return XUAT.equals(nhapXuat) ? AppConstants.Direction.EXPORT : null;
    }

    public static String nhapXuatOf(String direction) {
        return AppConstants.Direction.EXPORT.equals(direction) ? XUAT : NHAP;
    }

    /** Nguồn bản ghi ở FE: văn bản lập tại hệ này (bản đồng bộ từ Quản lý kế hoạch chưa làm). */
    public static final String SOURCE_SOAN_THAO = "soan-thao";

    /** Khoá {@code DOC_ATTR} dùng chung cho cả hai loại. */
    public static final String ATTR_DOC_DATE = "DOC_DATE";
    public static final String ATTR_ISSUING_ORG = "ISSUING_ORG_NAME";
    public static final String ATTR_ISSUER_LEVEL = "ISSUER_LEVEL";
    public static final String ATTR_DECISION_NO = "DECISION_NO";
    public static final String ATTR_ABSTRACT = "ABSTRACT";

    /** Chỉ {@code QDNH}: Loại văn bản; văn bản căn cứ = số / cấp / ngày của quyết định cấp trên đã chọn. */
    public static final String ATTR_DECISION_KIND = "DECISION_KIND";
    public static final String ATTR_PARENT_LEVEL = "PARENT_DECISION_LEVEL";
    public static final String ATTR_PARENT_DATE = "DECISION_SIGN_DATE";

    /** Chỉ {@code QDXH}: số quyết định căn cứ thực hiện. */
    public static final String ATTR_XUAT_PARENT_NO = "PARENT_DECISION_NO";
    public static final String ATTR_XUAT_PARENT_LEVEL = "PARENT_ISSUER_LEVEL";
    public static final String ATTR_XUAT_PARENT_DATE = "PARENT_DECISION_DATE";
}
