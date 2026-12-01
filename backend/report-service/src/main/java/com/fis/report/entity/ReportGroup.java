package com.fis.report.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import lombok.Setter;

/**
 * Nhóm báo cáo. Giữ nguyên cấu trúc bảng REPORT_GROUP của bộ tham khảo để tương thích dữ liệu.
 */
@Getter
@Setter
@Entity
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "REPORT_GROUP")
public class ReportGroup {

    @Id
    @Column(name = "REPORT_GROUP_ID")
    @SequenceGenerator(name = "SEQ_REPORT_GROUP", sequenceName = "SEQ_REPORT_GROUP", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_REPORT_GROUP")
    private Long reportGroupId;

    @Column(name = "CODE", length = 50)
    private String code;

    @Column(name = "NAME", length = 250)
    private String name;

    @Column(name = "DESCRIPTION", length = 500)
    private String description;

    /** Nhóm cha (self-reference) cho phân cấp nhiều tầng; null = nhóm gốc. */
    @Column(name = "PARENT_ID")
    private Long parentId;

    /** 1 = hoạt động, 0 = ngừng. */
    @Column(name = "STATUS")
    private Integer status;

    @Column(name = "CREATED_BY", length = 100, updatable = false)
    private String createdBy;

    @Column(name = "CREATED_AT", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
