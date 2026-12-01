package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Quy trình của một mục menu — ánh xạ bảng {@code MENU_ITEM_PROCESS}.
 * Các quy trình mà một mục menu gom lại, chọn bằng 2 ô Loại hàng x Hình thức.
 *
 * @author system
 * @since 2026-09-24
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "MENU_ITEM_PROCESS")
@AllArgsConstructor
@NoArgsConstructor
public class MenuItemProcess {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_MENU_ITEM_PROCESS")
    @SequenceGenerator(sequenceName = "SEQ_MENU_ITEM_PROCESS", name = "SEQ_MENU_ITEM_PROCESS", allocationSize = 1)
    @Column(name = "MENU_ITEM_PROCESS_ID")
    private Long menuItemProcessId;

    /** Mục menu chứa tổ hợp này — MENU_ITEM.MENU_CODE. */
    @Column(name = "MENU_CODE", length = 60, nullable = false)
    private String menuCode;

    /** Mã NHÓM hàng (AP_DOMAIN TYPE={MENU_CODE}_CATEGORY_CODE, CODE = mã nhóm), chỉ để chọn quy trình. NULL = menu không phân theo loại hàng. */
    @Column(name = "CATEGORY_CODE", length = 50)
    private String categoryCode;

    /** Hình thức: mã AP_DOMAIN TYPE={MENU_CODE}_METHOD_{NHÓM}. */
    @Column(name = "METHOD", length = 30)
    private String method;

    /** Quy trình Flowable của tổ hợp này — WF_DRAFT.PROCESS_KEY. */
    @Column(name = "PROCESS_KEY", length = 255, nullable = false)
    private String processKey;

    /** Tiêu đề hiện trên màn khi chọn tổ hợp này. */
    @Column(name = "LABEL", length = 255)
    private String label;

    /** Thứ tự xuất hiện trong ô chọn. */
    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

    /** 1 = Hiệu lực, 0 = Ngừng dùng. */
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
