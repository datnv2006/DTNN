package com.fis.category.config;

import com.business.common.service.support.DocExecutionRequiredKeys;
import com.business.common.service.support.EquipmentGoodsCategories;
import org.springframework.stereotype.Component;

import java.util.List;

/** Cấu hình category-service đọc từ AP_DOMAIN — thiếu ⇒ health readiness DOWN (xem {@code DocExecutionConfigHealth}). */
@Component
public class CategoryRequiredKeys implements DocExecutionRequiredKeys {

    /** Khoá DOC_EXECUTION_CONFIG: API Liên danh (tồn theo lô, xuất cấp). */
    public static final List<String> REQUIRED_KEYS = List.of("export-issue-doc-types", "partner-export-decision-doc-types",
            "partner-import-decision-doc-types");

    @Override
    public List<String> keys() {
        return REQUIRED_KEYS;
    }

    @Override
    public List<String> apDomainTypes() {
        return List.of(EquipmentGoodsCategories.TYPE);
    }
}
