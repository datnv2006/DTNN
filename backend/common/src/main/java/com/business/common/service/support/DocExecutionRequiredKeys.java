package com.business.common.service.support;

import java.util.List;

/**
 * Khoá {@code DOC_EXECUTION_CONFIG} mà MỘT service bắt buộc có. Mỗi service khai 1 bean cài interface này; thiếu khoá thì
 * {@link DocExecutionConfigHealth} báo DOWN (readiness) và log ERROR lúc khởi động. Service không khai bean thì chỉ kiểm khoá
 * sai định dạng. {@link #apDomainTypes()} khai thêm các TYPE AP_DOMAIN bắt buộc có dòng.
 */
public interface DocExecutionRequiredKeys {

    List<String> keys();

    /** Các {@code TYPE} AP_DOMAIN phải có ít nhất 1 dòng hiệu lực (thiếu ⇒ luật tương ứng chạy không đúng, không có mặc định). */
    default List<String> apDomainTypes() {
        return List.of();
    }
}
