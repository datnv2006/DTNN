package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Bản đọc CHỈ ĐỌC của danh mục "Loại chứng từ" — ánh xạ bảng {@code DOC_TYPE} (do
 * category-service sở hữu CRUD). {@code inout-service} chỉ đọc để lấy cấu hình config-field khi
 * tạo/sửa chứng từ động — theo đúng quy ước "không entity dùng chung" (CLAUDE.md §1b: mỗi service
 * tự khai entity/repository của mọi bảng nó cần, kể cả bảng danh mục), cùng cách
 * {@code Warehouse}/{@code Goods} đã làm trong service này. Không gọi HTTP sang category-service —
 * 4 service nghiệp vụ dùng chung 1 schema Oracle {@code dtnn_business} nên đọc thẳng qua JPA.
 *
 * <p>Phải khớp đúng cột với {@code com.fis.category.entity.DocType} — sửa bên đó thì soát lại ở
 * đây (không có gì tự đồng bộ giữa 2 bản).</p>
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

    @Column(name = "DOC_TYPE_CODE", length = 50, nullable = false)
    private String code;

    @Column(name = "NAME", length = 255, nullable = false)
    private String name;

    @Column(name = "SYMBOL", length = 20)
    private String symbol;

    @Column(name = "PRINT_TEMPLATE", length = 100)
    private String printTemplate;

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

    /** NONE|IN|OUT|TRANSFER|ADJUST. */
    @Column(name = "STOCK_EFFECT", length = 20, nullable = false)
    private String stockEffect;

    /** APPROVED|CONFIRMED|CREATED. */
    @Column(name = "STOCK_POST_ON", length = 20)
    private String stockPostOn;

    @Column(name = "REQUIRE_APPROVAL", nullable = false)
    private Integer requireApproval;

    /**
     * Mã {@code ITG_ENDPOINT} (EXTERNAL_SEND) gửi chứng từ sang hệ thống thứ 3 ký (QLVB) — hanx 12/10. Có giá trị: Gửi
     * duyệt gửi thẳng đi, không chạy chuỗi ký trong hệ thống ({@code DocExtSignService}). NULL = ký trong hệ thống.
     */
    @Column(name = "EXT_SIGN_ENDPOINT", length = 50)
    private String extSignEndpoint;

    /** Đường dẫn tệp mẫu .docx trên MinIO/Ceph. */
    @Column(name = "TEMPLATE_PATH", length = 500)
    private String templatePath;

    /** DOCX | JASPER. */
    @Column(name = "TEMPLATE_ENGINE", length = 20)
    private String templateEngine;

    /** PDF | DOCX. */
    @Column(name = "OUTPUT_FORMAT", length = 10)
    private String outputFormat;
}
