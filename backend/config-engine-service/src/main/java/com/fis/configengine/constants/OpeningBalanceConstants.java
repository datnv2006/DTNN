package com.fis.configengine.constants;

/**
 * Màn Số dư khởi tạo (Hệ thống › Số dư khởi tạo, md {@code nhap-hang/luu-kho/so-du-khoi-tao.md}).
 *
 * <p>Tham số hệ thống nằm ở {@code AP_DOMAIN} cùng khuôn {@code MINISTRY_PARAM} của Bộ/Ngành: một {@code TYPE}, mỗi tham
 * số một {@code CODE}, giá trị ở {@code VALUE}. Mốc khởi tạo CHUNG toàn hệ thống (BA vòng 9 Q17) và trạng thái chốt
 * (vòng 9 Q18: chốt là khóa hẳn) đều là tham số ở đây; loại hàng phải nhập tích lượng m² cũng cấu hình ở đây.</p>
 */
public final class OpeningBalanceConstants {

    private OpeningBalanceConstants() {
    }

    public static final String PARAM_TYPE = "OPENING_BALANCE_PARAM";
    /** Ngày khởi tạo hệ thống, {@code yyyy-MM-dd}. */
    public static final String CODE_OPENING_DATE = "OPENING_DATE";
    /** {@code 1} = đã chốt; người/lúc chốt = {@code UPDATED_BY}/{@code UPDATED_AT} của dòng này. */
    public static final String CODE_LOCKED = "LOCKED";
    /** Mã {@code GOODS_CATEGORY.CATEGORY_CODE} (cách nhau dấu phẩy) phải nhập Tích lượng kho sử dụng (m²) — vật tư. */
    public static final String CODE_AREA_CATEGORY_CODES = "AREA_CATEGORY_CODES";
    /**
     * Ô nguồn tính Tích lượng kho còn lại (m²) dùng chung với chứng từ nhập, dạng {@code <mã chứng từ>.<khoá trường>} (vd
     * {@code PNK.WH_REMAINING_CAPACITY}) — số dư khởi tạo chặn vượt m² bằng đúng câu nguồn đó (BA vòng 10 Q2).
     */
    public static final String CODE_AREA_REMAINING_SOURCE = "AREA_REMAINING_SOURCE";
    public static final String LOCKED_VALUE = "1";

    /** Cấp kho ({@code WAREHOUSE.WH_LEVEL}) nằm trên cascade Điểm kho → Nhà kho → Ngăn → Lô. */
    public static final String LEVEL_SITE = "SITE";
    public static final String LEVEL_BUILDING = "BUILDING";
    public static final String LEVEL_COMPARTMENT = "COMPARTMENT";
    public static final String LEVEL_LOT = "LOT";
}
