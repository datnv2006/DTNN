package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Bản thiết kế quy trình BPMN (1 dòng / PROCESS_KEY, upsert theo PROCESS_KEY).
 * Nội dung BPMN XML lưu trên MinIO qua {@code fis-file}; entity chỉ giữ {@code bpmnObjectKey}.
 *
 * <p>Khác bản gốc BCA ở 2 điểm, theo quy ước CLAUDE.md:
 * <ul>
 *   <li>Trạng thái quy trình nằm ở cột String rời {@code DRAFT_STATUS} (danh mục mềm §15), KHÔNG
 *       nhồi vào {@code STATUS}. {@code STATUS} giữ đúng nghĩa 1/0 hiệu lực như mọi bảng danh mục (§6).
 *       Bản gốc lưu trạng thái quy trình bằng mã số trong {@code STATUS} rồi tra {@code AP_DOMAIN}
 *       mỗi lượt đọc/ghi — thiếu 1 dòng danh mục là bộ lọc âm thầm trả về toàn bộ bản ghi.</li>
 *   <li>Audit dùng {@code UPDATED_BY/UPDATED_AT} (bản gốc dùng {@code MODIFIED_*}).</li>
 * </ul>
 *
 * @author system
 * @since 2026-08-20
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "WF_DRAFT")
@AllArgsConstructor
@NoArgsConstructor
public class WfDraft {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_WF_DRAFT")
    @SequenceGenerator(sequenceName = "SEQ_WF_DRAFT", name = "SEQ_WF_DRAFT", allocationSize = 1)
    @Column(name = "WF_DRAFT_ID")
    private Long id;

    /** = id của thẻ {@code bpmn:process} trong XML. Khoá nghiệp vụ, UNIQUE. */
    @Column(name = "PROCESS_KEY", length = 255, nullable = false)
    private String processKey;

    @Column(name = "NAME", length = 255, nullable = false)
    private String name;

    @Column(name = "DESCRIPTION", length = 1000)
    private String description;

    /** Object key trên MinIO ({@code StoredObject.fullKey}) — nội dung BPMN XML nằm ở đó. */
    @Column(name = "BPMN_OBJECT_KEY", length = 500, nullable = false)
    private String bpmnObjectKey;

    /** Trạng thái quy trình: DRAFT / MODIFIED / PUBLISHED — danh mục mềm AP_DOMAIN(WF_DRAFT_STATUS). */
    @Column(name = "DRAFT_STATUS", length = 30, nullable = false)
    private String draftStatus;

    /** Hiệu lực 1/0 như mọi bảng danh mục. KHÔNG phải trạng thái quy trình. */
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
}
