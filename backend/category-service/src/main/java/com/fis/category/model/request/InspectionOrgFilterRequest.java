package com.fis.category.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Bộ lọc tìm kiếm Tổ chức đánh giá sự phù hợp.
 *
 * <p>{@code keyword} = ô tìm nhanh (Mã số thuế / Tên tổ chức / Tên viết tắt). Các trường còn lại thuộc
 * Lọc nâng cao và ghép AND. Trường ngày là khoảng Từ ngày – Đến ngày, biên đóng (bao gồm cả hai đầu).</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class InspectionOrgFilterRequest {

    private String keyword;

    private String shortName;
    /** Một mã loại (AP_DOMAIN ORGANIZATION_TYPE); khớp khi tổ chức CHỨA loại này. */
    private String orgType;
    private String representative;
    private String representativeIdNo;
    private String province;
    private String ward;
    private String registrationNo;
    private String phone;
    private String email;

    private LocalDate registrationEffectiveFrom;
    private LocalDate registrationEffectiveTo;
    private LocalDate registrationExpiryFrom;
    private LocalDate registrationExpiryTo;
    private LocalDate foundedFrom;
    private LocalDate foundedTo;
    private LocalDate updatedFrom;
    private LocalDate updatedTo;

    private String updatedBy;
    private Integer status;
}
