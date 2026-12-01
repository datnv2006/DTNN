package com.business.common.entity;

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
 * ĐỒNG BỘ địa bàn / đơn vị hành chính (bảng {@code SYNC_AREA}).
 *
 * @author system
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "SYNC_AREA")
@AllArgsConstructor
@NoArgsConstructor
public class SyncArea {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_SYNC_AREA")
    @SequenceGenerator(sequenceName = "SEQ_SYNC_AREA", name = "SEQ_SYNC_AREA", allocationSize = 1)
    @Column(name = "AREA_ID")
    private Long areaId;

    /** Mã địa bàn — khoá đối soát khi đồng bộ lại (UNIQUE). */
    @Column(name = "CODE", length = 20, nullable = false, unique = true)
    private String code;

    /** Tên địa bàn. */
    @Column(name = "NAME", length = 255, nullable = false)
    private String name;

    /** Địa bàn cha {@code -> SYNC_AREA.AREA_ID} (tự tham chiếu, cây hành chính). */
    @Column(name = "PARENT_ID")
    private Long parentId;

    /**
     * Cấp hành chính ({@code TINH} / {@code XA} — tạm thời).
     */
    @Column(name = "AREA_LEVEL", length = 20)
    private String areaLevel;

    /** Thứ tự hiển thị. */
    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

    /** Lần đồng bộ gần nhất. */
    @Column(name = "SYNCED_AT")
    private LocalDateTime syncedAt;

    /** Hiệu lực 1 / Hết hiệu lực 0 (CHECK IN (0,1)). */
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
