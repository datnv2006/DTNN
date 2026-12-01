package com.fis.configengine.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cấu hình "config-field" của một loại chứng từ mà backend cần — kiểm tra dữ liệu, gửi duyệt, sinh
 * văn bản — gom qua {@code DocTypeConfigService} từ các bảng do category-service sở hữu CRUD (đọc thẳng
 * JPA, chung schema Oracle). Chỉ chứa dòng cấu hình đang bật.
 */
@Data
@NoArgsConstructor
public class DocTypeConfigDto {

    private String code;

    /** Tên loại chứng từ ({@code DOC_TYPE.NAME}) — dùng trong thông báo cho người dùng thay vì mã. */
    private String name;

    /** Nhóm/tab chứng từ ({@code DOC_TYPE.DOC_GROUP}, mã AP_DOMAIN TYPE=DOC_GROUP); null = không thuộc tab nào. */
    private String docGroup;

    /** 1 = chứng từ phải qua duyệt. */
    private Integer requireApproval;

    /** DOC_TYPE.EXT_SIGN_ENDPOINT: có giá trị = Gửi duyệt gửi thẳng sang hệ thống thứ 3 ký (QLVB). */
    private String extSignEndpoint;

    /** Tác động kho: NONE | IN | OUT | TRANSFER | ADJUST ({@code DOC_TYPE.STOCK_EFFECT}). */
    private String stockEffect;

    /** Đường dẫn tệp mẫu trên MinIO. */
    private String templatePath;

    /** DOCX | JASPER. */
    private String templateEngine;

    /** PDF | DOCX. */
    private String outputFormat;

    /** Trường vùng đầu form. */
    private List<DocTypeFieldConfigDto> fields;

    /** Lưới chi tiết — mỗi lưới tự mang cột (cols) của nó. */
    private List<DocTypeGridConfigDto> grids;

    private List<DocFieldRuleConfigDto> rules;

    /** Ánh xạ placeholder ↔ trường của mẫu in. */
    private List<DocTemplateFieldConfigDto> templateFields;

    /** {@code FIELD_KEY} → {@code DATA_TYPE} (tra {@code DOC_FIELD_KEY}), phủ cả field đầu form lẫn cột lưới. */
    private Map<String, String> dataTypeByFieldKey;

    /**
     * {@code FIELD_KEY} → nhãn người dùng thấy trên form ({@code DOC_TYPE_FIELD.LABEL}, rỗng thì
     * {@code DOC_FIELD_KEY.LABEL_VI}), phủ cả field đầu form lẫn cột lưới.
     */
    private Map<String, String> labelByFieldKey;

    /** {@code GRID_KEY} → tên lưới người dùng thấy ({@code DOC_TYPE_GRID.NAME}). */
    private Map<String, String> gridNameByKey;

    /** Tên loại chứng từ để hiển thị; chưa đặt tên thì đành dùng mã. */
    public String displayName() {
        return name != null && !name.isBlank() ? name : code;
    }

    /**
     * Nhãn của trường để hiển thị; không có nhãn thì đành dùng mã trường. Nhãn cột lưới có thể chứa biến
     * {@code {FIELD_KEY}} / {@code {FIELD_KEY:lower|chữ dự phòng}} do FE thay theo ô đầu form; BE không có giá trị form
     * lúc báo lỗi nên dùng chữ dự phòng (không có thì bỏ cụm biến) để thông báo không lộ ra dấu ngoặc nhọn.
     */
    public String fieldLabel(String fieldKey) {
        String label = labelByFieldKey == null ? null : labelByFieldKey.get(fieldKey);
        if (label == null || label.isBlank()) {
            return fieldKey;
        }
        if (label.indexOf('{') < 0) {
            return label;
        }
        String shown = LABEL_VARIABLE.matcher(label)
                .replaceAll(m -> Matcher.quoteReplacement(m.group(1) == null ? "" : m.group(1).trim()))
                .replaceAll("\\s{2,}", " ").trim();
        return shown.isEmpty() ? fieldKey : shown;
    }

    /** Biến trong nhãn: nhóm 1 = chữ dự phòng (nếu có). */
    private static final Pattern LABEL_VARIABLE = Pattern.compile("\\{\\w+(?::lower)?(?:\\|([^}]*))?}");

    /**
     * Tên lưới để hiển thị; không có tên thì đành dùng mã lưới. Tên có thể chứa biến {@code {FIELD_KEY}} do FE thay bằng
     * nhãn ô cùng tên trên form (vd "Đại diện {ORG_UNIT_ID}"); BE không có giá trị form lúc báo lỗi nên bỏ cụm biến để
     * thông báo không lộ ra "{ORG_UNIT_ID}".
     */
    public String gridName(String gridKey) {
        String gridName = gridNameByKey == null ? null : gridNameByKey.get(gridKey);
        if (gridName == null || gridName.isBlank()) {
            return gridKey;
        }
        String shown = gridName.replaceAll("\\{[^}]*}", "").replaceAll("\\s{2,}", " ").trim();
        shown = stripTrailingSeparators(shown);
        return shown.isEmpty() ? gridKey : shown;
    }

    /** Bỏ khoảng trắng và dấu {@code - — – :} ở cuối chuỗi, rồi trim (thay regex {@code [\s\-—–:]+$} để tránh backtracking). */
    private static String stripTrailingSeparators(String text) {
        int end = text.length();
        while (end > 0 && (Character.isWhitespace(text.charAt(end - 1)) || "-—–:".indexOf(text.charAt(end - 1)) >= 0)) {
            end--;
        }
        return text.substring(0, end).trim();
    }
}
