package com.fis.category.enums;

import com.fis.core.helper.MessageHelper;

public enum StandardType {
    TCVN("TCVN"),
    QCVN("QCVN"),
    Luat("Luật"),
    NghiDinh("Nghị định"),
    ThongTu("Thông tư"),
    QuyetDinh("Quyết định"),
    Khac("Khác");

    private final String label;

    StandardType(String label){
        this.label = label;
    }

    public String getLabel(){
        return this.label;
    }

    public static String getMessage(MessageHelper messageHelper, String key, Object... args){
        if (messageHelper == null) {
            return key;
        }
        String msg = messageHelper.getMessage(key, args);
        return msg != null ? msg : key;
    }

    /**
     * Parse enum từ string. Ném exception nếu giá trị không hợp lệ.
     * Hỗ trợ cả mã chuẩn nghiệp vụ (Luat, NghiDinh, ThongTu, QuyetDinh, Khac)
     * hoặc nhãn tiếng Việt tương ứng (không phân biệt hoa thường).
     * 
     * @param text Giá trị string cần parse
     * @param messageHelper Helper để lấy message i18n
     * @return StandardType enum tương ứng
     * @throws IllegalArgumentException nếu text null/blank hoặc không match enum nào
     */
    public static StandardType fromString(String text, MessageHelper messageHelper){
        if(text == null || text.trim().isEmpty()){
            throw new IllegalArgumentException(getMessage(messageHelper, "regulationType.validation.standardType.required"));
        }

        String normalized = text.trim();
        for(StandardType standardType : StandardType.values()){
            if(standardType.name().equalsIgnoreCase(normalized)
                    || standardType.getLabel().equalsIgnoreCase(normalized)){

                return standardType;
            }
        }

        String errorMsg = null;
        if (messageHelper != null) {
            errorMsg = messageHelper.getMessage("regulationType.validation.standardType.invalid", text);
        }
        if (errorMsg == null) {
            errorMsg = "Mã loại tài liệu \"" + text + "\" không có trong sheet DM Loại tài liệu";
        }
        throw new IllegalArgumentException(errorMsg);
    }
}
