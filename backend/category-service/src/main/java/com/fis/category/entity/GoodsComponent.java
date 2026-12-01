package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Bộ phận / phụ kiện của hàng hóa vật tư (bảng GOODS_COMPONENT).
 * Một bảng cho 2 tab: COMPONENT_TYPE = ACCESSORY (Phụ kiện) / PART (Bộ phận).
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "GOODS_COMPONENT")
@AllArgsConstructor
@NoArgsConstructor
public class GoodsComponent {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_GOODS_COMPONENT")
    @SequenceGenerator(name = "SEQ_GOODS_COMPONENT", sequenceName = "SEQ_GOODS_COMPONENT", allocationSize = 1)
    @Column(name = "COMPONENT_ID")
    private Long componentId;

    /** ACCESSORY = Phụ kiện, PART = Bộ phận. Mã chỉ duy nhất TRONG cùng loại. */
    @Column(name = "COMPONENT_TYPE", length = 20, nullable = false)
    private String componentType;

    /** Nút cây hàng hóa vật tư -> GOODS.GOODS_ID (mặt hàng cấp 2 hoặc quy cách cấp 3). Không FK cứng. */
    @Column(name = "GOODS_ID", nullable = false)
    private Long goodsId;

    @Column(name = "CODE", length = 50, nullable = false)
    private String code;

    @Column(name = "NAME", length = 600, nullable = false)
    private String name;

    /** 1 = Hiệu lực, 0 = Hết hiệu lực (xóa mềm). */
    @Column(name = "STATUS", nullable = false)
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
