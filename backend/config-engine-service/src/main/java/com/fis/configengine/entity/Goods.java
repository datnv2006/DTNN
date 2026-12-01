package com.fis.configengine.entity;

import org.hibernate.annotations.Formula;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Danh mục hàng hóa (bảng GOODS).
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "GOODS")
@AllArgsConstructor
@NoArgsConstructor
public class Goods {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_GOODS")
    @SequenceGenerator(sequenceName = "SEQ_GOODS", name = "SEQ_GOODS", allocationSize = 1)
    @Column(name = "GOODS_ID")
    private Long goodsId;

    /** Mã hàng hóa (duy nhất) */
    @Column(name = "GOODS_CODE", length = 30, nullable = false, unique = true)
    private String goodsCode;

    @Column(name = "GOODS_NAME", length = 255, nullable = false)
    private String goodsName;

    /**
     * Nhom/loai hang hoa — CHI DOC, suy tu GOODS_CATEGORY_ID.
     * Cot GOODS.GOODS_CLASS da BO khoi DB 2026-09-09 (buoc 5). Giu truong nay de hop dong REST
     * khong doi: FE Angular man Danh muc hang DTQG dang doc/gui field nay.
     * Ghi thi set goodsCategoryId, KHONG set truong nay (Hibernate bo qua).
     */
    @Formula("(SELECT gc.CATEGORY_NAME FROM GOODS_CATEGORY gc WHERE gc.GOODS_CATEGORY_ID = {alias}.GOODS_CATEGORY_ID)")
    private String goodsClass;

    /**
     * Loai hang hoa -> GOODS_CATEGORY.GOODS_CATEGORY_ID (them 2026-09-08).
     * THAY cho cot chuoi GOODS.GOODS_CLASS: tham chieu bang ten da hong that (19/32 dong mo coi tren DB test,
     * gia tri lan slug / ten / van ban tu do). Chi index IX_, khong FK cung - luat du an.
     * Cot chuoi con giu tam de FE cu van gui duoc; bo o buoc 5 khi FE bind ID xong.
     */
    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;

    /** Hàng hóa cấp trên; cấp 2 có parentId null, cấp 3 trỏ đến hàng cấp 2. */
    @Column(name = "PARENT_ID")
    private Long parentId;

    /** Ký hiệu */
    @Column(name = "SYMBOL", length = 50)
    private String symbol;

    /** Đơn vị tính — mã trong AP_DOMAIN TYPE=UNIT (5=kg, 11=Tấn, 0=Bao...), tham chiếu mềm theo (TYPE,CODE) */
    @Column(name = "UOM", length = 30)
    private String uom;

    /** Cấp quản lý */
    @Column(name = "MANAGING_LEVEL", length = 20)
    private String managingLevel;

    /**
     * Quy chuẩn, tiêu chuẩn — khoá tới REGULATION_TYPES (danh mục QCVN-TCVN).
     * Đổi 2026-09-13 từ STANDARD_SPEC CLOB (migrate-goods-regulation-type-260913.sql):
     * ô trên form là combobox chỉ tìm-và-chọn nên lưu khoá thay vì chuỗi.
     * Không FK cứng, chỉ index IX_GOODS_REGULATION_TYPE_ID — luật dự án.
     */
    @Column(name = "REGULATION_TYPE_ID")
    private Long regulationTypeId;

    // GOODS.STORAGE_DURATION da bi DROP 2026-09-09 (migrate-goods-2cap-260909.sql): thoi han
    // luu kho nay la THUOC TINH hang hoa (GOODS_ATTRIBUTE ma TT-THLK, gia tri o
    // GOODS_ATTRIBUTE_VALUE). KHONG nham voi COMMON_DOC.STORAGE_DURATION cua 11 bang chung tu —
    // cot do van con.

    /** Nhóm bảo hiểm */
    @Column(name = "INSURANCE_GROUP", length = 20)
    private String insuranceGroup;

    /** Phạm vi */
    @Column(name = "SCOPE", length = 20)
    private String scope;

    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

    @Column(name = "STATUS", length = 1)
    private Integer status;

    /** Loại hạt (Hạt ngắn / Hạt dài) - chỉ Lương thực. AP_DOMAIN TYPE=RICE_TYPE. Thêm 12/10 */
    @Column(name = "RICE_TYPE", length = 30)
    private String riceType;

    /** Tỷ lệ tấm - chỉ Lương thực. AP_DOMAIN TYPE=BROKEN_RATE. Thêm 12/10 */
    @Column(name = "BROKEN_RATE", length = 10)
    private String brokenRate;

    /** Thời gian lưu kho (tháng). Khai lại 12/10. Long cho khớp DTO category (GoodsDto...) */
    @Column(name = "STORAGE_DURATION")
    private Long storageDuration;

    /** Phương pháp bảo quản - chọn 1, AP_DOMAIN TYPE=PRESERVATION_METHOD. Thêm 12/10 */
    @Column(name = "PRESERVATION_METHOD", length = 30)
    private String preservationMethod;

    /** Quản lý theo số serial theo từng mặt hàng: 1 có / 0 không. Thêm 12/10 */
    @Column(name = "MANAGE_SERIAL")
    private Integer manageSerial;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
