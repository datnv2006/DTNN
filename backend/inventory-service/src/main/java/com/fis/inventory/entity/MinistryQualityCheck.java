package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Builder
@Table(name = "MINISTRY_QUALITY_CHECK")
@AllArgsConstructor
@NoArgsConstructor
public class MinistryQualityCheck {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_MINISTRY_QUALITY_CHECK")
    @SequenceGenerator(sequenceName = "SEQ_MINISTRY_QUALITY_CHECK", name = "SEQ_MINISTRY_QUALITY_CHECK", allocationSize = 1)
    @Column(name = "CHECK_ID")
    private Long checkId;

    /** Hàng -> GOODS.GOODS_ID. */
    @Column(name = "GOODS_ID")
    private Long goodsId;

    @Column(name = "WAREHOUSE_ID")
    private Long warehouseId;

    /** Mã loại kiểm tra chất lượng thuộc AP_DOMAIN.TYPE=INS_TYPE. */
    @Column(name = "INSPECTION_KIND", length = 30)
    private String inspectionKind;

    @Column(name = "CHECK_DATE")
    private LocalDate checkDate;

    @Column(name = "INSPECTOR_NAME", length = 300)
    private String inspectorName;

    @Column(name = "MINUTES_NO", length = 300)
    private String minutesNo;

    /** PASS / FAIL */
    @Column(name = "CHECK_RESULT", length = 10)
    private String checkResult;

    /** Mô tả trạng thái — **bắt buộc khi `FAIL`**, `NULL` khi `PASS` (theo form; file mẫu import ghi bắt buộc mọi dòng — X154)*/
    @Column(name = "STATUS_DESC", length = 1000)
    private String statusDesc;

    @Column(name = "NOTE", length = 1000)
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
