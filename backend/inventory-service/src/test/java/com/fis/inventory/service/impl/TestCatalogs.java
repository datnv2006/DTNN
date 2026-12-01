package com.fis.inventory.service.impl;

import com.business.common.service.support.ApDomainCatalog;
import com.business.common.service.support.DocExecutionConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Danh mục AP_DOMAIN / DOC_EXECUTION_CONFIG giả cho test, đặt đúng giá trị seed-261031 — không cần CSDL. */
public final class TestCatalogs {

    private TestCatalogs() { }

    /** {@link ApDomainCatalog} với dòng đặt tay theo TYPE. */
    public static final class FakeApDomain extends ApDomainCatalog {
        private final Map<String, List<Entry>> data = new HashMap<>();

        public FakeApDomain() {
            super(null);
        }

        public FakeApDomain add(String type, String code, String name, String value) {
            data.computeIfAbsent(type, t -> new ArrayList<>()).add(new Entry(code, name, value));
            return this;
        }

        @Override
        public List<Entry> entries(String type) {
            return data.getOrDefault(type, List.of());
        }
    }

    /** {@link DocExecutionConfig} với khoá đặt tay; khoá chưa đặt ⇒ rỗng. */
    public static final class FakeExecConfig extends DocExecutionConfig {
        private final Map<String, String> values = new HashMap<>();

        public FakeExecConfig() {
            super(null);
        }

        public FakeExecConfig set(String key, String value) {
            values.put(key, value);
            return this;
        }

        @Override
        public String text(String key) {
            return values.getOrDefault(key, "");
        }
    }

    /** Khoá DOC_EXECUTION_CONFIG inventory-service đọc, giá trị như DEV. */
    public static FakeExecConfig execConfig() {
        return new FakeExecConfig()
                .set("receipt-doc-types", "PNK").set("export-issue-doc-types", "PXK")
                .set("order-goods-quality-doc-types", "PKNCL,PKTCL").set("import-order-doc-types", "LNK").set("full-stock-doc-types", "BBNDK_CL")
                .set("preservation-decision-doc-types", "QDNH,QDNHK,QDNH_TTG,QDNH_BTC,QDNK");
    }

    /** Danh mục AP_DOMAIN mới của đợt 2, giá trị như seed. */
    public static FakeApDomain apDomain() {
        FakeApDomain catalog = new FakeApDomain()
                .add("EQUIPMENT_GOODS_CATEGORY", "VT", null, null).add("EQUIPMENT_GOODS_CATEGORY", "VT-CHCN", null, null)
                .add("CERT_GOODS_CATEGORY", "LT", null, null).add("CERT_GOODS_CATEGORY", "MUOI", null, null)
                .add("PRESERVATION_SUBSYSTEM", "BBNTBQ", "Quy trình kiểm tra kho", null)
                .add("PRESERVATION_SUBSYSTEM", "BBBGK", "Quy trình kiểm tra kho", null);
        for (String method : new String[]{"NHAP_DTHAU", "NHAP_TTIEP", "NHAP_DCGCC", "NHAP_DCNB", "NHAP_CLKK_DK", "NHAP_CLKK_CUC",
                "NHAP_BHANH", "NHAP_SCHUA", "NHAP_KHAC"}) {
            catalog.add("METHOD_DIRECTION", method, null, "IMPORT");
        }
        for (String method : new String[]{"XUAT_XBAN", "XUAT_DCNB", "XUAT_CTRO", "XUAT_VTRO", "XUAT_BHANH", "XUAT_XKDM",
                "XUAT_SCHUA", "XUAT_TLY", "XUAT_THUY", "XUAT_HHUT", "XUAT_BKK", "XUAT_XKHAC", "XUAT_BDGIA", "XUAT_TXTH",
                "XUAT_NKH"}) {
            catalog.add("METHOD_DIRECTION", method, null, "EXPORT");
        }
        for (String[] row : StockStageSeed.ROWS) {
            catalog.add("STOCK_MOVEMENT_DOC_STAGE", row[0], row[1], row[2]);
        }
        return catalog;
    }

    public static PreservationDocConfig preservationDocConfig() {
        return new PreservationDocConfig(execConfig(), apDomain());
    }
}
