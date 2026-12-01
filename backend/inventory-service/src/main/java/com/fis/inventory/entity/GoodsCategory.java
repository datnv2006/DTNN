package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Danh mục loại hàng hóa (bảng GOODS_CATEGORY) — bản CHỈ ĐỌC của {@code control-quality}.
 *
 * <p>CRUD thuộc {@code category-service}; ở đây chỉ để tra TÊN loại hàng cho
 * {@code QUALITY_CRITERIA_SET.GOODS_CATEGORY_ID} khi trả về danh sách/chi tiết bộ chỉ tiêu (cột
 * "Loại hàng"). Không có service/controller đi kèm — mọi thay đổi danh mục vẫn đi qua
 * {@code category-service} (CLAUDE.md §1b).</p>
 *
 * <p>⚠️ Bản sao của {@code category-service/.../entity/GoodsCategory.java}: đổi cột ở đó thì phải
 * đổi cả file này, không có compiler nào nhắc.</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "GOODS_CATEGORY")
@AllArgsConstructor
@NoArgsConstructor
public class GoodsCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_GOODS_CATEGORY")
    @SequenceGenerator(sequenceName = "SEQ_GOODS_CATEGORY", name = "SEQ_GOODS_CATEGORY", allocationSize = 1)
    @Column(name = "GOODS_CATEGORY_ID")
    private Long id;

    @Column(name = "CATEGORY_CODE", length = 50, nullable = false, unique = true)
    private String categoryCode;

    /** Tên loại hàng — nguồn của ô/cột "Loại hàng" trên màn chỉ tiêu chất lượng. */
    @Column(name = "CATEGORY_NAME", length = 300, nullable = false)
    private String categoryName;

    @Column(name = "DESCRIPTION", length = 3000)
    private String description;

    /** 1 = hiệu lực, 0 = hết hiệu lực. */
    @Column(name = "STATUS")
    private Integer status;

    /** Mục đích - AP_DOMAIN TYPE=PURPOSE (BAO_QUAN/DU_TRU/KHAC). Thêm 12/10 */
    @Column(name = "PURPOSE", length = 30)
    private String purpose;

    /** Mục đích (Khác) - bắt buộc khi PURPOSE='2' (Khác; mã cũ 'KHAC'). Thêm 12/10 */
    @Column(name = "PURPOSE_OTHER", length = 300)
    private String purposeOther;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
