package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Cây menu động NHIỀU cấp (đổi 29/09 từ 2 cấp) — ánh xạ bảng {@code MENU_ITEM}.
 * Cấp 1 là nhóm gốc ({@code parentCode} = null).
 * Mục có con là NHÓM (không mở màn). Lá mở một trong ba: màn danh sách chứng từ ({@code docTypeCode}),
 * màn quy trình (danh sách quy trình lưu ở {@code MENU_ITEM_PROCESS}), hoặc màn riêng theo {@code route}.
 *
 * @author system
 * @since 2026-09-24
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "MENU_ITEM")
@AllArgsConstructor
@NoArgsConstructor
public class MenuItem {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_MENU_ITEM")
    @SequenceGenerator(sequenceName = "SEQ_MENU_ITEM", name = "SEQ_MENU_ITEM", allocationSize = 1)
    @Column(name = "MENU_ITEM_ID")
    private Long menuItemId;

    /** Mã mục menu, UNIQUE. */
    @Column(name = "MENU_CODE", length = 60, nullable = false)
    private String menuCode;

    /** Mã nhóm cha (tự tham chiếu MENU_CODE). NULL = cấp 1 (nhóm gốc). */
    @Column(name = "PARENT_CODE", length = 60)
    private String parentCode;

    /** Nhãn hiển thị trên menu. */
    @Column(name = "LABEL", length = 255, nullable = false)
    private String label;

    /** Biểu tượng FontAwesome, vd fa-truck-loading. */
    @Column(name = "ICON", length = 60)
    private String icon;

    /** Đường dẫn màn. */
    @Column(name = "ROUTE", length = 500)
    private String route;

    /** Mở màn danh sách của chứng từ này nếu khác NULL. */
    @Column(name = "DOC_TYPE_CODE", length = 50)
    private String docTypeCode;

    /** Phân hệ: NHAP_HANG | XUAT_HANG | CHAT_LUONG. */
    @Column(name = "MODULE_CODE", length = 50, nullable = false)
    private String moduleCode;

    /** Thứ tự trong nhóm cha. */
    @Column(name = "SORT_ORDER", nullable = false)
    private Integer sortOrder;

    /** Mã quyền yêu cầu, vd NHAP_HANG_VIEW. */
    @Column(name = "PERMISSION", length = 200)
    private String permission;

    /** 1 = Hiện, 0 = Ẩn khỏi menu. */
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
