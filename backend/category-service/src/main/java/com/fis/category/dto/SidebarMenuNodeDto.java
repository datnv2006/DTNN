package com.fis.category.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Một node sidebar của API gộp {@code GET /menu-item/sidebar}: mục {@code MENU_ITEM} hoặc nhóm/báo cáo
 * lấy từ report-service. Mọi node đều có {@code code} — khoá để lọc quyền về sau.
 *
 * <p>Node REPORT không mang {@code route}: FE tự dựng {@code /report/viewer/{code}} (có bảng route riêng
 * cho vài báo cáo chất lượng), giữ một nơi duy nhất quyết định đường dẫn báo cáo.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SidebarMenuNodeDto {

    public static final String TYPE_MENU = "MENU";
    public static final String TYPE_REPORT_GROUP = "REPORT_GROUP";
    public static final String TYPE_REPORT = "REPORT";

    /** {@link #TYPE_MENU} · {@link #TYPE_REPORT_GROUP} · {@link #TYPE_REPORT}. */
    private String type;
    private String code;
    private String label;
    private String icon;
    private String route;

    /** Mã chức năng dùng để lọc quyền: {@code MENU_ITEM.PERMISSION} nếu có, không thì {@code code}. */
    @JsonIgnore
    private String permissionKey;

    @Builder.Default
    private List<SidebarMenuNodeDto> children = new ArrayList<>();
}
