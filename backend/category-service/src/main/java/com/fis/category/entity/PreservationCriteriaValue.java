package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * Giá trị chọn của chỉ tiêu kiểu danh sách — ánh xạ bảng PRESERVATION_CRITERIA_VALUE.
 * Chỉ dùng khi {@link PreservationCriteria#getDataType()} thuộc DROPDOWN/MULTISELECT/CHECKLIST.
 *
 * @author system
 * @since 2026-09-08
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "PRESERVATION_CRITERIA_VALUE")
@AllArgsConstructor
@NoArgsConstructor
public class PreservationCriteriaValue {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_PRESERVATION_CRITERIA_VALUE")
    @SequenceGenerator(sequenceName = "SEQ_PRESERVATION_CRITERIA_VALUE", name = "SEQ_PRESERVATION_CRITERIA_VALUE", allocationSize = 1)
    @Column(name = "VALUE_ID")
    private Long id;

    @Column(name = "CRITERIA_ID", nullable = false)
    private Long criteriaId;

    @Column(name = "VALUE_CODE", length = 100, nullable = false)
    private String valueCode;

    @Column(name = "VALUE_LABEL", length = 100, nullable = false)
    private String valueLabel;

    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

    @Column(name = "STATUS")
    private Integer status;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
