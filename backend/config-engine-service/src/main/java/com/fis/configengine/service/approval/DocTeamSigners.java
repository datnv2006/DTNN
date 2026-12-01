package com.fis.configengine.service.approval;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Người ký GIAO ĐÍCH DANH theo lưới thành viên của chính chứng từ — {@code ApprovalTarget.assignedSigners}. Dùng cho
 * Biên bản kiểm kê: Tổ trưởng / Thư ký ký là người chọn ở lưới <i>Tổ kiểm kê</i> (chi-cuc-bb-kk.md), không phải người giữ
 * vai ký ở kho. Khác {@link DocChosenSigners}: người được giao không cần giữ vai ở đơn vị của bước; việc người đó thuộc
 * Chi cục do luật {@code SOURCE_MEMBER} của cột người (nguồn SQL user Chi cục) kiểm lúc lưu và lúc gửi duyệt.
 *
 * <p>Cấu hình: luật {@value #RULE_KIND} trên cột VAI TRÒ của lưới, {@code RULE_PARAM} =
 * {@code {"person":"MEMBER_NAME","roles":{"Tổ trưởng":"TEAM_LEAD","Thư ký":"TEAM_MEMBER"}}} — giá trị vai trò → mã vai ký
 * trên quy trình. Cột người lưu USERNAME hoặc họ tên (tra SYNC_USER, phải ra đúng 1 tài khoản). Dòng vai trò không có
 * trong bảng ánh xạ (vd Thành viên) không ký. Vai không có trong lưới ⇒ bước đó ký theo vai như cũ.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocTeamSigners {

    public static final String RULE_KIND = "SIGNER_ROLE";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String USER_SQL = """
            SELECT u.USERNAME FROM SYNC_USER u WHERE u.STATUS = 1
               AND (LOWER(u.USERNAME) = LOWER(:v) OR NVL(u.FULL_NAME, u.USERNAME) = :v)""";

    private final DocTypeConfigService configService;
    private final DocWorkflowSupport workflow;
    private final NamedParameterJdbcTemplate jdbc;
    private final MessageHelper messageHelper;

    /** Cấu hình {@code RULE_PARAM} của luật {@value #RULE_KIND}. */
    record Mapping(String person, Map<String, String> roles) {
    }

    /** {@code signRole → username}; STRICT (Gửi duyệt) báo lỗi người không xác định / trùng vai, LENIENT bỏ qua. */
    public Map<String, String> of(DocHeader entity, DocChosenSigners.Mode mode) {
        if (entity == null || entity.getDocTypeCode() == null || entity.getDocHeaderId() == null || mode == null) {
            return Map.of();
        }
        List<DocFieldRuleConfigDto> rules = configService.fetch(entity.getDocTypeCode()).getRules();
        if (rules == null || rules.stream().noneMatch(DocTeamSigners::isTeamRule)) {
            return Map.of();
        }
        Map<String, List<Map<String, String>>> grids = workflow.getGridAttrs(entity.getDocHeaderId());
        Map<String, String> out = new LinkedHashMap<>();
        for (DocFieldRuleConfigDto rule : rules) {
            if (isTeamRule(rule) && rule.getGridKey() != null) {
                collect(rule, rowsOf(grids, rule.getGridKey()), mode, out);
            }
        }
        return out;
    }

    static boolean isTeamRule(DocFieldRuleConfigDto rule) {
        return rule != null && RULE_KIND.equalsIgnoreCase(rule.getRuleKind());
    }

    private void collect(DocFieldRuleConfigDto rule, List<Map<String, String>> rows, DocChosenSigners.Mode mode,
                         Map<String, String> out) {
        Mapping mapping = parse(rule.getRuleParam());
        if (mapping == null || mapping.person() == null || mapping.roles() == null) {
            log.warn("Luật {} cột {}.{} khai sai RULE_PARAM — bỏ qua", RULE_KIND, rule.getGridKey(), rule.getFieldKey());
            return;
        }
        for (Map<String, String> row : rows) {
            assignRow(rule, mapping, row, mode, out);
        }
    }

    private void assignRow(DocFieldRuleConfigDto rule, Mapping mapping, Map<String, String> row,
                           DocChosenSigners.Mode mode, Map<String, String> out) {
        String roleLabel = cell(row, rule.getFieldKey());
        String signRole = roleLabel == null ? null : mapping.roles().get(roleLabel);
        String person = cell(row, mapping.person());
        if (signRole == null || person == null) {
            return;
        }
        String username = username(person, mode);
        if (username == null) {
            return;
        }
        String prev = out.get(signRole);
        if (prev != null && !prev.equalsIgnoreCase(username)) {
            if (mode == DocChosenSigners.Mode.STRICT) {
                throw error("businessMinutes.submit.teamRoleDuplicate", roleLabel, prev, username);
            }
            log.warn("Lưới {} có nhiều {} ({}, {}) — giữ người đầu", rule.getGridKey(), roleLabel, prev, username);
            return;
        }
        // Một người không giữ 2 vai ký (Tổ trưởng + Thư ký là 2 khối chữ ký): không thì người lập tự ghi tên mình
        // vào 2 dòng là nhận cả 2 bước ký
        String otherRole = roleOf(out, username, signRole);
        if (otherRole != null) {
            if (mode == DocChosenSigners.Mode.STRICT) {
                throw error("businessMinutes.submit.teamMemberTwoRoles", person);
            }
            log.warn("Lưới {}: {} giữ cả vai ký {} và {} — bỏ {}, bước đó ký theo vai", rule.getGridKey(), username,
                    otherRole, signRole, signRole);
            return;
        }
        out.put(signRole, username);
    }

    /** Vai ký KHÁC {@code signRole} mà {@code username} đã nhận; null nếu không có. */
    private static String roleOf(Map<String, String> assigned, String username, String signRole) {
        for (Map.Entry<String, String> e : assigned.entrySet()) {
            if (!e.getKey().equals(signRole) && e.getValue().equalsIgnoreCase(username)) {
                return e.getKey();
            }
        }
        return null;
    }

    /** USERNAME của người ở lưới: khớp tài khoản hoặc họ tên, đúng 1 người đang hoạt động. */
    private String username(String person, DocChosenSigners.Mode mode) {
        List<String> found = jdbc.queryForList(USER_SQL, Map.of("v", person), String.class).stream()
                .distinct().toList();
        if (found.size() == 1) {
            return found.getFirst();
        }
        if (mode == DocChosenSigners.Mode.STRICT) {
            throw error("businessMinutes.submit.teamMemberUnknown", person);
        }
        log.warn("Không xác định được tài khoản của thành viên {} ({} kết quả) — bước ký theo vai", person, found.size());
        return null;
    }

    static Mapping parse(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            Map<String, Object> raw = MAPPER.readValue(json, new TypeReference<>() { });
            Object roles = raw.get("roles");
            Map<String, String> byLabel = new LinkedHashMap<>();
            if (roles instanceof Map<?, ?> m) {
                m.forEach((k, v) -> {
                    if (k != null && v != null) {
                        byLabel.put(String.valueOf(k).trim(), String.valueOf(v).trim());
                    }
                });
            }
            Object person = raw.get("person");
            return new Mapping(person == null ? null : String.valueOf(person).trim(), byLabel);
        } catch (Exception e) {
            return null;
        }
    }

    private static List<Map<String, String>> rowsOf(Map<String, List<Map<String, String>>> grids, String gridKey) {
        if (grids == null) {
            return List.of();
        }
        for (Map.Entry<String, List<Map<String, String>>> e : grids.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(gridKey) && e.getValue() != null) {
                return e.getValue();
            }
        }
        return List.of();
    }

    private static String cell(Map<String, String> row, String key) {
        if (row == null || key == null) {
            return null;
        }
        for (Map.Entry<String, String> c : row.entrySet()) {
            if (key.equalsIgnoreCase(c.getKey())) {
                return c.getValue() == null || c.getValue().isBlank() ? null : c.getValue().trim();
            }
        }
        return null;
    }

    private ValidationException error(String code, Object... args) {
        return new ValidationException(messageHelper.getMessage(code, args));
    }
}
