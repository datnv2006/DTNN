package com.fis.approval.resolve;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Đọc/ghi {@code WF_APPROVER_ASSIGNMENT} (JDBC — không chịu bộ lọc phân quyền dữ liệu: đây là tra cấu hình). Ghi chỉ
 * phục vụ popup Gửi duyệt chọn người ký thay (hanx 12/10): dòng MANUAL riêng hồ sơ; bỏ chọn = {@code STATUS=0}, giữ
 * {@code UPDATED_BY/AT} làm vết người sửa cuối.
 */
@Repository
@RequiredArgsConstructor
public class ApproverOverrideDao {

    private static final int ACTIVE = 1;
    private static final String PARAM_ACTIVE = "active";

    private final NamedParameterJdbcTemplate jdbc;

    /** Theo khoá bước; dòng của hồ sơ cụ thể đè dòng mẫu {@code '*'}. */
    public Map<String, ApproverOverride> load(String processKey, String businessKey) {
        List<ApproverOverride> rows = jdbc.query("SELECT BUSINESS_KEY, TASK_DEF_KEY, ASSIGN_MODE, SIGN_ROLE, SCOPE_LEVEL,"
                        + " ASSIGNEE FROM WF_APPROVER_ASSIGNMENT WHERE PROCESS_KEY = :pk AND STATUS = :active"
                        + " AND BUSINESS_KEY IN (:tpl, :bk)",
                Map.of("pk", processKey, PARAM_ACTIVE, ACTIVE, "tpl", ApproverOverride.TEMPLATE_KEY, "bk", businessKey),
                (rs, i) -> new ApproverOverride(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getString(6)));
        Map<String, ApproverOverride> byStep = new LinkedHashMap<>();
        rows.stream().filter(r -> ApproverOverride.TEMPLATE_KEY.equals(r.businessKey()))
                .forEach(r -> byStep.putIfAbsent(r.taskDefKey(), r));
        rows.stream().filter(r -> !ApproverOverride.TEMPLATE_KEY.equals(r.businessKey()))
                .forEach(r -> byStep.put(r.taskDefKey(), r));
        return byStep;
    }

    /** Ghi/khôi phục dòng MANUAL riêng hồ sơ cho 1 bước (khoá UK = quy trình × hồ sơ × bước). */
    public void saveManual(String processKey, String businessKey, String taskDefKey, String assignee,
                           String assigneeName, String actor) {
        jdbc.update("MERGE INTO WF_APPROVER_ASSIGNMENT t USING (SELECT :pk PK, :bk BK, :task TK FROM DUAL) s"
                        + " ON (t.PROCESS_KEY = s.PK AND t.BUSINESS_KEY = s.BK AND t.TASK_DEF_KEY = s.TK)"
                        + " WHEN MATCHED THEN UPDATE SET t.ASSIGN_MODE = :mode, t.ASSIGNEE = :assignee,"
                        + " t.ASSIGNEE_NAME = :name, t.SIGN_ROLE = NULL, t.SCOPE_LEVEL = NULL, t.STATUS = :active,"
                        + " t.UPDATED_BY = :actor, t.UPDATED_AT = SYSDATE"
                        + " WHEN NOT MATCHED THEN INSERT (WF_APPROVER_ASSIGNMENT_ID, PROCESS_KEY, BUSINESS_KEY,"
                        + " TASK_DEF_KEY, ASSIGN_MODE, ASSIGNEE, ASSIGNEE_NAME, STATUS, CREATED_BY, CREATED_AT,"
                        + " UPDATED_BY, UPDATED_AT) VALUES (SEQ_WF_APPROVER_ASSIGNMENT.NEXTVAL, s.PK, s.BK, s.TK, :mode,"
                        + " :assignee, :name, :active, :actor, SYSDATE, :actor, SYSDATE)",
                params(processKey, businessKey, taskDefKey)
                        .addValue("mode", ApproverOverride.MODE_MANUAL).addValue("assignee", assignee)
                        .addValue("name", assigneeName).addValue(PARAM_ACTIVE, ACTIVE).addValue("actor", actor));
    }

    /** Bỏ chọn người ký thay của 1 bước: tắt dòng MANUAL riêng hồ sơ (không đụng dòng mẫu '*' hay chế độ khác). */
    public void deactivateManual(String processKey, String businessKey, String taskDefKey, String actor) {
        jdbc.update("UPDATE WF_APPROVER_ASSIGNMENT SET STATUS = 0, UPDATED_BY = :actor, UPDATED_AT = SYSDATE"
                        + " WHERE PROCESS_KEY = :pk AND BUSINESS_KEY = :bk AND TASK_DEF_KEY = :task"
                        + " AND ASSIGN_MODE = :mode AND STATUS = :active",
                params(processKey, businessKey, taskDefKey)
                        .addValue("mode", ApproverOverride.MODE_MANUAL).addValue(PARAM_ACTIVE, ACTIVE)
                        .addValue("actor", actor));
    }

    private static MapSqlParameterSource params(String processKey, String businessKey, String taskDefKey) {
        return new MapSqlParameterSource().addValue("pk", processKey).addValue("bk", businessKey)
                .addValue("task", taskDefKey);
    }
}
