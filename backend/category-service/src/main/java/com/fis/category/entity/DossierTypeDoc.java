package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Đầu tài liệu bắt buộc của 1 loại hồ sơ — bảng DOSSIER_TYPE_DOC.
 *
 * <p>Tách 1NF từ trường "Đầu tài liệu bắt buộc (checklist)" của màn Danh mục loại hồ sơ
 * (Document/business/docs/nhap-hang/danh-muc/loai-ho-so.md §Form dòng 4). Prototype lưu
 * chuỗi phân tách bằng dấu ';'; DB tách thành từng dòng để nghiệp vụ hạ nguồn kiểm tra
 * đủ hồ sơ khi nộp.
 *
 * @author system
 * @since 2026-08-11
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOSSIER_TYPE_DOC")
@AllArgsConstructor
@NoArgsConstructor
public class DossierTypeDoc {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOSSIER_TYPE_DOC")
    @SequenceGenerator(sequenceName = "SEQ_DOSSIER_TYPE_DOC", name = "SEQ_DOSSIER_TYPE_DOC", allocationSize = 1)
    @Column(name = "DOC_ITEM_ID")
    private Long docItemId;

    /** FK -> DOSSIER_TYPE.DOSSIER_TYPE_ID (raw id, không dùng @ManyToOne — xem CLAUDE.md §6). */
    @Column(name = "DOSSIER_TYPE_ID", nullable = false)
    private Long dossierTypeId;

    /** Thứ tự hiển thị trong checklist, bắt đầu từ 1. */
    @Column(name = "SEQ_NO")
    private Integer seqNo;

    @Column(name = "DOC_NAME", length = 500, nullable = false)
    private String docName;

    /** 1 = tài liệu bắt buộc, 0 = tùy chọn. */
    @Column(name = "IS_REQUIRED", length = 1)
    private Integer isRequired;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
