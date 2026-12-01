package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;


@Getter
@Setter
@Entity
@Builder
@Table(name = "RESERVE_STRATEGY")
@AllArgsConstructor
@NoArgsConstructor
public class Strategic {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_RESERVE_STRATEGY")
    @SequenceGenerator(sequenceName = "SEQ_RESERVE_STRATEGY", name = "SEQ_RESERVE_STRATEGY", allocationSize = 1)
    @Column(name = "STRATEGY_ID")
    private Long strategicId;

    @Column(name = "STRATEGY_CODE", length = 30, nullable = false)
    private String code;

    @Column(name = "STRATEGY_NAME", length = 255, nullable = false)
    private String name;

    /** Loại hàng hóa — raw id tham chiếu GOODS_CATEGORY_ID (bắt buộc). */
    @Column(name = "GOODS_CATEGORY_ID")
    private Long categoryCode;

    /** Tên hàng hóa — raw id tham chiếu GOODS (bắt buộc). */
    @Column(name = "GOODS_ID")
    private Long goodsId;

    @Column(name = "PLAN_YEAR", length = 4, nullable = false)
    private Integer planningYear;

    @Column(name = "VALID_FROM", nullable = false)
    private LocalDate startingFrom;

    @Column(name = "VALID_TO", nullable = false)
    private LocalDate startingTo;

    /** Đơn vị phụ trách — raw id tham chiếu WAREHOUSE (bắt buộc). */
    @Column(name = "RESPONSIBLE_UNIT_ID")
    private Long responsibleUnit;

    @Column(name = "TARGET_VOLUME",precision = 18, scale = 2)
    private BigDecimal reserveTarget;

    @Lob
    @Column(name = "CONTENT")
    private String content;

    @Column(name = "STATUS",length = 1)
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
