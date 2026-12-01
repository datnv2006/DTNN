package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * @author system
 * @since 2026-07-28
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DossierTypeDto {

    private Long dossierTypeId;
    private String code;
    private String name;
    /** Quy trình áp dụng — CODE tham chiếu mềm AP_DOMAIN. */
    private String processCode;
    private Integer status;
    /**
     * Đầu tài liệu bắt buộc (checklist) — bảng con DOSSIER_TYPE_DOC.
     * Service nạp/ghi tay (entity dùng FK raw id, không @OneToMany) nên MapStruct bỏ qua field này.
     */
    private List<DossierTypeDocDto> docs;
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;

    /** Loai hang hoa - khoa toi GOODS_CATEGORY. Them 2026-09-08, thay dan cho truong chuoi. */
    private Long goodsCategoryId;
}
