package com.fis.report.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.core.helper.MessageHelper;
import com.fis.core.exception.NotFoundException;
import com.fis.report.entity.ReportInstance;
import com.fis.report.model.ExportFormat;
import com.fis.report.jasper.RowTap;
import com.fis.report.service.execution.ReportExecutionService;
import com.fis.report.service.execution.ReportFileStorage;
import com.fis.report.service.execution.ReportInstanceAttrWriter;
import com.fis.report.utils.ReportPeriodResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/** Shared persistence and file lifecycle operations for report instances. */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportInstanceLifecycleService {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String VARIANT_UNSIGNED = "unsigned";

    private final ReportFileStorage fileStorage;
    private final ReportInstanceAttrWriter attrWriter;
    private final MessageHelper messageHelper;

    public ReportInstance newDraft(Long reportConfigId, Long orgId, String orgName,
                                   Map<String, Object> params, String createdUserName, String createdBy) {
        ReportPeriodResolver.ReportPeriod period = ReportPeriodResolver.resolve(params);
        return ReportInstance.builder()
                .reportConfigId(reportConfigId)
                .orgId(orgId)
                .orgName(orgName)
                .paramJson(writeParams(params))
                .periodType(period.periodType())
                .time(period.time())
                .approvalStatus(com.fis.report.constants.ApprovalStatus.DRAFT)
                .createdUserName(createdUserName)
                .createdBy(createdBy)
                .createdAt(LocalDateTime.now(ZoneId.systemDefault()))
                .build();
    }

    public ReportExecutionService.ExportResult capture(
            Long instanceId, Function<RowTap.Handler, ReportExecutionService.ExportResult> exporter) {
        return attrWriter.capture(instanceId, exporter);
    }

    public String storeUnsignedPdf(Long instanceId, ReportExecutionService.ExportResult result) {
        String relativeKey = "instance/" + instanceId + "/v0-" + UUID.randomUUID() + ".pdf";
        return fileStorage.put(relativeKey, result.content(), ExportFormat.PDF.mimeType());
    }

    public String captureAndStoreUnsignedPdf(
            Long instanceId, Function<RowTap.Handler, ReportExecutionService.ExportResult> exporter) {
        return storeUnsignedPdf(instanceId, capture(instanceId, exporter));
    }

    public void clearSnapshot(Long instanceId) {
        attrWriter.clear(instanceId);
    }

    public byte[] file(ReportInstance instance, String variant) {
        String key = VARIANT_UNSIGNED.equalsIgnoreCase(variant)
                ? instance.getUnsignedFileKey() : instance.getCurrentFileKey();
        if (key == null || key.isBlank()) {
            throw new NotFoundException(
                    messageHelper.getMessage("reportInstance.file.notFound", variant,
                            instance.getReportInstanceId()));
        }
        return fileStorage.get(key);
    }

    public Map<String, Object> readParams(ReportInstance instance) {
        if (instance.getParamJson() == null || instance.getParamJson().isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return JSON.readValue(instance.getParamJson(), new TypeReference<LinkedHashMap<String, Object>>() { });
        } catch (Exception ex) {
            log.warn("PARAM_JSON của bản báo cáo {} không đọc được: {}",
                    instance.getReportInstanceId(), ex.getMessage());
            return new LinkedHashMap<>();
        }
    }

    private static String writeParams(Map<String, Object> params) {
        try {
            return JSON.writeValueAsString(params == null ? Map.of() : params);
        } catch (Exception ex) {
            throw new IllegalStateException("Không ghi được PARAM_JSON: " + ex.getMessage(), ex);
        }
    }
}
