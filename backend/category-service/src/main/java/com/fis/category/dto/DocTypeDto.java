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
public class DocTypeDto {

    private Long docTypeId;
    private String code;
    private String name;
    private String numberingRule;
    private Integer status;
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;
    private String description;

    /** Nhóm/tab chứng từ — mã AP_DOMAIN TYPE=DOC_GROUP. Khi sửa: null = giữ nguyên, "" = xoá. */
    private String docGroup;

    // ===== Tab "Hành vi nghiệp vụ" =====

    /** NONE|IN|OUT|TRANSFER|ADJUST. */
    private String stockEffect;

    /** APPROVED|CONFIRMED|CREATED. */
    private String stockPostOn;

    private Integer requireApproval;

    /** Mã ITG_ENDPOINT (EXTERNAL_SEND) ký qua QLVB; null/rỗng = ký trong hệ thống. */
    private String extSignEndpoint;

    // ===== Tab "Mẫu in" (3 cột phẳng; danh sách ánh xạ ở templateFields) =====

    private String templatePath;
    private String templateEngine;
    private String outputFormat;

    // =========================================================
    // Cấu hình lồng — set TAY ở service (không qua MapStruct, DocType không có field quan hệ
    // JPA — đúng quy ước 0-FK §6 CLAUDE.md). null khi GET nghĩa là "không nạp", KHÔNG phải
    // "rỗng"; xem DocTypeSync.replace() — null giữ nguyên dữ liệu cũ, [] xoá hết.
    // =========================================================

    /** Tab "Khối trên form". */
    private List<DocTypeSectionDto> sections;

    /** Tab "Lưới trong form" — mỗi lưới tự mang cột (cols) + tham số (params) của nó. */
    private List<DocTypeGridDto> grids;

    /** Tab "Trường trên form" — CHỈ trường vùng đầu form, không gồm cột lưới. */
    private List<DocTypeFieldDto> fields;

    /** Tab "Luật kiểm tra". */
    private List<DocFieldRuleDto> rules;

    /** Tab "Lấy dữ liệu ngoài". */
    private List<DocTypeLookupDto> lookups;

    /** Tab "Mẫu in" — bảng ánh xạ placeholder ↔ trường. */
    private List<DocTemplateFieldDto> templateFields;

    /** Tab "Màn danh sách". */
    private List<DocTypeListColDto> listCols;

    /**
     * Badge "Cấu hình" ở màn danh sách (đặc tả mục 15) — 5 số đếm, set tay ở
     * {@code searchDocTypes}/{@code exportToExcel}, KHÔNG nạp full 7 danh sách trên cho từng
     * dòng danh sách (tránh N+1 / tải thừa).
     */
    private DocTypeConfigCountDto configCount;
}
