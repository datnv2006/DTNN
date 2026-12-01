package com.fis.category.entity;

import org.hibernate.annotations.Formula;
import com.fis.category.enums.StandardType;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Danh mục QCVN - TCVN ánh xạ bảng REGULATION_TYPE - PK định danh (tự sinh QCVN_XXXX)
 */

@Getter
@Setter
@Entity
@Builder
@Table(name = "REGULATION_TYPES")
@AllArgsConstructor
@NoArgsConstructor
public class RegulationType {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_REGULATION_TYPES")
    @SequenceGenerator(sequenceName = "SEQ_REGULATION_TYPES", name = "SEQ_REGULATION_TYPES", allocationSize = 1)
    @Column(name = "REGULATION_TYPE_ID")
    private Long id;

    @Column(name = "DOC_CODE", unique = true)
    private String docCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "STANDARD_TYPE")
    private StandardType standardType;

    @Column(name = "STANDARD_TYPE_OTHER")
    private String standardTypeOther;

    @Column(name = "SYMBOL")
    private String symbol;

    @Column(name = "DOC_NAME")
    private String docName;

    /**
     * Loai hang ap dung — CHI DOC, suy tu GOODS_CATEGORY_ID.
     * Cot REGULATION_TYPES.GOODS_CLASS_NAME da BO khoi DB 2026-09-09 (buoc 5). Giu truong nay de hop dong REST
     * khong doi: FE Angular man Danh muc QCVN/TCVN dang doc/gui field nay.
     * Ghi thi set goodsCategoryId, KHONG set truong nay (Hibernate bo qua).
     */
    @Formula("(SELECT CASE WHEN gc.CATEGORY_CODE IS NOT NULL AND gc.CATEGORY_NAME IS NOT NULL THEN gc.CATEGORY_CODE || ' \u2013 ' || gc.CATEGORY_NAME ELSE gc.CATEGORY_NAME END FROM GOODS_CATEGORY gc WHERE gc.GOODS_CATEGORY_ID = {alias}.GOODS_CATEGORY_ID)")
    private String goodClassName;

    /**
     * Loai hang hoa -> GOODS_CATEGORY.GOODS_CATEGORY_ID (them 2026-09-08).
     * THAY cho cot chuoi REGULATION_TYPES.GOODS_CLASS_NAME: tham chieu bang ten da hong that (19/32 dong mo coi tren DB test,
     * gia tri lan slug / ten / van ban tu do). Chi index IX_, khong FK cung - luat du an.
     * Cot chuoi con giu tam de FE cu van gui duoc; bo o buoc 5 khi FE bind ID xong.
     */
    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;

    @Column(name = "ISSUER_CODE")
    private String issuerCode;

    @Column(name = "ISSUED_DATE")
    private LocalDateTime issuedDate;

    @Column(name = "EFFECTIVE_DATE")
    private LocalDateTime effectiveDate;

    @Column(name = "CIRCULAR_NO")
    private String circularNo;

    @Column(name = "CIRCULAR_EFFECTIVE_DATE")
    private LocalDateTime circularEffectiveDate;

    @Column(name = "CIRCULAR_ISSUER_CODE")
    private String circularIssuerCode;

    @Column(name = "NOTE")
    private String note;

    @Column(name = "STATUS")
    private Integer status;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "CREATED_BY")
    private String createdBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

    @Column(name = "UPDATED_BY")
    private String updatedBy;

}
