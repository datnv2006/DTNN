package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Giá trị các dòng trong lưới của chứng từ động (bảng DOC_GRID_ATTR) — thay {@code DOC_LINE} cũ.
 * Một dòng = một {@code FIELD_KEY} của một {@code ROW_NO} trong một {@code GRID_KEY} của một
 * {@code DOC_HEADER}. Cấu hình lưới/cột nằm ở {@code category-service}
 * ({@code DOC_TYPE_GRID}/{@code DOC_TYPE_FIELD}), bảng này chỉ giữ GIÁ TRỊ.
 *
 * <p>DDL đã chốt tại {@code docs/config-field/config-field/ddl-va-erd.md} §4.8. Cùng quy ước định
 * dạng {@code VALUE} như {@link DocAttr}.
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_GRID_ATTR")
@AllArgsConstructor
@NoArgsConstructor
public class DocGridAttr {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_GRID_ATTR")
    @SequenceGenerator(sequenceName = "SEQ_DOC_GRID_ATTR", name = "SEQ_DOC_GRID_ATTR", allocationSize = 1)
    @Column(name = "DOC_GRID_ATTR_ID")
    private Long docGridAttrId;

    @Column(name = "DOC_HEADER_ID", nullable = false)
    private Long docHeaderId;

    /** Lưới nào — DOC_TYPE_GRID.GRID_KEY. Một chứng từ có thể có nhiều lưới. */
    @Column(name = "GRID_KEY", length = 60, nullable = false)
    private String gridKey;

    /** Số thứ tự dòng người dùng nhập, 1..n. */
    @Column(name = "ROW_NO", nullable = false)
    private Integer rowNo;

    /** Khoá trường — dùng chung từ điển với DOC_ATTR. */
    @Column(name = "FIELD_KEY", length = 60, nullable = false)
    private String fieldKey;

    /** Giá trị, cùng quy ước định dạng như DOC_ATTR.VALUE. */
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
