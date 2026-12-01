package com.fis.configengine.service.impl;

import com.business.common.service.support.ApDomainCatalog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** {@link ApDomainCatalog} cho test: dòng danh mục đặt tay theo TYPE, không cần CSDL. */
public final class TestApDomain extends ApDomainCatalog {

    private final Map<String, List<Entry>> data = new HashMap<>();

    public TestApDomain() {
        super(null);
    }

    public TestApDomain add(String type, String code, String name, String value) {
        data.computeIfAbsent(type, t -> new ArrayList<>()).add(new Entry(code, name, value));
        return this;
    }

    @Override
    public List<Entry> entries(String type) {
        return data.getOrDefault(type, List.of());
    }

    /** Hình thức xuất đi rồi về đã seed cho DEV. */
    public static TestApDomain withServiceMethods() {
        return new TestApDomain().add("EXPORT_SERVICE_METHOD", "XUAT_BHANH", null, null)
                .add("EXPORT_SERVICE_METHOD", "XUAT_SCHUA", null, null);
    }

    /** Loại / nhãn kiểm kê đã seed cho DEV (IMPORT_STOCKTAKE_*). */
    public static TestApDomain withStocktake() {
        return new TestApDomain()
                .add("IMPORT_STOCKTAKE_DOC_TYPE", "BBKK", "Biên bản kiểm kê", "STOCKTAKE_RESULT")
                .add("IMPORT_STOCKTAKE_INSPECTION_KIND", "KK_CUC", null, "QĐ kiểm kê từ Cục")
                .add("IMPORT_STOCKTAKE_INSPECTION_KIND", "KK_DKDX", null, "QĐ kiểm kê định kỳ/đột xuất")
                .add("IMPORT_STOCKTAKE_RESOLUTION_KIND", "XLCL", null,
                        "QĐ xử lý chênh lệch kiểm kê,Quyết định xử lý chênh lệch kiểm kê");
    }
}
