package com.fis.inventory.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Danh mục QCVN - TCVN (bảng REGULATION_TYPES) — bản CHỈ ĐỌC, giống cách {@link Goods} đang giữ.
 *
 * <p>Dùng để tự điền "Văn bản pháp lý" của bộ chỉ tiêu kho theo trường "Quy chuẩn, tiêu chuẩn"
 * ({@code GOODS.REGULATION_TYPE_ID}) của mặt hàng. CRUD thuộc {@code category-service}; ở đây chỉ map các cột cần đọc
 * nên không có sequence và không được ghi qua entity này.</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "REGULATION_TYPES")
@AllArgsConstructor
@NoArgsConstructor
public class RegulationType {

    @Id
    @Column(name = "REGULATION_TYPE_ID")
    private Long id;

    @Column(name = "DOC_CODE")
    private String docCode;

    /** Số/Ký hiệu văn bản — chính là nhãn người dùng chọn ở ô "Tiêu chuẩn áp dụng". */
    @Column(name = "SYMBOL")
    private String symbol;

    @Column(name = "DOC_NAME")
    private String docName;
}
