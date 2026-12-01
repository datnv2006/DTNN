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
 * ĐỒNG BỘ quyết định do cấp trên ban hành (bảng {@code SYNC_DECISION}).
 *
 * @author system
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "SYNC_DECISION")
@AllArgsConstructor
@NoArgsConstructor
public class SyncDecision {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_SYNC_DECISION")
    @SequenceGenerator(sequenceName = "SEQ_SYNC_DECISION", name = "SEQ_SYNC_DECISION", allocationSize = 1)
    @Column(name = "DECISION_ID")
    private Long decisionId;

    /** Loại quyết định ({@code XUAT_CAP}/{@code XUAT_BAN}/{@code NHAP_DAU_THAU}/{@code KHAC}). */
    @Column(name = "DECISION_TYPE", length = 20, nullable = false)
    private String decisionType;

    /** Số quyết định — cùng {@code DECISION_TYPE} tạo thành khoá đối soát (UNIQUE). */
    @Column(name = "DECISION_NO", length = 50, nullable = false)
    private String decisionNo;

    /** Ngày ban hành. */
    @Column(name = "ISSUE_DATE")
    private LocalDateTime issueDate;

    /**
     * Đơn vị ban hành {@code -> SYNC_ORG_UNIT.ORG_UNIT_ID}.
     * <p>{@code null} khi đơn vị ban hành nằm ngoài bộ máy đã đồng bộ (Bộ, Chính phủ...).
     * Luôn có {@link #issueOrgName} để in chứng từ.</p>
     */
    @Column(name = "ISSUE_ORG_UNIT_ID")
    private Long issueOrgUnitId;

    /** Tên đơn vị ban hành ĐÚNG NHƯ bên nguồn trả — luôn có, kể cả khi {@code ISSUE_ORG_UNIT_ID NULL}. */
    @Column(name = "ISSUE_ORG_NAME", length = 255)
    private String issueOrgName;

    /** Trích yếu. */
    @Column(name = "SUMMARY", length = 2000)
    private String summary;

    /** Cấp ban hành — tên {@code AP_DOMAIN TYPE='ORG_LEVEL'} (Cấp Nhà Nước · Cấp Bộ · Cấp Cục · Cấp Chi Cục). */
    @Column(name = "ISSUER_LEVEL", length = 20)
    private String issuerLevel;

    /** Thời gian thực hiện — từ ngày. */
    @Column(name = "EXEC_FROM_DATE")
    private LocalDateTime execFromDate;

    /** Thời gian thực hiện — đến ngày ({@code null} với quyết định không có mốc kết thúc, vd xuất hao hụt). */
    @Column(name = "EXEC_TO_DATE")
    private LocalDateTime execToDate;

    /** Lần đồng bộ gần nhất. */
    @Column(name = "SYNCED_AT")
    private LocalDateTime syncedAt;

    /** Hiệu lực 1 / Hết hiệu lực 0 — bên nguồn thu hồi/huỷ thì đặt 0, KHÔNG xoá dòng (CHECK IN (0,1)). */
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