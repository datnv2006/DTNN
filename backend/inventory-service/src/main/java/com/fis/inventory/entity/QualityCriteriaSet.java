package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Bộ chỉ tiêu chất lượng — master (bảng QUALITY_CRITERIA_SET).
 * Mỗi bộ gom nhiều dòng chỉ tiêu ({@link QualityCriteriaItem}) áp cho một loại hàng DTQG.
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "QUALITY_CRITERIA_SET")
@AllArgsConstructor
@NoArgsConstructor
public class QualityCriteriaSet {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_QUALITY_CRITERIA_SET")
    @SequenceGenerator(sequenceName = "SEQ_QUALITY_CRITERIA_SET", name = "SEQ_QUALITY_CRITERIA_SET", allocationSize = 1)
    @Column(name = "CRITERIA_SET_ID")
    private Long criteriaSetId;

    /** Mã bộ chỉ tiêu, duy nhất */
    @Column(name = "CRITERIA_CODE", length = 50, nullable = false)
    private String criteriaCode;

    @Column(name = "CRITERIA_SET_NAME", length = 255, nullable = false)
    private String criteriaSetName;

    /** Nhóm: LUONG_THUC | VAT_TU | KHO */
    @Column(name = "CRITERIA_GROUP", length = 30)
    private String criteriaGroup;

    /**
     * Loại hàng áp dụng -> GOODS_CATEGORY.GOODS_CATEGORY_ID.
     * THAY cột chuỗi GOODS_TYPE (GAO|THOC|MUOI) đã DROP khỏi DB: loại hàng là danh mục người
     * dùng tự khai mã/tên nên không thể là enum cứng. Không FK cứng, chỉ index — luật dự án.
     */
    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;

    /** Loại gạo (chỉ áp cho nhóm lương thực) */
    @Column(name = "RICE_TYPE", length = 30)
    private String riceType;

    /** Tỷ lệ tấm, vd "10%" */
    @Column(name = "BROKEN_RATE", length = 10)
    private String brokenRate;

    /** FK -> GOODS. Ở bảng này mang nghĩa VẬT TƯ/THIẾT BỊ áp dụng bộ chỉ tiêu
     *  (CRITERIA_GROUP=EQUIPMENT). Trước 2026-08-20 là EQUIPMENT_ID -> EQUIPMENT. */
    @Column(name = "GOODS_ID")
    private Long goodsId;

    @Column(name = "WAREHOUSE_TYPE_ID")
    private Long warehouseTypeId;

    /**
     * Điều kiện áp dụng bộ chỉ tiêu: APPLY_COND: 0 Nhập hàng | 1 Xuất hàng (mã cũ NhapHang | XuatHang vẫn đọc được).
     * Bổ sung 2026-09-13 — cột đã có trong DDL nhưng entity bỏ sót, đọc/ghi qua entity này đều
     * mất giá trị mà không có lỗi nào báo (§6: entity phải map ĐỦ mọi cột của bảng).
     */
    @Column(name = "APPLY_SCOPE", length = 10)
    private String applyScope;

    @Column(name = "VERSION", length = 10)
    private String version;

    @Column(name = "EFFECTIVE_DATE")
    private LocalDate effectiveDate;

    @Column(name = "EXPIRY_DATE")
    private LocalDate expiryDate;

    /** Căn cứ pháp lý (QCVN/TCVN...) */
    @Column(name = "LEGAL_DOC", length = 500)
    private String legalDoc;

    @Column(name = "NOTE", length = 1000)
    private String note;

    /**
     * CỜ XÓA MỀM: 1 (hoặc rỗng ở dữ liệu cũ) = còn, 0 = đã xóa — bộ đã xóa không hiện ở danh sách (md 21/10). KHÔNG phải
     * trạng thái hiệu lực: Hiệu lực/Hết hiệu lực tính LÚC ĐỌC từ {@link #expiryDate} so với ngày hiện tại.
     * (Trước md 21/10 cột này mang nghĩa 1 = hiệu lực, 0 = hết hiệu lực và chỉ được tính lúc ghi.)
     */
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
