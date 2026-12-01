package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Giá trị các trường vùng đầu form của chứng từ động (bảng DOC_ATTR). Một dòng = một
 * {@code FIELD_KEY} của một {@code DOC_HEADER}. Cấu hình field (widget/rule/label...) nằm ở
 * {@code category-service} ({@code DOC_TYPE_FIELD}/{@code DOC_FIELD_KEY}), bảng này chỉ giữ GIÁ TRỊ.
 *
 * <p>DDL đã chốt tại {@code docs/config-field/config-field/ddl-va-erd.md} §4.7 — không tự đổi cột.
 * {@code VALUE} là MỘT cột cho mọi kiểu dữ liệu (STRING/NUMBER/DATE/BOOLEAN/CODE): ngày theo
 * {@code YYYY-MM-DD}, số dùng dấu chấm thập phân, boolean {@code 0}/{@code 1} — so sánh/ép kiểu
 * phải làm ở tầng service theo {@code DOC_FIELD_KEY.DATA_TYPE}, so chuỗi trần là SAI ÂM THẦM.
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_ATTR")
@AllArgsConstructor
@NoArgsConstructor
public class DocAttr {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_ATTR")
    @SequenceGenerator(sequenceName = "SEQ_DOC_ATTR", name = "SEQ_DOC_ATTR", allocationSize = 1)
    @Column(name = "DOC_ATTR_ID")
    private Long docAttrId;

    @Column(name = "DOC_HEADER_ID", nullable = false)
    private Long docHeaderId;

    /** Khoá trường — DOC_FIELD_KEY.FIELD_KEY (category-service). */
    @Column(name = "FIELD_KEY", length = 60, nullable = false)
    private String fieldKey;

    /** Giá trị, một cột cho mọi kiểu — xem quy ước định dạng ở javadoc lớp. */
    @Column(name = "VALUE", length = 2000)
    private String value;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
