package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Bản đọc CHỈ ĐỌC của {@code DOC_TYPE_LOOKUP_MAP} (category-service sở hữu CRUD) — ánh xạ khoá
 * trong JSON API trả về sang ô trên form, mỗi dòng một ánh xạ.
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_TYPE_LOOKUP_MAP")
@AllArgsConstructor
@NoArgsConstructor
public class DocTypeLookupMap {

    /**
     * {@code FIELD_KEY} ĐẶC BIỆT: dòng này KHÔNG điền ô nào mà mang ĐIỀU KIỆN ÁP DỤNG của lookup trong {@code JSON_PATH}
     * (cú pháp APPLY_WHEN của luật, vd {@code INSPECTION_KIND <> '0'}). Lưu thành dòng ánh xạ để không phải thêm cột cho
     * {@code DOC_TYPE_LOOKUP}. FE bỏ qua lookup (không gọi API, không báo lỗi) khi điều kiện sai; BE không trích dòng này.
     */
    public static final String APPLY_WHEN_KEY = "$APPLY_WHEN";

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_TYPE_LOOKUP_MAP")
    @SequenceGenerator(sequenceName = "SEQ_DOC_TYPE_LOOKUP_MAP", name = "SEQ_DOC_TYPE_LOOKUP_MAP", allocationSize = 1)
    @Column(name = "DOC_TYPE_LOOKUP_MAP_ID")
    private Long docTypeLookupMapId;

    /** Cấu hình lấy dữ liệu — DOC_TYPE_LOOKUP. */
    @Column(name = "DOC_TYPE_LOOKUP_ID", nullable = false)
    private Long docTypeLookupId;

    /** Đường dẫn trong JSON API trả về, vd $.contract.goodsName. */
    @Column(name = "JSON_PATH", length = 500, nullable = false)
    private String jsonPath;

    /** Ô trên form được điền — DOC_FIELD_KEY.FIELD_KEY. */
    @Column(name = "FIELD_KEY", length = 60, nullable = false)
    private String fieldKey;

    /** UPPER/DATE_VI/NUMBER — đổi dạng trước khi điền. */
    @Column(name = "TRANSFORM", length = 30)
    private String transform;

    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

    @Column(name = "STATUS")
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
