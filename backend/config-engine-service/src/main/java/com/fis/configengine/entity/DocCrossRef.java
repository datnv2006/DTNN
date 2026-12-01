package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Liên kết chéo giữa 2 chứng từ (bảng DOC_CROSS_REF).
 *
 * Vd: Bảng kê cân hàng tham chiếu Phiếu nhập kho (`LINK_TYPE=VOUCHER`), Biên bản nhập đầy kho
 * tham chiếu Bảng kê / Phiếu KTCL. Cho phép trỏ bằng ID (`LINK_DOC_HEADER_ID`) hoặc chỉ bằng số
 * hiệu (`LINK_DOC_NO`) khi chứng từ đích chưa được nhập vào hệ thống.
 *
 * <p>2026-09-22: DDL bỏ khoá đa hình `FROM_TABLE`/`TO_TABLE` — mô hình chứng từ động chỉ còn một
 * bảng chứng từ là `DOC_HEADER` nên 2 đầu liên kết đều là `DOC_HEADER_ID`.</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_CROSS_REF")
@AllArgsConstructor
@NoArgsConstructor
public class DocCrossRef {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_CROSS_REF")
    @SequenceGenerator(sequenceName = "SEQ_DOC_CROSS_REF", name = "SEQ_DOC_CROSS_REF", allocationSize = 1)
    @Column(name = "CROSS_REF_ID")
    private Long crossRefId;

    /** Chứng từ NGUỒN. */
    @Column(name = "DOC_HEADER_ID", nullable = false)
    private Long docHeaderId;

    /** Chứng từ ĐÍCH — null khi chứng từ đích chưa có trong hệ thống, lúc đó chỉ có LINK_DOC_NO. */
    @Column(name = "LINK_DOC_HEADER_ID")
    private Long linkDocHeaderId;

    /** Số hiệu chứng từ đích — dùng khi chỉ có số, chưa có bản ghi. */
    @Column(name = "LINK_DOC_NO", length = 50)
    private String linkDocNo;

    @Column(name = "LINK_DOC_DATE")
    private java.time.LocalDate linkDocDate;

    /** VOUCHER · TALLY_SHEET · QUALITY_INSPECTION · SHIPPING_MINUTES · REF_DECISION… */
    @Column(name = "LINK_TYPE", length = 30)
    private String linkType;

    /** Thứ tự liên kết trong cùng LINK_TYPE. */
    @Column(name = "SEQ_NO")
    private Integer seqNo;

    @Column(name = "NOTE", length = 500)
    private String note;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
