package com.fis.inventory.service.impl;

import com.business.common.service.support.ApDomainCatalog;
import com.business.common.service.support.DocExecutionConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Cấu hình của Sổ theo dõi bảo quản đọc từ AP_DOMAIN (thay hằng mã chứng từ trong code):
 * <ul>
 *   <li>{@code DOC_EXECUTION_CONFIG.preservation-decision-doc-types} — loại chứng từ Quyết định nhập cho ô "Số quyết định nhập"
 *       của trang bìa sổ;</li>
 *   <li>{@code PRESERVATION_SUBSYSTEM} — {@code CODE} = loại biên bản thuộc phân hệ riêng, {@code NAME} = tên phân hệ hiển thị ở
 *       nhật ký / lịch sử; loại không khai thuộc {@value #DEFAULT_SUBSYSTEM}.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class PreservationDocConfig {

    static final String DECISION_KEY = "preservation-decision-doc-types";
    static final String SUBSYSTEM_TYPE = "PRESERVATION_SUBSYSTEM";
    static final String DEFAULT_SUBSYSTEM = "Kiểm tra chất lượng";
    /** Mã giữ chỗ khi cấu hình rỗng — IN rỗng không hợp lệ ở Oracle, mã này không loại chứng từ nào dùng. */
    static final String NO_DOC_TYPE = "-";

    private final DocExecutionConfig executionConfig;
    private final ApDomainCatalog catalog;

    /** Loại chứng từ Quyết định nhập; không bao giờ rỗng (cấu hình rỗng ⇒ một mã giữ chỗ không khớp dòng nào). */
    public List<String> decisionDocTypes() {
        List<String> types = executionConfig.list(DECISION_KEY);
        return types.isEmpty() ? List.of(NO_DOC_TYPE) : types;
    }

    /** Tên phân hệ của loại chứng từ {@code docTypeCode} (không phân biệt hoa/thường). */
    public String subsystemOf(String docTypeCode) {
        if (docTypeCode == null) {
            return DEFAULT_SUBSYSTEM;
        }
        String code = docTypeCode.trim();
        return catalog.entries(SUBSYSTEM_TYPE).stream()
                .filter(e -> e.code().equalsIgnoreCase(code) && e.name() != null && !e.name().isBlank())
                .map(e -> e.name().trim()).findFirst().orElse(DEFAULT_SUBSYSTEM);
    }
}
