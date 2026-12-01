package com.fis.datapermission.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Một node trong cây điều kiện (định dạng gần react-querybuilder).
 * Một node là MỘT trong hai:
 * <ul>
 *   <li><b>Rule (lá):</b> có {@code field} + {@code operator} (+ {@code value}/{@code valueSource}).</li>
 *   <li><b>Group (nhóm):</b> có {@code combinator} (and/or) + danh sách {@code rules} con.</li>
 * </ul>
 * Bỏ qua các field kỹ thuật của react-querybuilder (id, path...) khi deserialize.
 *
 * @author system
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class RuleNode {

    // ----- Khi là RULE (lá) -----
    /** Tên field (khớp metadata field config), ví dụ PROJECT_ID, STATUS. */
    private String field;
    /** Toán tử: =, !=, <, <=, >, >=, contains, beginsWith, in, notIn, between, intree-... */
    private String operator;
    /** Giá trị so sánh (chuỗi/số/mảng/CSV tùy operator). */
    private Object value;
    /** Nguồn giá trị: "value" (mặc định) hoặc "field". */
    private String valueSource;
    /**
     * Kiểu giá trị do category-service gắn lúc lưu rule (biết kiểu cột từ USER_TAB_COLUMNS).
     * {@code "date"}: value là ngày yyyy-MM-dd, compiler sinh literal {@code DATE '...'} và so theo cả ngày.
     */
    private String valueType;

    // ----- Khi là GROUP (nhóm) -----
    /** Combinator nhóm con: "and" | "or". */
    private String combinator;
    /** Danh sách node con (khi là group). */
    private List<RuleNode> rules;

    /** True nếu node là nhóm (có combinator + rules). */
    public boolean isGroup() {
        return combinator != null && rules != null;
    }
}
