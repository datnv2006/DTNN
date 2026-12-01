package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Danh mục "Loại hồ sơ" — ánh xạ bảng DOSSIER_TYPE (schema/seed đã có sẵn).
 *
 * @author system
 * @since 2026-07-28
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOSSIER_TYPE")
@AllArgsConstructor
@NoArgsConstructor
public class DossierType {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOSSIER_TYPE")
    @SequenceGenerator(sequenceName = "SEQ_DOSSIER_TYPE", name = "SEQ_DOSSIER_TYPE", allocationSize = 1)
    @Column(name = "DOSSIER_TYPE_ID")
    private Long dossierTypeId;

    @Column(name = "CODE", length = 30, nullable = false)
    private String code;

    @Column(name = "NAME", length = 255, nullable = false)
    private String name;

    /** Quy trình áp dụng — tham chiếu mềm CODE của AP_DOMAIN, KHÔNG FK cứng. */
    @Column(name = "PROCESS_CODE", length = 255)
    private String processCode;

    /**
     * Loai hang hoa -> GOODS_CATEGORY.GOODS_CATEGORY_ID (them 2026-09-08).
     * THAY cho cot chuoi DOSSIER_TYPE.GOODS_CLASS_NAME: tham chieu bang ten da hong that (19/32 dong mo coi tren DB test,
     * gia tri lan slug / ten / van ban tu do). Chi index IX_, khong FK cung - luat du an.
     * Cot chuoi con giu tam de FE cu van gui duoc; bo o buoc 5 khi FE bind ID xong.
     */
    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;

    @Column(name = "STATUS", length = 1)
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
