package com.fis.report.service.impl;

import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.entity.ReportParameter;
import com.fis.report.model.ExportFormat;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.service.ReportInstanceService;
import com.fis.report.service.approval.ReportCodeContextLoader;
import com.fis.report.service.approval.ReportCodeGenerator;
import com.fis.report.service.approval.ReportQualitySignerNameResolver;
import com.fis.report.service.execution.ReportExecutionService;
import com.fis.report.utils.ReportParameterRules;
import com.fis.report.utils.ReportPeriodResolver;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Preview the next report number without persisting an instance or consuming a sequence. */
@Service
@RequiredArgsConstructor
public class ReportPreviewService {
    private final ReportExecutionService execution;
    private final ReportCodeGenerator codes;
    private final ReportCodeContextLoader context;
    private final ReportInstanceDuplicateGuard duplicates;
    private final ReportInstanceRepository instances;
    private final ReportQualitySignerNameResolver signerNames;
    private final ReportInstanceService reportInstances;

    public ReportExecutionService.ExportResult export(String code, Map<String, Object> supplied, ExportFormat format) {
        Map<String, Object> values = supplied == null ? Map.of() : supplied;
        var config = execution.getActiveReportByCode(code);
        List<ReportParameter> parameters = execution.getParameters(config.getReportConfigId());
        var policy = parameters.stream().map(ReportParameterRules::of).map(n -> n.path("reportView"))
                .filter(n -> n.isObject()).findFirst().orElse(null);
        requireOrgScope(parameters, values);
        if (policy == null || ReportParameterRules.viewOnly(parameters)) {
            Map<String, Object> extra = new HashMap<>(creatorBuiltIn(code, values));
            extra.putAll(signerBuiltIns(code, config, parameters, values));
            return extra.isEmpty() ? execution.export(code, values, format)
                    : execution.export(code, values, format, extra, null);
        }
        Long org = orgOf(parameters, values);
        boolean create = false;
        for (var source : policy.path("sourceParams")) {
            if (values.containsKey(source.asText()) && values.get(source.asText()) == null) create = true;
        }
        ReportParameterRules.validate(parameters, values, create);
        if (create && org != null && "BUILDING".equals(instances.findWarehouseLevel(org))) {
            String message = ReportParameterRules.viewText(parameters, "minimumCreateMessage");
            throw new ValidationException(message != null ? message : "Kho không được phép lập báo cáo");
        }
        var period = ReportPeriodResolver.resolve(values);
        var instance = ReportInstance.builder().reportConfigId(config.getReportConfigId()).orgId(org)
                .createdBy(CoreUtils.getUsername()).periodType(period.periodType()).time(period.time()).build();
        ReportParameterRules.applyPeriod(instance, parameters, values);
        Map<String, String> resolved = context.load(config, instance, values);
        if (create) duplicates.check(config, org, resolved.get("label"), values);
        instance.setCodeSeq(codes.nextSeq(config, instance, values, resolved));
        String preview = codes.render(config, instance, values, resolved);
        Map<String, Object> builtIns = new HashMap<>(creatorBuiltIn(code, values));
        builtIns.putAll(signerBuiltIns(code, config, parameters, values));
        builtIns.put(ReportExecutionService.REPORT_CODE_PARAM, preview);
        return execution.export(code, values, format, builtIns, null);
    }

    /**
     * Biểu mẫu chưa lưu: khối NGƯỜI LẬP BIỂU in họ tên người đang xem (spec 002 FR-044) — chỉ khi mẫu khai
     * {@code FIS_CREATOR_NAME}; chưa có hồ sơ thì dùng tên đăng nhập.
     */
    private Map<String, Object> creatorBuiltIn(String code, Map<String, Object> values) {
        String username = CoreUtils.getUsername();
        if (username == null || !execution.templateDeclares(code, values, ReportExecutionService.CREATOR_NAME_PARAM)) {
            return Map.of();
        }
        String fullName = DataScopeContext.runUnscoped(() -> instances.findUserFullName(username));
        return Map.of(ReportExecutionService.CREATOR_NAME_PARAM,
                fullName == null || fullName.isBlank() ? username : fullName);
    }

    /**
     * Biểu mẫu chưa lưu: họ tên khối ký giữa / cuối theo luồng ký của đơn vị đang chọn — chỉ khi mẫu khai
     * {@code FIS_HEAD_NAME} hoặc {@code FIS_CHECKER_NAME}; mẫu không khai thì không tra luồng ký.
     */
    private Map<String, Object> signerBuiltIns(String code, ReportConfig config, List<ReportParameter> parameters,
                                               Map<String, Object> values) {
        if (!execution.templateDeclares(code, values, ReportExecutionService.HEAD_NAME_PARAM)
                && !execution.templateDeclares(code, values, ReportExecutionService.CHECKER_NAME_PARAM)) {
            return Map.of();
        }
        Long org = orgOf(parameters, values);
        String level = org == null ? null : DataScopeContext.runUnscoped(() -> instances.findWarehouseLevel(org));
        var names = signerNames.resolveWarehouse(config, org, level, null);
        return Map.of(ReportExecutionService.HEAD_NAME_PARAM, names.head(),
                ReportExecutionService.CHECKER_NAME_PARAM, names.checker());
    }

    /**
     * R9 (E-06): báo cáo bật {@code reportView.scopeCheck} chỉ Xem / Xuất đơn vị trong phạm vi người gọi; báo cáo không
     * bật cờ thì không đọc đơn vị, giữ nguyên như cũ.
     */
    private void requireOrgScope(List<ReportParameter> parameters, Map<String, Object> values) {
        if (!ReportParameterRules.viewFlag(parameters, "scopeCheck")) return;
        Long org = orgOf(parameters, values);
        if (org != null) reportInstances.requireOrgInScope(org);
    }

    /** Đơn vị đang chọn: giá trị của tham số đánh dấu {@code IS_ORG_UNIT = 1} ({@code WAREHOUSE_ID}); chưa chọn thì null. */
    private static Long orgOf(List<ReportParameter> parameters, Map<String, Object> values) {
        return parameters.stream().filter(p -> Integer.valueOf(1).equals(p.getIsOrgUnit()))
                .map(p -> values.get(p.getHiddenName())).filter(v -> v != null && !String.valueOf(v).isBlank())
                .map(v -> Long.valueOf(String.valueOf(v))).findFirst().orElse(null);
    }
}
