package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Payload tạo khách hàng dùng để test tích hợp qua fis-integration → Mountebank.
 * Nhiều trường (field của "mình"), được ánh xạ sang field bên thứ 3 qua requestTemplate.
 *
 * @author system
 * @since 2026-07-22
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TestHubCustomerRequest {

    /** Mã khách hàng nội bộ → customerCode. */
    private String code;
    /** Họ tên → fullName. */
    private String name;
    /** Ngày sinh (yyyy-MM-dd) → dateOfBirth. */
    private String dob;
    /** MALE | FEMALE | OTHER → gender. */
    private String gender;
    private String email;
    private String phone;
    /** Số CCCD/CMND → idNumber. */
    private String idNo;
    /** PAYMENT | SAVING | ... → accountType. */
    private String accountType;
    /** Số dư mở tài khoản → initialBalance. */
    private BigDecimal balance;
    /** VND | USD | ... → currency. */
    private String currency;
}
