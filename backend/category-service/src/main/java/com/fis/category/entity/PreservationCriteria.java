package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Formula;
import java.time.LocalDateTime;

/**
 * Danh mục chỉ tiêu sổ bảo quản — ánh xạ bảng PRESERVATION_CRITERIA.
 * DATA_TYPE = NUMBER/TEXT/DATE/BOOL/DROPDOWN/MULTISELECT/CHECKLIST (hoặc So, Chu, Ngay, Bool, Dropdown, Multiselect, Checklist);
 * 3 kiểu danh sách khai giá trị ở {@link PreservationCriteriaValue}.
 *
 * @author system
 * @since 2026-09-08
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "PRESERVATION_CRITERIA")
@AllArgsConstructor
@NoArgsConstructor
public class PreservationCriteria {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_PRESERVATION_CRITERIA")
    @SequenceGenerator(sequenceName = "SEQ_PRESERVATION_CRITERIA", name = "SEQ_PRESERVATION_CRITERIA", allocationSize = 1)
    @Column(name = "CRITERIA_ID")
    private Long id;

    @Column(name = "CRITERIA_CODE", length = 50, nullable = false)
    private String criteriaCode;

    @Column(name = "CRITERIA_NAME", length = 100, nullable = false)
    private String criteriaName;

    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;

    @Column(name = "GOODS_ID")
    private Long goodsId;

    /**
     * Tên loại hàng hóa — CHỈ ĐỌC, suy từ GOODS_CATEGORY_ID.
     */
    @Formula("(SELECT gc.CATEGORY_NAME FROM GOODS_CATEGORY gc WHERE gc.GOODS_CATEGORY_ID = {alias}.GOODS_CATEGORY_ID)")
    private String goodsClassName;

    /**
     * Tên hàng hóa — CHỈ ĐỌC, suy từ GOODS_ID.
     */
    @Formula("(SELECT g.GOODS_NAME FROM GOODS g WHERE g.GOODS_ID = {alias}.GOODS_ID)")
    private String goodsName;

    /** Loại kiểm tra — mã AP_DOMAIN TYPE=STORAGE_CHECK (0..5; mã cũ NGAY/TUAN/THANG/QUY/NAM/DOT_XUAT). */
    @Column(name = "CHECK_TYPE", length = 30)
    private String checkType;

    /** Loại chỉ tiêu — mã AP_DOMAIN TYPE=INDICATOR (0 Cảm quan/1 Kỹ thuật/2 Hóa lý; mã cũ TYPE=INDICATOR_TYPE: CAM_QUAN/KY_THUAT/HOA_LY…). */
    @Column(name = "INDICATOR_TYPE", length = 30)
    private String indicatorType;

    /**
     * QCVN/TCVN áp dụng → REGULATION_TYPES. TỰ ĐIỀN theo "Quy chuẩn, tiêu chuẩn" của hàng đã chọn (GOODS.REGULATION_TYPE_ID),
     * do backend gán lúc lưu — client không gửi được.
     */
    @Column(name = "REGULATION_TYPE_ID")
    private Long regulationTypeId;

    /** Tên Loại kiểm tra — CHỈ ĐỌC, suy từ CHECK_TYPE. */
    @Formula("(SELECT d.NAME FROM AP_DOMAIN d WHERE d.TYPE = 'STORAGE_CHECK' AND d.CODE = {alias}.CHECK_TYPE AND ROWNUM = 1)")
    private String checkTypeName;

    /** Tên Loại chỉ tiêu — CHỈ ĐỌC, suy từ INDICATOR_TYPE. */
    @Formula("(SELECT d.NAME FROM AP_DOMAIN d WHERE d.TYPE IN ('INDICATOR', 'INDICATOR_TYPE') AND d.CODE = {alias}.INDICATOR_TYPE AND ROWNUM = 1)")
    private String indicatorTypeName;

    /** "Số/Ký hiệu — Tên văn bản" của QCVN/TCVN — CHỈ ĐỌC, suy từ REGULATION_TYPE_ID. */
    @Formula("(SELECT rt.DOC_CODE || ' — ' || rt.DOC_NAME FROM REGULATION_TYPES rt WHERE rt.REGULATION_TYPE_ID = {alias}.REGULATION_TYPE_ID)")
    private String regulationName;

    @Column(name = "DATA_TYPE", length = 20, nullable = false)
    private String dataType;

    @Column(name = "MEASURE_UNIT", length = 50)
    private String measureUnit;

    @Column(name = "DESCRIPTION", length = 1000)
    private String description;

    @Column(name = "IS_REQUIRED")
    private Integer isRequired;

    @Column(name = "IS_SYSTEM")
    private Integer isSystem;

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
