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
 * Nguồn API cấp dữ liệu cho dropdown tham số báo cáo. Giữ cấu trúc bảng REPORT_API của bộ tham khảo.
 * type: 1 = JSON tĩnh, 2 = SQL, 3 = REST, 4 = Oracle procedure trả SYS_REFCURSOR.
 */
@Getter
@Setter
@Entity
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "REPORT_API")
public class ReportApi {

    @Id
    @Column(name = "REPORT_API_ID")
    @SequenceGenerator(name = "SEQ_REPORT_API", sequenceName = "SEQ_REPORT_API", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_REPORT_API")
    private Long reportApiId;

    @Column(name = "CODE", length = 50)
    private String code;

    @Column(name = "NAME", length = 250)
    private String name;

    @Column(name = "DESCRIPTION", length = 500)
    private String description;

    @Column(name = "STATUS")
    private Integer status;

    /** 1 = JSON, 2 = SQL, 3 = REST, 4 = Oracle procedure trả SYS_REFCURSOR. */
    @Column(name = "TYPE")
    private Integer type;

    @Column(name = "CONTENTS", length = 1000)
    private String contents;

    @Column(name = "REPORT_CONNECTION_ID")
    private Long reportConnectionId;

    @Column(name = "CREATED_BY", length = 100, updatable = false)
    private String createdBy;

    @Column(name = "CREATED_AT", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
