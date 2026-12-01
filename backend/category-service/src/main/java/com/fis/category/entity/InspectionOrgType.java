package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Loại tổ chức của tổ chức đánh giá sự phù hợp (bảng INSPECTION_ORG_TYPE, N-N cho ô multiselect).
 * Mã loại lấy từ AP_DOMAIN TYPE=ORGANIZATION_TYPE: 0 Thử nghiệm / 1 Giám định / 2 Kiểm định / 3 Hiệu chuẩn / 4 Khác.
 * Không FK cứng tới INSPECTION_ORG (quy ước dự án) — xóa con phải làm tường minh.
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "INSPECTION_ORG_TYPE")
@AllArgsConstructor
@NoArgsConstructor
public class InspectionOrgType {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_INSPECTION_ORG_TYPE")
    @SequenceGenerator(sequenceName = "SEQ_INSPECTION_ORG_TYPE", name = "SEQ_INSPECTION_ORG_TYPE", allocationSize = 1)
    @Column(name = "INSPECTION_ORG_TYPE_ID")
    private Long id;

    @Column(name = "INSPECTION_ORG_ID", nullable = false)
    private Long inspectionOrgId;

    @Column(name = "ORG_TYPE", length = 30, nullable = false)
    private String orgType;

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
