package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * Danh mục loại chứng từ (bảng DOC_TYPE) — bản NHÂN BẢN cho `control-quality`, CHỈ ĐỌC.
 *
 * <p>Phân hệ chất lượng cần {@code NUMBERING_RULE} để sinh số biên bản: đặc tả ghi "sinh khi lưu
 * lần đầu theo quy tắc khai báo trong danh mục chứng từ". Seed hiện tại của BBKTKHO là
 * {@code {MaChungTu}/{So}/{Nam}/{ChiCuc}/{Phong}}.</p>
 */
@Getter
@Setter
@Entity
@Table(name = "DOC_TYPE")
@NoArgsConstructor
@AllArgsConstructor
public class DocType {

    @Id
    @Column(name = "DOC_TYPE_ID")
    private Long docTypeId;

    @Column(name = "DOC_TYPE_CODE", length = 50, nullable = false)
    private String docTypeCode;

    @Column(name = "NAME", length = 255, nullable = false)
    private String name;

    /** Ký hiệu ngắn in trên chứng từ; dùng cho {MaChungTu} nếu có, không thì lấy DOC_TYPE_CODE. */
    @Column(name = "SYMBOL", length = 20)
    private String symbol;

    @Column(name = "NUMBERING_RULE", length = 255)
    private String numberingRule;

    @Column(name = "STATUS")
    private Integer status;

    /** Mẫu in .docx trên MinIO (khóa trong bucket mặc định) — admin gắn ở config-field, cùng cột config-engine đọc. */
    @Column(name = "TEMPLATE_PATH", length = 500)
    private String templatePath;
}
