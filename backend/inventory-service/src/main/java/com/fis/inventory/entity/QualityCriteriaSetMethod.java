package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Hình thức bảo quản áp dụng cho một bộ chỉ tiêu (bảng QUALITY_CRITERIA_SET_METHOD).
 *
 * <p>Một bộ chỉ tiêu kho có thể áp cho nhiều hình thức bảo quản (đổ rời, đóng bao, kín bổ sung
 * khí N2…) nên tách bảng con thay vì nhồi chuỗi phân tách dấu phẩy vào QUALITY_CRITERIA_SET.
 * Chỉ nhóm CRITERIA_GROUP = KHO dùng bảng này.</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "QUALITY_CRITERIA_SET_METHOD")
@AllArgsConstructor
@NoArgsConstructor
public class QualityCriteriaSetMethod {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_QUALITY_CRITERIA_SET_METHOD")
    @SequenceGenerator(
            sequenceName = "SEQ_QUALITY_CRITERIA_SET_METHOD",
            name = "SEQ_QUALITY_CRITERIA_SET_METHOD",
            allocationSize = 1)
    @Column(name = "SET_METHOD_ID")
    private Long setMethodId;

    /** FK -> QUALITY_CRITERIA_SET.CRITERIA_SET_ID (raw id, không @ManyToOne — luật dự án §6). */
    @Column(name = "CRITERIA_SET_ID", nullable = false)
    private Long criteriaSetId;

    /** Mã hình thức bảo quản, duy nhất trong một bộ (UK_QUALITY_CRITERIA_SET_METHOD_1). */
    @Column(name = "METHOD_NAME", length = 255, nullable = false)
    private String methodName;

    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
