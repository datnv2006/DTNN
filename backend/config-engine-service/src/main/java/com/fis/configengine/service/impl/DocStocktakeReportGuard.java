package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.fis.configengine.constants.AppConstants.ExecutionStatus.DECISION_LINK_TYPE;

/**
 * Báo cáo kiểm kê (BC KK đề xuất xử lý / không chênh lệch) chỉ lập khi <b>mọi</b> biên bản kiểm kê của nhà kho đó, cùng QĐ
 * kiểm kê, đã Đã duyệt — và lập theo từng nhà kho (0-thiet-ke-tong-quan.md §3.5.2, BA chốt vòng 6). Biên bản Đã hủy /
 * Hết hiệu lực không tính.
 */
@Component
@RequiredArgsConstructor
public class DocStocktakeReportGuard {

    private static final String STOREHOUSE = DocBranchScope.STOREHOUSE_COL;
    private static final String WAREHOUSE = DocBranchScope.WAREHOUSE_COL;

    private final DocFieldLinkSync fieldLinkSync;
    private final DocExecutionConfig exec;
    private final DocStocktakeRules stocktakeRules;
    private final DocReplacementResolver replacement;
    private final DocWorkflowSupport workflow;
    private final MessageHelper messageHelper;

    /** Luật nhánh nhập bật theo AP_DOMAIN; null khi dựng tay trong test = luật khoá BB sau BC tắt. */
    private DocBranchKinds branchKinds;

    @Autowired(required = false)
    void setBranchKinds(DocBranchKinds branchKinds) {
        this.branchKinds = branchKinds;
    }

    /** Chi cục của chứng từ — khoá BB kiểm kê chỉ xét BC cùng Chi cục; null khi dựng tay trong test. */
    private DocBranchScope branchScope;

    @Autowired(required = false)
    void setBranchScope(DocBranchScope branchScope) {
        this.branchScope = branchScope;
    }

    /** Loại chứng từ Báo cáo kiểm kê (cách nhau dấu phẩy). */
    private String reportDocTypes() {
        return exec.text("stocktake-report-doc-types");
    }

    public boolean appliesTo(String docTypeCode) {
        return docTypeCode != null && Arrays.stream(reportDocTypes().split(","))
                .map(String::trim)
                .anyMatch(code -> code.equalsIgnoreCase(docTypeCode.trim()));
    }

    /**
     * Chặn lưu báo cáo kiểm kê khi nhà kho của báo cáo chưa có biên bản kiểm kê, hoặc còn biên bản chưa Đã duyệt.
     * Báo cáo chưa chọn nhà kho thì xét mọi biên bản của QĐ kiểm kê.
     */
    public void validate(String docTypeCode, String direction, Map<String, String> attrs, Long selfId) {
        if (!AppConstants.Direction.IMPORT.equals(direction) || !appliesTo(docTypeCode) || attrs == null) {
            return;
        }
        Map<String, String> links = fieldLinkSync.linkValues(docTypeCode, direction, attrs, DECISION_LINK_TYPE);
        String storehouse = storehouseOf(attrs);
        for (String decisionNo : links.values()) {
            fieldLinkSync.findTargetDoc(direction, decisionNo, selfId)
                    .ifPresent(decision -> requireAllApproved(decision, storehouse));
        }
    }

    /**
     * Vòng 8 Q9 ({@code STOCKTAKE_LOCK_AFTER_REPORT}, chi-cuc-bb-kk.md:83): nhánh đã có Báo cáo kiểm kê Chờ duyệt / Đã duyệt
     * thì không lập thêm Biên bản kiểm kê — muốn thêm phải Hủy BC trước. Chỉ kiểm khi TẠO MỚI; BC cùng QĐ kiểm kê và cùng
     * Chi cục với biên bản (không suy được Chi cục thì xét mọi BC của QĐ).
     */
    public void requireNoReportYet(String docTypeCode, String direction, Map<String, String> attrs,
                                   Map<String, java.util.List<Map<String, String>>> grids, String docNo, Long selfId) {
        if (selfId != null || attrs == null || branchKinds == null || !AppConstants.Direction.IMPORT.equals(direction)
                || !stocktakeRules.isStocktake(docTypeCode)
                || !branchKinds.on(DocBranchKinds.Rule.STOCKTAKE_LOCK_AFTER_REPORT)) {
            return;
        }
        java.util.Set<Long> own = branchScope == null ? java.util.Set.of() : branchScope.branchesOf(attrs, grids, docNo);
        Map<String, String> links = fieldLinkSync.linkValues(docTypeCode, direction, attrs, DECISION_LINK_TYPE);
        for (String decisionNo : links.values()) {
            fieldLinkSync.findTargetDoc(direction, decisionNo, null).ifPresent(decision -> DataScopeContext.runUnscoped(
                            () -> replacement.decisionChildren(decision.getDocHeaderId())).stream()
                    .filter(h -> appliesTo(h.getDocTypeCode()) && DocStocktakeRules.holdsReport(h.getApprovalStatus()))
                    .filter(h -> own.isEmpty() || branchScope.branchesOf(h).isEmpty()
                            || branchScope.branchesOf(h).stream().anyMatch(own::contains))
                    .findFirst()
                    .ifPresent(report -> {
                        throw new ValidationException(messageHelper.getMessage(
                                "businessMinutes.stocktake.reportExists",
                                Objects.toString(report.getDocNo(), "#" + report.getDocHeaderId())));
                    }));
        }
    }

    private void requireAllApproved(DocHeader decision, String storehouse) {
        DocApprovalStatusCatalog.Catalog catalog = replacement.catalog();
        List<DocHeader> minutes = DataScopeContext.runUnscoped(() -> replacement.decisionChildren(decision.getDocHeaderId()))
                .stream()
                .filter(h -> stocktakeRules.isStocktake(h.getDocTypeCode()))
                .filter(h -> DocStocktakeRules.countsForConclusion(h.getApprovalStatus(), catalog))
                .filter(h -> storehouse == null || storehouse.equals(storehouseOf(workflow.getAttrs(h))))
                .toList();
        String scope = storehouse == null ? Objects.toString(decision.getDocNo(), "") : storehouse;
        if (minutes.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.stocktakeReport.noMinutes", scope));
        }
        List<String> pending = minutes.stream()
                .filter(h -> !AppConstants.ApprovalStatus.APPROVED.equals(h.getApprovalStatus()))
                .map(h -> h.getDocNo() != null ? h.getDocNo() : "#" + h.getDocHeaderId())
                .toList();
        if (!pending.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.stocktakeReport.minutesNotApproved",
                    String.valueOf(pending.size()), String.join(", ", pending)));
        }
    }

    /** Nhà kho của chứng từ: ô Nhà kho, không có thì ô kho (BC KK chọn thẳng nhà kho). */
    static String storehouseOf(Map<String, String> attrs) {
        if (attrs == null) {
            return null;
        }
        String value = attrs.get(STOREHOUSE);
        if (value == null || value.isBlank()) {
            value = attrs.get(WAREHOUSE);
        }
        return value == null || value.isBlank() ? null : value.trim();
    }
}
