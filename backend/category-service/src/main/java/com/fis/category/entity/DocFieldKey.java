package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Từ điển trường toàn hệ thống — ánh xạ bảng {@code DOC_FIELD_KEY}.
 * Khai một lần, mọi loại chứng từ dùng lại (tham chiếu MỀM bằng cột {@code FIELD_KEY} cùng tên,
 * không FK cứng theo §6 CLAUDE.md).
 *
 * <p>{@code STORAGE} quyết định BE đọc/ghi giá trị ở bảng nào: {@code HEADER} → cột cố định của
 * {@code DOC_HEADER}; {@code ATTR} → trường động ở {@code DOC_ATTR}; {@code XREF} → không cache,
 * đọc thẳng {@code DOC_CROSS_REF} theo {@code LINK_TYPE}.
 *
 * @author system
 * @since 2026-09-22
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_FIELD_KEY")
@AllArgsConstructor
@NoArgsConstructor
public class DocFieldKey {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_FIELD_KEY")
    @SequenceGenerator(sequenceName = "SEQ_DOC_FIELD_KEY", name = "SEQ_DOC_FIELD_KEY", allocationSize = 1)
    @Column(name = "DOC_FIELD_KEY_ID")
    private Long docFieldKeyId;

    /** Khoá trường — CHỮ_HOA_GẠCH_DƯỚI, là hợp đồng giữa cấu hình và mã nguồn. UNIQUE. */
    @Column(name = "FIELD_KEY", length = 60, nullable = false)
    private String fieldKey;

    /** Nhãn tiếng Việt mặc định; DOC_TYPE_FIELD.LABEL ghi đè được cho từng chứng từ. */
    @Column(name = "LABEL_VI", length = 255, nullable = false)
    private String labelVi;

    /** STRING|NUMBER|DATE|BOOLEAN|CODE. */
    @Column(name = "DATA_TYPE", length = 20, nullable = false)
    private String dataType;

    /** HEADER|ATTR|CONTENT|XREF — nơi CACHE giá trị (CONTENT = nội dung dài ở DOC_CONTENT, thêm 09/10). */
    @Column(name = "STORAGE", length = 20, nullable = false)
    private String storage;

    /** Khác NULL = trường liên kết chứng từ; vai đọc từ AP_DOMAIN TYPE=LINK_TYPE. */
    @Column(name = "LINK_TYPE", length = 30)
    private String linkType;

    /** AP_DOMAIN|API|STATIC|SQL — nguồn danh sách chọn. Rỗng = trường nhập tay. */
    @Column(name = "SOURCE_KIND", length = 20)
    private String sourceKind;

    /** AP_DOMAIN.TYPE | ITG_ENDPOINT.CODE | danh sách STATIC | câu SELECT có VALUE/LABEL. */
    @Column(name = "SOURCE_REF", length = 2000)
    private String sourceRef;

    /** Mặc định có đề xuất hiện ở màn danh sách chứng từ không; DOC_TYPE_LIST_COL quyết định thật. */
    @Column(name = "SHOW_IN_LIST", nullable = false)
    private Integer showInList;

    /** DOC_DETAIL|PROCESS|REF_DOC|CATALOG|TAB|URL|DOWNLOAD — bấm vào ô trên lưới thì làm gì. */
    @Column(name = "CLICK_ACTION", length = 30)
    private String clickAction;

    /** Đích của hành động, tuỳ CLICK_ACTION. */
    @Column(name = "CLICK_TARGET", length = 200)
    private String clickTarget;

    /** Diễn giải nghiệp vụ — thay cho COMMENT ON COLUMN đã mất khi bỏ cột thật. */
    @Column(name = "DESCRIPTION", length = 1000)
    private String description;

    /** 1=Hiệu lực, 0=Hết hiệu lực. */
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
