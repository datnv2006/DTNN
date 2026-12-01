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
 * Một trường (hoặc một mảng) của bản tin thuộc {@link FeedConfig}. Ánh xạ đủ mọi cột của {@code FEED_FIELD}.
 * {@code FEED_CONFIG_ID} là cột trần, không {@code @ManyToOne}: DB không có FK và lưu theo cả bộ.
 */
@Getter
@Setter
@Builder
@Entity
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "FEED_FIELD")
public class FeedField {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_FEED_FIELD")
    @SequenceGenerator(name = "SEQ_FEED_FIELD", sequenceName = "SEQ_FEED_FIELD", allocationSize = 1)
    @Column(name = "FEED_FIELD_ID")
    private Long id;

    @Column(name = "FEED_CONFIG_ID", nullable = false)
    private Long feedConfigId;

    /** NULL = vùng đầu. DOC: {@code DOC_TYPE_GRID.GRID_KEY}. REPORT: hằng {@code ROWS}. */
    @Column(name = "GRID_KEY", length = 60)
    private String gridKey;

    /** FIELD_KEY / tên cột nguồn. NULL khi {@code TARGET_SLOT=GRID}. */
    @Column(name = "SOURCE_REF", length = 100)
    private String sourceRef;

    /** Tên trường Kho; với GRID là tên mảng. */
    @Column(name = "TARGET_NAME", length = 100, nullable = false)
    private String targetName;

    /** {@code MAIN} phẳng ở gốc · {@code DATA} vào {@code du_lieu} · {@code GRID} mảng ở gốc. */
    @Column(name = "TARGET_SLOT", length = 10, nullable = false)
    private String targetSlot;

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
