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
 * Template biến thể của một báo cáo (chọn theo scriptApply MVEL lúc thực thi). Bảng REPORT_TEMPLATE.
 */
@Getter
@Setter
@Entity
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "REPORT_TEMPLATE")
public class ReportTemplate {

    @Id
    @Column(name = "REPORT_TEMPLATE_ID")
    @SequenceGenerator(name = "SEQ_REPORT_TEMPLATE", sequenceName = "SEQ_REPORT_TEMPLATE", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_REPORT_TEMPLATE")
    private Long reportTemplateId;

    /** Báo cáo cha (REPORT_CONFIG.REPORT_CONFIG_ID). */
    @Column(name = "REPORT_CONFIG_ID")
    private Long reportConfigId;

    @Column(name = "NAME", length = 250)
    private String name;

    /** Script MVEL quyết định dùng template này (trả "1" = áp dụng). */
    @Column(name = "SCRIPT_APPLY", length = 4000)
    private String scriptApply;

    /** Object key của JRXML trên storage (thay cho CLOB). */
    @Column(name = "TEMPLATE_OBJECT_KEY", length = 500)
    private String templateObjectKey;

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
