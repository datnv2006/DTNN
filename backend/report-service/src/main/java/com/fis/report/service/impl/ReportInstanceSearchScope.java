package com.fis.report.service.impl;

import com.fis.report.entity.ReportParameter;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.utils.ReportParameterRules;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Build list filters only from server-owned parameter metadata; bind every user value. */
@Component
@RequiredArgsConstructor
public class ReportInstanceSearchScope {
    /** Tên tham số được ghép vào đường dẫn JSON — chỉ chữ/số/gạch dưới, bắt đầu bằng chữ. */
    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z]\\w{0,99}");
    private final NamedParameterJdbcTemplate jdbc;
    private final ReportParameterRepository parameters;

    public List<Long> matchingIds(Long configId, Long orgId, Map<String, Object> supplied) {
        return matchingIds(configId == null ? List.of() : parameters.findByReportConfigIdAndStatus(configId, 1),
                configId, orgId, supplied);
    }

    /** Như trên, với tham số của báo cáo đã đọc sẵn — nơi gọi dùng lại cho việc khác, khỏi đọc lần hai. */
    public List<Long> matchingIds(List<ReportParameter> definitions, Long configId, Long orgId,
                                  Map<String, Object> supplied) {
        Map<String, Object> values = supplied == null ? Map.of() : supplied;
        List<String> where = new ArrayList<>();
        Map<String, Object> binds = new HashMap<>();
        for (ReportParameter parameter : definitions) {
            Object value = values.get(parameter.getHiddenName());
            String kind = isUnset(value) ? "" : ReportParameterRules.of(parameter).path("listFilter").asText();
            if ("ORG_TREE".equals(kind)) {
                orgId = Long.valueOf(String.valueOf(value));
            } else if (!kind.isBlank()) {
                addFilter(parameter, kind, value, where, binds);
            }
        }
        if (orgId != null) {
            where.add("r.ORG_ID IN (SELECT WAREHOUSE_ID FROM WAREHOUSE WHERE STATUS=1 START WITH WAREHOUSE_ID=:orgId CONNECT BY NOCYCLE PRIOR WAREHOUSE_ID=PARENT_ID)");
            binds.put("orgId", orgId);
        }
        // null = không có điều kiện lọc (nơi gọi bỏ qua ràng buộc id); danh sách rỗng = không bản ghi nào khớp
        if (where.isEmpty()) return null;
        if (configId != null) { where.add("r.REPORT_CONFIG_ID=:configId");binds.put("configId", configId); }
        // An toàn: các mảnh WHERE chỉ gồm hằng + tên tham số đã qua SAFE_NAME; mọi giá trị người dùng đi qua bind :pN
        return jdbc.queryForList("SELECT r.REPORT_INSTANCE_ID FROM REPORT_INSTANCE r WHERE " + String.join(" AND ", where), binds, Long.class);
    }

    private static boolean isUnset(Object value) {
        return value == null || String.valueOf(value).isBlank() || "ALL".equalsIgnoreCase(String.valueOf(value));
    }

    private static void addFilter(ReportParameter parameter, String kind, Object value,
                                  List<String> where, Map<String, Object> binds) {
        String bind = "p" + binds.size();
        if ("ORG_LEVEL".equals(kind)) {
            where.add("r.ORG_ID IN (SELECT WAREHOUSE_ID FROM WAREHOUSE WHERE WH_LEVEL=:" + bind + ")");
            binds.put(bind, "CUC".equalsIgnoreCase(String.valueOf(value)) ? "DEPT" : String.valueOf(value).toUpperCase());
            return;
        }
        if ("APPROVAL_STATUS".equals(kind)) {
            where.add("r.APPROVAL_STATUS=:" + bind);binds.put(bind, value);return;
        }
        String name = parameter.getHiddenName();
        if (!SAFE_NAME.matcher(name).matches()) return;
        String json = "JSON_VALUE(r.PARAM_JSON,'$." + name + "' RETURNING VARCHAR2(4000) NULL ON ERROR)";
        String date = "COALESCE(TO_DATE(SUBSTR(" + json + ",1,10) DEFAULT NULL ON CONVERSION ERROR,'YYYY-MM-DD'),"
                + "TO_DATE(" + json + " DEFAULT NULL ON CONVERSION ERROR,'DD/MM/YYYY'))";
        switch (kind) {
            case "CONTAINS" -> {
                where.add("LOWER(" + json + ") LIKE :" + bind + " ESCAPE '\\'");
                binds.put(bind, "%" + String.valueOf(value).toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
            }
            case "DATE_EQ" -> {
                where.add("TRUNC(" + date + ")=:" + bind);
                binds.put(bind, java.sql.Date.valueOf(ReportParameterRules.dateOf(value)));
            }
            case "YEAR_EQ" -> {
                where.add("EXTRACT(YEAR FROM " + date + ")=:" + bind);
                binds.put(bind, ReportParameterRules.dateOf(value).getYear());
            }
            case "EQ", "PERIOD" -> {
                where.add("LOWER(TRIM(" + json + "))=LOWER(TRIM(:" + bind + "))");binds.put(bind, value);
            }
            default -> { /* Unknown metadata is not SQL. */ }
        }
    }
}
