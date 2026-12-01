package com.fis.report.service.approval;

import com.fis.datapermission.context.DataScopeContext;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.entity.ReportParameter;
import com.fis.report.service.execution.ReportExecutionService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Ngữ cảnh cho các ký hiệu tự do của mẫu mã báo cáo ({@code {orgCode}}, {@code {department}}…): SELECT dữ liệu rồi
 * map theo TÊN CỘT — ký hiệu không khớp cột nào thì {@link ReportCodeGenerator} để rỗng.
 *
 * <ol>
 *   <li><b>Người lập</b> ({@code CREATED_BY} → {@code SYNC_USER} → đơn vị): {@code DEPARTMENT} = phần mã sau dấu
 *       "-" cuối khi đơn vị của user là Phòng/Ban (vd {@code CCKVI-KTBQ} → {@code KTBQ}); {@code USER_ORG_CODE}.</li>
 *   <li><b>Đơn vị của bản báo cáo</b>: dòng có VALUE = {@code ORG_ID} trong nguồn dữ liệu của tham số Đơn vị
 *       ({@code IS_ORG_UNIT=1}) — MỌI cột SELECT ra đều dùng được. Nguồn đó do người cấu hình viết nên mỗi báo cáo
 *       tự quyết {@code ORG_CODE}/{@code DEPARTMENT} (MD chung 2.1: Điểm kho lấy mã Chi cục + tên Điểm kho).
 *       Giá trị KHÁC RỖNG ở đây đè giá trị của người lập.</li>
 * </ol>
 *
 * <p>Lỗi tra cứu chỉ ghi log: thiếu dữ liệu thì phần đó của mã rỗng, không chặn Gửi duyệt.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReportCodeContextLoader {

    private static final String USER_SQL = """
            SELECT CASE WHEN o.ORG_LEVEL IN ('PHONG','BAN') THEN SUBSTR(o.CODE, INSTR(o.CODE, '-', -1) + 1) END DEPARTMENT,
                   o.CODE USER_ORG_CODE, o.NAME USER_ORG_NAME
              FROM SYNC_USER u JOIN SYNC_ORG_UNIT o ON o.ORG_UNIT_ID = u.ORG_UNIT_ID
             WHERE UPPER(u.USERNAME) = UPPER(:username) AND ROWNUM = 1""";

    private final ReportExecutionService executionService;

    @PersistenceContext
    private EntityManager entityManager;

    public Map<String, String> load(ReportConfig config, ReportInstance instance, Map<String, Object> params) {
        Map<String, String> context = new HashMap<>();
        putUser(context, instance.getCreatedBy());
        putOrg(context, config, instance, params);
        return context;
    }

    private void putUser(Map<String, String> context, String username) {
        if (username == null || username.isBlank()) {
            return;
        }
        try {
            List<Tuple> rows = DataScopeContext.runUnscoped(() -> entityManager
                    .createNativeQuery(USER_SQL, Tuple.class)
                    .setParameter("username", username)
                    .getResultList());
            rows.stream().findFirst().ifPresent(row -> row.getElements()
                    .forEach(e -> put(context, e.getAlias(), row.get(e))));
        } catch (RuntimeException e) {
            log.warn("Mã báo cáo: không tra được đơn vị của người lập {}: {}", username, e.getMessage());
        }
    }

    private void putOrg(Map<String, String> context, ReportConfig config, ReportInstance instance,
                        Map<String, Object> params) {
        if (instance.getOrgId() == null) {
            return;
        }
        ReportParameter orgParam = executionService.getParameters(config.getReportConfigId()).stream()
                .filter(p -> Objects.equals(p.getIsOrgUnit(), 1) && p.getReportApiId() != null)
                .findFirst().orElse(null);
        if (orgParam == null) {
            return;
        }
        try {
            List<Map<String, Object>> rows = executionService.fetchParamOptions(
                    config.getCode(), orgParam.getHiddenName(), params == null ? Map.of() : params);
            String orgId = String.valueOf(instance.getOrgId());
            rows.stream()
                    .filter(row -> orgId.equals(String.valueOf(valueOf(row, orgParam.getBindingValue()))))
                    .findFirst()
                    .ifPresent(row -> row.forEach((key, value) -> put(context, key, value)));
        } catch (RuntimeException e) {
            log.warn("Mã báo cáo {}: không tra được đơn vị {}: {}", config.getCode(), instance.getOrgId(), e.getMessage());
        }
    }

    private static Object valueOf(Map<String, Object> row, String bindingValue) {
        if (bindingValue != null && !bindingValue.isBlank()) {
            return row.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(bindingValue))
                    .map(Map.Entry::getValue).findFirst().orElse(null);
        }
        return row.values().stream().findFirst().orElse(null);
    }

    /** Ghi giá trị KHÁC RỖNG theo khoá đã chuẩn hoá (giá trị rỗng không đè giá trị đã có). */
    private static void put(Map<String, String> context, String column, Object value) {
        String text = value == null ? "" : String.valueOf(value).trim();
        if (!text.isEmpty()) {
            context.put(ReportCodeGenerator.normalizeKey(column), text);
        }
    }
}
