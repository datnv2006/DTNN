package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Giá trị một cột người dùng nhập của {@link QualityMonthlyResult} (bảng QUALITY_MONTHLY_RESULT_VALUE, khuôn khoá-giá
 * trị như DOC_ATTR): mẫu mới thêm cột không cần DDL. Cột tự tính KHÔNG lưu.
 *
 * <p>{@code VALUE}: số dùng dấu CHẤM thập phân (để {@code TO_NUMBER} không phụ thuộc NLS); mã cảm quan / Kết luận là
 * {@code '0'} / {@code '1'}; chữ ≤ 100 ký tự.</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "QUALITY_MONTHLY_RESULT_VALUE")
@AllArgsConstructor
@NoArgsConstructor
public class QualityMonthlyResultValue {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_QUALITY_MONTHLY_RESULT_VALUE")
    @SequenceGenerator(sequenceName = "SEQ_QUALITY_MONTHLY_RESULT_VALUE", name = "SEQ_QUALITY_MONTHLY_RESULT_VALUE",
            allocationSize = 1)
    @Column(name = "VALUE_ID")
    private Long id;

    @Column(name = "RESULT_ID", nullable = false)
    private Long resultId;

    /** Mã cột của mẫu (QTY_N2, MOISTURE, COLOR_TASTE_CODE…). */
    @Column(name = "COL_CODE", length = 50, nullable = false)
    private String colCode;

    @Column(name = "VALUE", length = 300)
    private String value;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
