package com.business.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Locale;
import java.util.Set;

/**
 * Khoá NGỮ CẢNH của chứng từ động: giá trị runtime tự cấp khi mở form / lấy danh sách chọn, không cần khai thành
 * trường trên chứng từ (FE {@code dynamic-document-workspace#currentValues}, BE {@code DocAutoFieldVerifier#context}).
 *
 * <p>Nguồn DUY NHẤT phía BE cho cả runtime (config-engine) lẫn bộ kiểm cấu hình (category-service
 * {@code DocTypeConfigValidator}): cấu hình được trỏ {@code DEPENDS_ON} / {@code FROM_FIELD_KEY} vào các khoá này.
 * Thêm khoá ngữ cảnh mới ⇒ thêm ở đây (và ở {@code currentValues} của FE).</p>
 *
 * <p>{@code GOODS_CLASS}: từ 26/10 runtime không còn suy theo mã loại hàng — chỉ có giá trị khi form có ô này.</p>
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DocContextKeys {

    public static final String PROCESS_INSTANCE_ID = "PROCESS_INSTANCE_ID";
    public static final String METHOD = "METHOD";
    public static final String GOODS_CLASS = "GOODS_CLASS";
    public static final String CATEGORY_CODE = "CATEGORY_CODE";
    public static final String CATEGORY_CODES = "CATEGORY_CODES";
    public static final String MENU_CODE = "MENU_CODE";
    public static final String FORM_MODE = "FORM_MODE";
    public static final String ENTRY_SOURCE = "ENTRY_SOURCE";
    public static final String DIRECTION = "DIRECTION";

    public static final Set<String> ALL = Set.of(
            PROCESS_INSTANCE_ID, METHOD, GOODS_CLASS, CATEGORY_CODE, CATEGORY_CODES, MENU_CODE, FORM_MODE, ENTRY_SOURCE, DIRECTION);

    /** Khoá (bỏ khoảng trắng, không phân biệt hoa/thường) có phải khoá ngữ cảnh không. */
    public static boolean contains(String key) {
        return key != null && ALL.contains(key.trim().toUpperCase(Locale.ROOT));
    }
}
