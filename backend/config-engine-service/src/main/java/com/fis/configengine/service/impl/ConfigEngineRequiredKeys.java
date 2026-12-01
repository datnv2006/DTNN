package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionRequiredKeys;
import org.springframework.stereotype.Component;

import java.util.List;

/** Mọi khoá {@code DOC_EXECUTION_CONFIG} mà config-engine đọc — thiếu dòng là lỗi cấu hình (health readiness DOWN). */
@Component
public class ConfigEngineRequiredKeys implements DocExecutionRequiredKeys {

    public static final List<String> REQUIRED_KEYS = List.of(
            "doc-type-codes", "branch-level-field", "branch-level-values", "finish-exempt-doc-types", "anchor-doc-kinds",
            "self-branch-kinds", "basis-only-kinds", "transfer-direction-field", "transfer-outgoing-values",
            "quota-grid-keys", "receipt-doc-types", "legacy-start-before", "stocktake-report-doc-types",
            "serial-progress.doc-types", "serial-progress.expected-field", "serial-progress.voucher-qty-field",
            "serial-progress.grids", "serial-progress.qty-columns", "serial-progress.type-field",
            "serial-progress.type-grids", "serial-progress.part-grids", "serial-progress.progress-field",
            "serial-progress.entered-field", "replacement.doc-types", "replacement.kinds", "replacement.kind-field",
            "replacement.basis-field", "replacement.issuer-field", "replacement.replaced-field", "issuer-field",
            "basis-date-field", "basis-level-field", "issue-date-field", "issue-level-field", "export-goods-grid-keys",
            "export-issue-doc-types", "doc-policy.editing-screens", "replacement.keep-approved-doc-types",
            "export-serial-doc-types", "full-stock-doc-types", DocPlanYearResolver.DOC_TYPES_KEY,
            DocPlanYearResolver.ROOT_LEVELS_KEY);

    @Override
    public List<String> keys() {
        return REQUIRED_KEYS;
    }
}
