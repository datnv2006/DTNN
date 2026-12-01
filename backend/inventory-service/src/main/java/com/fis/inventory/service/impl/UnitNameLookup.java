package com.fis.inventory.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Tra tên đơn vị tính theo MÃ {@code AP_DOMAIN TYPE='UNIT'} — ĐVT toàn hệ lưu mã ({@code GOODS.UOM},
 * {@code STOCK_LEDGER.UOM}...), hiển thị / in / xuất Excel bằng tên. Mỗi lần xử lý nạp MỘT lần ({@link #names()}).
 */
@Component
@RequiredArgsConstructor
public class UnitNameLookup {

    public static final String UNIT_TYPE = "UNIT";

    private final ApDomainRepository apDomainRepository;

    /** {mã → tên} của các đơn vị còn hiệu lực. */
    public Map<String, String> names() {
        Map<String, String> names = new HashMap<>();
        for (ApDomain row : apDomainRepository.findByTypeActive(UNIT_TYPE)) {
            if (row.getCode() != null && row.getName() != null && !row.getName().isBlank()) {
                names.putIfAbsent(row.getCode().trim(), row.getName().trim());
            }
        }
        return names;
    }

    /** Tên theo mã; chưa khai trong danh mục thì giữ nguyên mã; mã trống → null. */
    public static String name(Map<String, String> names, String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String trimmed = code.trim();
        return names.getOrDefault(trimmed, trimmed);
    }
}
