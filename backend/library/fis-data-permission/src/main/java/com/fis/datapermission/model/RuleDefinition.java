package com.fis.datapermission.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Định nghĩa rule phân quyền dữ liệu (row-level) — nhóm gốc của cây điều kiện.
 * Đây là POJO ánh xạ chuỗi JSON lưu ở cột RULE_JSON (định dạng react-querybuilder,
 * đã strip id/path — "RuleJsonNoIdentifiers").
 *
 * <p>Ví dụ:
 * <pre>
 * { "combinator": "and", "rules": [
 *     { "field": "STATUS", "operator": "=", "value": "ACTIVE" },
 *     { "field": "PROJECT_ID", "operator": "intree-org-unit", "value": "..." }
 * ] }
 * </pre>
 *
 * @author system
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class RuleDefinition {

    /** Combinator gốc: "and" | "or". */
    private String combinator;

    /** Danh sách điều kiện/nhóm con. */
    private List<RuleNode> rules;

    /**
     * Phạm vi đặc biệt: "optional" = rule rỗng nhưng cho phép thấy tất cả (compile -> true).
     * Bỏ trống = áp bình thường theo rules.
     */
    private String dataPermissionScope;

    /** Rỗng khi không có điều kiện nào (và không phải scope optional). */
    public boolean isEmpty() {
        return (rules == null || rules.isEmpty()) && dataPermissionScope == null;
    }
}
