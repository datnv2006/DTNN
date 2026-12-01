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
import lombok.Setter;

/**
 * Ánh xạ tham số con → cha cho SQL/REST động (refresh-by). Bảng REPORT_PARAMETER_CONFIG.
 * type: 1 = giá trị cố định, 0 = map tới tham số khác trong báo cáo.
 */
@Getter
@Setter
@Entity
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "REPORT_PARAMETER_CONFIG")
public class ReportParameterConfig {

    @Id
    @Column(name = "REPORT_PARAMETER_CONFIG_ID")
    @SequenceGenerator(name = "SEQ_REPORT_PARAMETER_CONFIG", sequenceName = "SEQ_REPORT_PARAMETER_CONFIG", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_REPORT_PARAMETER_CONFIG")
    private Long reportParameterConfigId;

    @Column(name = "REPORT_PARAMETER_ID")
    private Long reportParameterId;

    @Column(name = "CODE", length = 50)
    private String code;

    @Column(name = "TYPE")
    private Integer type;

    @Column(name = "CONFIG_VALUE", length = 250)
    private String value;

    @Column(name = "STATUS")
    private Integer status;
}
