package com.fis.configengine.service.impl;

import com.business.common.service.support.ApDomainCatalog;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Hình thức xuất "đi rồi về" (bảo hành, sửa chữa): serial giữ dòng chi tiết, chỉ đổi tình trạng
 * (database-design.md §STOCK_INVENTORY). Mã hình thức khai ở AP_DOMAIN {@code EXPORT_SERVICE_METHOD}
 * (CODE = mã hình thức, STATUS = 1) — dùng chung cho ghi sổ kho và chốt serial.
 */
@Component
@RequiredArgsConstructor
public class ExportServiceMethods {

    static final String TYPE = "EXPORT_SERVICE_METHOD";

    private final ApDomainCatalog catalog;

    /** Hình thức {@code method} là xuất đi rồi về. */
    public boolean isService(String method) {
        return method != null && catalog.codes(TYPE).contains(method.trim().toUpperCase(Locale.ROOT));
    }
}
