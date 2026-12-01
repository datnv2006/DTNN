package com.business.common.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author system
 * @since 2025-01-30
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ApDomainFilterRequest {

    private String type;
    private String code;
    private String name;
    private Integer status;

    /**
     * Tìm nhanh — quét GỘP {@code CODE} và {@code NAME} bằng OR
     * (Rule/frontend-angular.md §11.6 · §11.10: ô "Tìm nhanh" của màn danh sách).
     *
     * <p>Khác hẳn 4 trường trên: chúng ghép với nhau bằng AND (lọc nâng cao). Trước khi có trường
     * này FE không cách nào làm ô tìm nhanh — đẩy 1 từ khoá vào cả {@code code} lẫn {@code name}
     * thì thành AND, phải khớp CẢ HAI mới ra dòng.</p>
     *
     * <p>Vẫn AND với các trường còn lại: gõ tìm nhanh trong khi đang mở lọc nâng cao thì 2 điều
     * kiện cùng có hiệu lực.</p>
     */
    private String keyword;
}
