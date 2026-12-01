package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** Tổ hợp menu × loại hàng × hình thức → quy trình (MENU_ITEM_PROCESS, CRUD ở category-service; ở đây chỉ đọc). */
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

    /** Hình thức: mã AP_DOMAIN TYPE={MENU_CODE}_METHOD_{NHÓM}, cùng bộ mã với DOC_HEADER.METHOD. NULL = không phân theo hình thức. */
    @Column(name = "METHOD", length = 30)
    private String method;

    /** Quy trình Flowable — giá trị ghim vào DOC_HEADER.PROCESS_KEY lúc tạo chứng từ. */
    @Column(name = "PROCESS_KEY", length = 255, nullable = false)
    private String processKey;

    @Column(name = "LABEL", length = 255)
    private String label;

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
