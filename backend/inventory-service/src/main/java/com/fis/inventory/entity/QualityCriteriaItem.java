package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Dòng chỉ tiêu trong bộ chỉ tiêu chất lượng (bảng QUALITY_CRITERIA_ITEM).
 * `QUALITY_INSPECTION_DETAIL.CRITERIA_ITEM_ID` trỏ về đây — tên/ĐVT/mức công bố của chỉ tiêu
 * lấy từ bản ghi này chứ không lưu lại trên dòng kết quả.
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "QUALITY_CRITERIA_ITEM")
@AllArgsConstructor
@NoArgsConstructor
public class QualityCriteriaItem {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_QUALITY_CRITERIA_ITEM")
    @SequenceGenerator(sequenceName = "SEQ_QUALITY_CRITERIA_ITEM", name = "SEQ_QUALITY_CRITERIA_ITEM", allocationSize = 1)
    @Column(name = "ITEM_ID")
    private Long itemId;

    @Column(name = "CRITERIA_SET_ID", nullable = false)
    private Long criteriaSetId;

    /** Mã chỉ tiêu trong bộ (ô "Mã chỉ tiêu" trên form). */
    @Column(name = "ITEM_CODE", length = 30, nullable = false)
    private String itemCode;

    /** FK -> REGULATION_TYPES: quy chuẩn/tiêu chuẩn áp dụng cho dòng chỉ tiêu này. */
    @Column(name = "REGULATION_TYPE_ID")
    private Long regulationTypeId;

    /** Tiêu đề nhóm hiển thị, vd "Chỉ tiêu chất lượng" / "Chỉ tiêu cảm quan". */
    @Column(name = "SECTION_TITLE", length = 255)
    private String sectionTitle;

    /**
     * Loại chỉ tiêu — mã AP_DOMAIN TYPE=INDICATOR (0/1/2; mã cũ TYPE=INDICATOR_TYPE: CAM_QUAN / KY_THUAT / HOA_LY ...).
     * Cột đổi tên 05/10 từ SECTION_TYPE; giữ tên field để không đổi hợp đồng API với FE.
     */
    @Column(name = "INDICATOR_TYPE", length = 30)
    private String sectionType;

    @Column(name = "NAME", length = 255, nullable = false)
    private String name;

    /** Mức công bố hiển thị, vd "≤ 14%" */
    @Column(name = "SPEC_VALUE", length = 60)
    private String specValue;

    @Column(name = "CONDITION", length = 60)
    private String condition;

    @Column(name = "UOM", length = 30)
    private String uom;

    @Column(name = "REQUIREMENT", length = 255)
    private String requirement;

    @Column(name = "LIMIT_1", length = 60)
    private String limit1;

    @Column(name = "LIMIT_2", length = 60)
    private String limit2;

    @Column(name = "TEST_METHOD", length = 60)
    private String testMethod;

    /** Luật chấm Đạt/Không đạt: MIN | MAX | RANGE | PM | ENUM */
    @Column(name = "RULE_TYPE", length = 10)
    private String ruleType;

    @Column(name = "RULE_MIN")
    private BigDecimal ruleMin;

    @Column(name = "RULE_MAX")
    private BigDecimal ruleMax;

    @Column(name = "RULE_VAL")
    private BigDecimal ruleVal;

    @Column(name = "RULE_BASE")
    private BigDecimal ruleBase;

    @Column(name = "RULE_TOL")
    private BigDecimal ruleTol;

    @Column(name = "NOTE", length = 255)
    private String note;

    // KHÔNG có SORT_ORDER / REGULATION_TEXT: DB đã bỏ 2 cột này (schema-oracle.sql, database-html
    // 2026-09-13). Thứ tự dòng = ITEM_ID vì lưới luôn ghi bằng delete + insert theo đúng thứ tự FE
    // gửi (sequence allocationSize = 1 nên id tăng dần). Tiêu chuẩn áp dụng CHỈ lưu khóa
    // REGULATION_TYPE_ID -> REGULATION_TYPES (chú thích cột: combobox tìm-và-chọn, không gõ tự do).

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
