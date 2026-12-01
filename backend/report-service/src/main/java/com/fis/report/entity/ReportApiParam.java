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
 * Tham số của một nguồn API (tự trích từ CONTENTS). Bảng REPORT_API_PARAM.
 */
@Getter
@Setter
@Entity
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "REPORT_API_PARAM")
public class ReportApiParam {

    @Id
    @Column(name = "REPORT_API_PARAM_ID")
    @SequenceGenerator(name = "SEQ_REPORT_API_PARAM", sequenceName = "SEQ_REPORT_API_PARAM", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_REPORT_API_PARAM")
    private Long reportApiParamId;

    @Column(name = "REPORT_API_ID")
    private Long reportApiId;

    @Column(name = "CODE", length = 50)
    private String code;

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
