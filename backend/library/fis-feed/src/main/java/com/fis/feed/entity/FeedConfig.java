package com.fis.feed.entity;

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
 * Cấu hình một luồng đẩy dữ liệu sang Kho dữ liệu dùng chung: nguồn nào → bảng Kho nào → topic nào.
 * Ánh xạ đủ mọi cột của {@code FEED_CONFIG} (spec chốt 02/11/2026 §1). Các trường của bản tin khai ở
 * {@link FeedField}; hai bảng KHÔNG có khoá ngoại (liên kết lỏng theo {@code FEED_CONFIG_ID}).
 */
@Getter
@Setter
@Builder
@Entity
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "FEED_CONFIG")
public class FeedConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_FEED_CONFIG")
    @SequenceGenerator(name = "SEQ_FEED_CONFIG", sequenceName = "SEQ_FEED_CONFIG", allocationSize = 1)
    @Column(name = "FEED_CONFIG_ID")
    private Long id;

    /** {@code DOC} chứng từ động · {@code TABLE} bảng thường · {@code REPORT} bản báo cáo đã lập. */
    @Column(name = "SOURCE_KIND", length = 20, nullable = false)
    private String sourceKind;

    /** DOC: {@code DOC_TYPE.DOC_TYPE_CODE} · TABLE: tên bảng vật lý HOA · REPORT: {@code REPORT_CONFIG.CODE}. */
    @Column(name = "SOURCE_REF", length = 100, nullable = false)
    private String sourceRef;

    /** Cột của bảng gốc dùng lọc bản ghi nguồn (kèm {@link #filterValues}). */
    @Column(name = "FILTER_COLUMN", length = 60)
    private String filterColumn;

    /** Giá trị lọc cách nhau dấu phẩy, so {@code IN} bằng bind. */
    @Column(name = "FILTER_VALUES", length = 500)
    private String filterValues;

    /** Tên bảng phía Kho = trường {@code bang} của bản tin. */
    @Column(name = "TARGET_TABLE", length = 100, nullable = false)
    private String targetTable;

    /** Trường {@code ma_nguon} của bản tin. */
    @Column(name = "SOURCE_CODE", length = 30, nullable = false)
    private String sourceCode;

    /** Trường {@code phien_ban} của bản tin. */
    @Column(name = "SCHEMA_VERSION", length = 20, nullable = false)
    private String schemaVersion;

    /** Tên kết nối {@code messaging.kafka.<name>}. */
    @Column(name = "CONNECTION_NAME", length = 50, nullable = false)
    private String connectionName;

    /** Kiểu tên khoá của bản tin: {@code EN_CAMEL} (mặc định, §10) · {@code SNAKE} (so_phieu) · {@code CAMEL} (soPhieu). Java đặt mặc định vì Hibernate chèn NULL tường minh. */
    @Builder.Default
    @Column(name = "KEY_STYLE", length = 10, nullable = false)
    private String keyStyle = "EN_CAMEL";

    @Column(name = "TOPIC", length = 249, nullable = false)
    private String topic;

    @Column(name = "NOTE", length = 1000)
    private String note;

    /** 1 bật · 0 tắt. */
    @Column(name = "STATUS", nullable = false)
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
