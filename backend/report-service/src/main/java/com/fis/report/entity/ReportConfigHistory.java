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

import java.time.LocalDateTime;

/**
 * Nhật ký thay đổi cấu hình báo cáo (snapshot bản ghi cũ trước khi cập nhật). Bảng REPORT_CONFIG_HISTORY.
 */
@Getter
@Setter
@Entity
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "REPORT_CONFIG_HISTORY")
public class ReportConfigHistory {

    @Id
    @Column(name = "REPORT_CONFIG_HISTORY_ID")
    @SequenceGenerator(name = "SEQ_REPORT_CONFIG_HISTORY", sequenceName = "SEQ_REPORT_CONFIG_HISTORY", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_REPORT_CONFIG_HISTORY")
    private Long reportConfigHistoryId;

    @Column(name = "REPORT_CONFIG_ID")
    private Long reportConfigId;

    @Column(name = "REPORT_GROUP_ID")
    private Long reportGroupId;

    @Column(name = "REPORT_CONNECTION_ID")
    private Long reportConnectionId;

    @Column(name = "CODE", length = 50)
    private String code;

    @Column(name = "NAME", length = 250)
    private String name;

    @Column(name = "DESCRIPTION", length = 500)
    private String description;

    @Column(name = "EXPORT_ONLINE")
    private Integer exportOnline;

    @Column(name = "EXPORT_OFFLINE")
    private Integer exportOffline;

    @Column(name = "STATUS")
    private Integer status;

    /** Object key JRXML tại thời điểm snapshot (thay cho CLOB). */
    @Column(name = "TEMPLATE_OBJECT_KEY", length = 500)
    private String templateObjectKey;

    @Column(name = "ISSUE_DATETIME")
    private LocalDateTime issueDatetime;

    @Column(name = "USER_NAME", length = 100)
    private String userName;

    @Column(name = "ACTION", length = 50)
    private String action;
}
