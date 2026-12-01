package com.fis.report.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.core.helper.MessageHelper;
import com.fis.report.constants.ApprovalStatus;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.entity.ReportParameter;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.service.execution.ReportExecutionService;
import com.fis.report.utils.ReportParameterRules;
import com.fis.report.utils.ReportPeriodResolver;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Chặn Lập báo cáo trùng khi {@code REPORT_CONFIG.CHECK_DUPLICATE = 1} (hanx chốt 09/10).
 *
 * <p>Trùng = đã có bản cùng báo cáo, cùng {@code ORG_ID}, trạng thái Dự thảo / Chờ duyệt / Đã duyệt (Từ chối không
 * tính — MD chung) và cùng giá trị MỌI tham số của popup Lập: {@code PARAM_USAGE} BOTH/CREATE (NULL = BOTH), không ẩn,
 * không phải tham số Đơn vị (đã so qua {@code ORG_ID}). Khoá lấy theo cấu hình tham số, không khai cứng theo từng báo
 * cáo: MD mỗi báo cáo một bộ điều kiện (Kỳ + Thời gian, + Đợt nhập, + Số QĐ + Ngày BH, Năm nhập + Năm xuất…) và đúng
 * bằng các ô người dùng nhập ở popup Lập.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReportInstanceDuplicateGuard {

    private static final List<String> ACTIVE_STATUSES =
            List.of(ApprovalStatus.DRAFT, ApprovalStatus.PENDING, ApprovalStatus.APPROVED);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Pattern PARAM_PLACEHOLDER = Pattern.compile("\\{param:([A-Za-z0-9_]+)}");

    private final ReportInstanceRepository instanceRepository;
    private final ReportParameterRepository parameterRepository;
    private final MessageHelper messageHelper;
    private final ReportExecutionService executionService;

    /** Ném {@link ValidationException} nếu đã có bản trùng; báo cáo tắt cờ thì không làm gì. */
    public void check(ReportConfig config, Long orgId, String orgName, Map<String, Object> params) {
        if (!Objects.equals(config.getCheckDuplicate(), 1)) {
            return;
        }
        List<ReportParameter> definitions =
                parameterRepository.findByReportConfigIdAndStatus(config.getReportConfigId(), 1);
        List<ReportParameter> keys = keyParameters(definitions);
        for (ReportInstance existing : instanceRepository
                .findByReportConfigIdAndOrgIdAndApprovalStatusIn(config.getReportConfigId(), orgId, ACTIVE_STATUSES)) {
            if (sameValues(keys, params, readParams(existing))) {
                String configured = ReportParameterRules.viewText(definitions, "duplicateMessage");
                throw new ValidationException(configured != null
                        ? periodMessage(withParamLabels(configured, config, definitions, params), orgName, params)
                        : messageHelper.getMessage("reportInstance.create.duplicate",
                        config.getName(), Objects.toString(orgName, ""), describe(keys, params), codeOf(existing),
                        messageHelper.getMessage("reportInstance.status." + existing.getApprovalStatus())));
            }
        }
    }

    /**
     * Câu trùng riêng của báo cáo ({@code reportView.duplicateMessage}, vd E-02 spec 002): thay {@code {org}} = đơn vị
     * lập, {@code {period}} = "Quý IV/2025", {@code {from}} / {@code {to}} = ngày đầu / cuối kỳ {@code dd/MM/yyyy}.
     */
    static String periodMessage(String template, String orgName, Map<String, Object> params) {
        ReportPeriodResolver.ReportPeriod period = ReportPeriodResolver.resolve(params);
        return template.replace("{org}", orgName == null ? "" : orgName)
                .replace("{period}", period.label())
                .replace("{from}", period.start() == null ? "" : period.start().format(DISPLAY_DATE))
                .replace("{to}", period.end() == null ? "" : period.end().format(DISPLAY_DATE));
    }

    /**
     * Thay {@code {param:<tên tham số>}} trong câu trùng bằng nhãn của giá trị đã chọn (vd {@code DOT1} → "Đợt 1",
     * spec 001 E-06); không tra được nhãn thì dùng chính giá trị.
     */
    private String withParamLabels(String template, ReportConfig config, List<ReportParameter> definitions,
                                   Map<String, Object> params) {
        Matcher matcher = PARAM_PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String label = paramLabel(config, definitions, matcher.group(1), params);
            matcher.appendReplacement(out, Matcher.quoteReplacement(label));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** Nhãn của giá trị tham số {@code name} theo nguồn ô chọn của nó (khớp cột giá trị, lấy cột nhãn). */
    private String paramLabel(ReportConfig config, List<ReportParameter> definitions, String name,
                              Map<String, Object> params) {
        String value = Objects.toString(params.get(name), "").trim();
        ReportParameter parameter = definitions.stream()
                .filter(p -> name.equalsIgnoreCase(p.getHiddenName())).findFirst().orElse(null);
        if (value.isEmpty() || parameter == null) {
            return value;
        }
        try {
            return executionService.fetchParamOptions(config.getCode(), name, params).stream()
                    .filter(row -> value.equals(Objects.toString(column(row, parameter.getBindingValue(), "VALUE"), "")))
                    .map(row -> column(row, parameter.getBindingLabel(), "LABEL"))
                    .filter(Objects::nonNull).map(String::valueOf).findFirst().orElse(value);
        } catch (RuntimeException e) {
            log.warn("Câu trùng báo cáo {}: không tra được nhãn tham số {}: {}", config.getCode(), name, e.getMessage());
            return value;
        }
    }

    /** Giá trị cột {@code binding} (không khai thì {@code fallback}) của một dòng nguồn, không phân biệt hoa thường. */
    private static Object column(Map<String, Object> row, String binding, String fallback) {
        String key = binding == null || binding.isBlank() ? fallback : binding;
        return row.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(key))
                .map(Map.Entry::getValue).findFirst().orElse(null);
    }

    /** Tham số tạo nên khoá trùng — đúng các ô hiện ở popup Lập báo cáo. */
    List<ReportParameter> keyParameters(Long reportConfigId) {
        return keyParameters(parameterRepository.findByReportConfigIdAndStatus(reportConfigId, 1));
    }

    private static List<ReportParameter> keyParameters(List<ReportParameter> definitions) {
        return definitions.stream()
                .filter(p -> !Objects.equals(p.getHidden(), 1))
                .filter(p -> !Objects.equals(p.getIsOrgUnit(), 1))
                .filter(p -> p.getParamUsage() == null || !"SEARCH".equalsIgnoreCase(p.getParamUsage().trim()))
                .toList();
    }

    static boolean sameValues(List<ReportParameter> keys, Map<String, Object> a, Map<String, Object> b) {
        return keys.stream().allMatch(p -> normalized(p, a.get(p.getHiddenName())).equals(normalized(p, b.get(p.getHiddenName()))));
    }

    private static String normalized(ReportParameter parameter, Object value) {
        if (value != null && "Date".equalsIgnoreCase(parameter.getType()) && !String.valueOf(value).isBlank()) {
            try { return ReportParameterRules.dateOf(value).toString(); }
            catch (ValidationException ignored) { /* Preserve comparison of older, non-date snapshots. */ }
        }
        return normalize(value);
    }

    /** "16" và 16, "1.0" và 1 coi là một; chuỗi so bỏ khoảng trắng đầu/cuối, không phân biệt hoa thường. */
    static String normalize(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value).trim();
        if (text.matches("-?\\d+(\\.\\d+)?")) {
            return new BigDecimal(text).stripTrailingZeros().toPlainString();
        }
        return text.toLowerCase();
    }

    private static String describe(List<ReportParameter> keys, Map<String, Object> params) {
        Map<String, String> shown = new LinkedHashMap<>();
        for (ReportParameter p : keys) {
            Object v = params.get(p.getHiddenName());
            if (v != null && !String.valueOf(v).isBlank()) {
                shown.put(p.getName() == null ? p.getHiddenName() : p.getName(), String.valueOf(v).trim());
            }
        }
        return shown.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()).collect(Collectors.joining(", "));
    }

    /** Mã báo cáo; chưa cấp mã thì "#" + id. */
    private static String codeOf(ReportInstance e) {
        return e.getReportCode() == null ? "#" + e.getReportInstanceId() : e.getReportCode();
    }

    private static Map<String, Object> readParams(ReportInstance e) {
        if (e.getParamJson() == null || e.getParamJson().isBlank()) {
            return Map.of();
        }
        try {
            return JSON.readValue(e.getParamJson(), new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception ex) {
            log.warn("PARAM_JSON của bản báo cáo {} không đọc được: {}", e.getReportInstanceId(), ex.getMessage());
            return Map.of();
        }
    }
}
