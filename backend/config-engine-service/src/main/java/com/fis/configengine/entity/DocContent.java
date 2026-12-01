package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Nội dung DÀI của chứng từ động (bảng DOC_CONTENT) — vùng soạn thảo văn bản kiểu Word (HTML), vd Báo cáo
 * kết quả nhập/xuất (BCKQ). Một dòng = một {@code FIELD_KEY} có {@code DOC_FIELD_KEY.STORAGE='CONTENT'} của
 * một {@code DOC_HEADER}. Tách khỏi {@link DocAttr} vì {@code DOC_ATTR.VALUE} chỉ NVARCHAR2(2000).
 *
 * <p>DDL: {@code Document/database/database-design.md} §B30a — không tự đổi cột.
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_CONTENT")
@AllArgsConstructor
@NoArgsConstructor
public class DocContent {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_CONTENT")
    @SequenceGenerator(sequenceName = "SEQ_DOC_CONTENT", name = "SEQ_DOC_CONTENT", allocationSize = 1)
    @Column(name = "DOC_CONTENT_ID")
    private Long docContentId;

    @Column(name = "DOC_HEADER_ID", nullable = false)
    private Long docHeaderId;

    /** Khoá trường — DOC_FIELD_KEY.FIELD_KEY (STORAGE=CONTENT). */
    @Column(name = "FIELD_KEY", length = 60, nullable = false)
    private String fieldKey;

    /** Nội dung đã lọc — gõ gì in nấy. */
    @Lob
    @Column(name = "CONTENT")
    private String content;

    /** HTML | TEXT. */
    @Column(name = "CONTENT_FORMAT", length = 10, nullable = false)
    private String contentFormat;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
