package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;

import java.util.HashMap;
import java.util.Map;

/**
 * {@link DocExecutionConfig} cho test: giá trị đặt tay bằng {@link #set}, không cần AP_DOMAIN. Khoá chưa đặt ⇒ rỗng — đúng
 * như runtime khi thiếu dòng cấu hình.
 */
public final class TestExecConfig extends DocExecutionConfig {

    private final Map<String, String> values = new HashMap<>();

    public TestExecConfig() {
        super(null);
    }

    public TestExecConfig set(String key, String value) {
        values.put(key, value);
        return this;
    }

    @Override
    public String text(String key) {
        return values.getOrDefault(key, "");
    }

    /** Bộ khoá đúng giá trị đã seed cho DEV (application.yml cũ + mặc định trong code). */
    public static TestExecConfig seeded() {
        return new TestExecConfig()
                .set("doc-type-codes", "QDNH_TTG,QDNH_BTC,QDNH,QDGNVDK,QDNK,QDXH")
                .set("branch-level-field", "ISSUER_LEVEL").set("branch-level-values", "4,Cấp Chi Cục")
                .set("finish-exempt-doc-types", "BCKQ")
                .set("anchor-doc-kinds", "QĐ kiểm kê từ Cục,QĐ điều chuyển giữa các Chi cục")
                .set("self-branch-kinds", "QĐ kiểm kê định kỳ/đột xuất,QĐ điều chuyển nội bộ Chi cục")
                .set("basis-only-kinds", "QĐ kiểm kê từ Cục")
                .set("transfer-direction-field", "TRANSFER_DIRECTION").set("transfer-outgoing-values", "DI")
                .set("quota-grid-keys", "ALLOCATION,TRANSFER_ALLOCATION,INTERNAL_TRANSFER,OTHER_IMPORT")
                .set("receipt-doc-types", "PNK")
                .set("stocktake-report-doc-types", "BCKK_KCL,BCKK_DXXL")
                .set("issuer-field", "ISSUING_ORG_NAME").set("basis-date-field", "DECISION_SIGN_DATE")
                .set("basis-level-field", "PARENT_DECISION_LEVEL").set("issue-date-field", "DOC_DATE")
                .set("issue-level-field", "ISSUER_LEVEL")
                .set("export-goods-grid-keys", "GOODS").set("export-issue-doc-types", "PXK")
                .set("export-serial-doc-types", "XHTT").set("full-stock-doc-types", "BBNDK_CL")
                .set("serial-progress.voucher-qty-field", "ACTUAL_QTY").set("serial-progress.doc-types", "NHVK")
                .set("serial-progress.expected-field", "ACTUAL_QTY").set("serial-progress.grids", "SERIAL")
                .set("serial-progress.qty-columns", "LOT_QTY").set("serial-progress.type-field", "SERIAL_TYPE")
                .set("serial-progress.type-grids", "1:SERIAL_LOT,2:SERIAL,3:SERIAL")
                .set("serial-progress.part-grids", "3:SERIAL_PART")
                .set("serial-progress.progress-field", "SERIAL_PROGRESS")
                .set("serial-progress.entered-field", "SERIAL_ENTERED_QTY")
                .set("replacement.doc-types", "QDNH")
                .set("replacement.kinds", "Quyết định giao nhiệm vụ nhập hàng cho các điểm kho,Quyết định nhập kho,"
                        + "QĐ xử lý chênh lệch kiểm kê,QĐ kiểm kê định kỳ/đột xuất,QĐ điều chuyển nội bộ Chi cục")
                .set("replacement.kind-field", "DECISION_KIND").set("replacement.basis-field", "DECISION_NO")
                .set("replacement.issuer-field", "ISSUING_ORG_NAME").set("replacement.replaced-field", "REPLACED_DOC_NO")
                .set("replacement.keep-approved-doc-types", "QDXH")
                .set("doc-policy.editing-screens", "DOCUMENT_MANAGEMENT")
                .set("plan-year.doc-types", "QDNH").set("plan-year.root-levels", "3,Cấp Cục");
    }
}
