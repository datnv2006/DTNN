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
 * ĐỒNG BỘ chức vụ (bảng {@code SYNC_POSITION}).
 *
 * @author system
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "SYNC_POSITION")
@AllArgsConstructor
@NoArgsConstructor
public class SyncPosition {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_SYNC_POSITION")
    @SequenceGenerator(sequenceName = "SEQ_SYNC_POSITION", name = "SEQ_SYNC_POSITION", allocationSize = 1)
    @Column(name = "POSITION_ID")
    private Long positionId;

    @Column(name = "CODE", length = 30, nullable = false, unique = true)
    private String code;

    /** Tên chức vụ (ô Chức vụ của người báo cáo/chứng từ). */
    @Column(name = "NAME", length = 150, nullable = false)
    private String name;

    /** Vai ký mặc định — cùng bộ giá trị {@code DOC_SIGNATURE.SIGN_ROLE}. */
    @Column(name = "SIGN_ROLE", length = 30)
    private String signRole;

    /** Nhóm chức vụ (tạm: LANH_DAO / KE_TOAN / KHO / KY_THUAT / KHAC). */
    @Column(name = "POSITION_GROUP", length = 30)
    private String positionGroup;

    @Column(name = "SORT_ORDER")
    private Long sortOrder;

    /** Đơn vị có chức vụ này -> {@code SYNC_ORG_UNIT.ORG_UNIT_ID}; {@code null} = dùng chung mọi đơn vị. */
    @Column(name = "ORG_UNIT_ID")
    private Long orgUnitId;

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
