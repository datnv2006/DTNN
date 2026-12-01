package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Danh mục "Loại chứng từ" — ánh xạ bảng DOC_TYPE.
 * DOSSIER_TYPE_ID: loại hồ sơ áp dụng (tham chiếu mềm raw id sang DOSSIER_TYPE, không FK cứng theo §6 CLAUDE.md).
 *
 * @author system
 * @since 2026-07-28
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_TYPE")
@AllArgsConstructor
@NoArgsConstructor
public class DocType {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_TYPE")
    @SequenceGenerator(sequenceName = "SEQ_DOC_TYPE", name = "SEQ_DOC_TYPE", allocationSize = 1)
    @Column(name = "DOC_TYPE_ID")
    private Long docTypeId;
    /**
     * Mã loại chứng từ (PNK/PXK/BBGN). Cột DB đổi CODE -> DOC_TYPE_CODE ngày 2026-09-11:
     * mọi bảng chứng từ lưu mã này vào cột CÙNG TÊN để tra 1 phát ra (luật "cùng tên cùng cột").
     * Tên field Java giữ là {@code code} — hợp đồng API với FE không đổi.
     * Rộng 50 theo DB (nới 30 -> 50 ngày 2026-09-07 khi mã đổi sang dạng viết tắt).
     */

    @Column(name = "DOC_TYPE_CODE", length = 50, nullable = false)
    private String code;

    @Column(name = "NAME", length = 255, nullable = false)
    private String name;

    /** Ký hiệu chứng từ (vd PNK, PXK). */
    @Column(name = "SYMBOL", length = 20)
    private String symbol;

    /** Mẫu in áp dụng (file Report PDF/Excel). */
    @Column(name = "PRINT_TEMPLATE", length = 100)
    private String printTemplate;

    /** Nguyên tắc sinh số tự động (vd {KyHieu}-{Lot}/{Nam}/{STT:5}). */
    @Column(name = "NUMBERING_RULE", length = 255)
    private String numberingRule;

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

    @Column(name = "DESCRIPTION", length = 500)
    private String description;

    /**
     * Nhóm chứng từ = TAB ở màn danh sách động / Quản lý nhập hàng / Quản lý xuất hàng.
     * Mã {@code AP_DOMAIN TYPE=DOC_GROUP} (tham chiếu mềm); NULL = không hiện ở tab nào.
     */
    @Column(name = "DOC_GROUP", length = 30)
    private String docGroup;

    /** NONE|IN|OUT|TRANSFER|ADJUST — chứng từ tác động kho thế nào. */
    @Column(name = "STOCK_EFFECT", length = 20)
    private String stockEffect;

    /** APPROVED|CONFIRMED|CREATED — thời điểm GHI SỔ kho. */
    @Column(name = "STOCK_POST_ON", length = 20)
    private String stockPostOn;

    /** 1 = chứng từ phải qua duyệt. Vai ký khai ở BPMN, không khai ở bảng nào của schema này. */
    @Column(name = "REQUIRE_APPROVAL")
    private Integer requireApproval;

    /**
     * Mã {@code ITG_ENDPOINT} (EXTERNAL_SEND) gửi chứng từ sang hệ thống thứ 3 ký (QLVB) — tab Hành vi, hanx 12/10.
     * NULL = ký trong hệ thống. config-engine đọc cột này lúc Gửi duyệt.
     */
    @Column(name = "EXT_SIGN_ENDPOINT", length = 50)
    private String extSignEndpoint;

    /** Đường dẫn tệp mẫu .docx trên MinIO/Ceph. */
    @Column(name = "TEMPLATE_PATH", length = 500)
    private String templatePath;

    /** DOCX | JASPER — bộ sinh bản in. */
    @Column(name = "TEMPLATE_ENGINE", length = 20)
    private String templateEngine;

    /** PDF | DOCX — định dạng tệp xuất ra. */
    @Column(name = "OUTPUT_FORMAT", length = 10)
    private String outputFormat;
}
