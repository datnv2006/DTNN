package com.fis.category.service.impl;

import com.fis.category.dto.MenuItemDto;
import com.fis.category.dto.SidebarMenuNodeDto;
import com.fis.category.service.MenuItemService;
import com.fis.category.service.MenuPermissionProvider;
import com.fis.category.service.SidebarMenuService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Sidebar app DTNN gộp 2 nguồn (hanx chốt 26/10 — bỏ hết menu tĩnh ở FE):
 * <ol>
 *   <li>cây {@code MENU_ITEM} đang hiện ({@link MenuItemService#getTree}, đã sắp theo SORT_ORDER);</li>
 *   <li>cây báo cáo ĐẦY ĐỦ của report-service, chèn ngay SAU mục neo
 *       ({@code menu.sidebar.report-anchor-code}, mặc định "Xem/Xuất báo cáo"), cùng cấp với mục neo.</li>
 * </ol>
 * Sau đó lọc quyền MỘT lần qua {@link MenuPermissionProvider}: lá giữ khi mã được cấp, nhóm giữ khi còn
 * ít nhất một con. KHÔNG {@code @Transactional}: không giữ kết nối DB trong lúc chờ report-service.
 */
@Slf4j
@Service
public class SidebarMenuServiceImpl implements SidebarMenuService {

    private final MenuItemService menuItemService;
    private final ReportMenuClient reportMenuClient;
    private final MenuPermissionProvider permissionProvider;
    private final String reportAnchorCode;

    public SidebarMenuServiceImpl(MenuItemService menuItemService,
                                  ReportMenuClient reportMenuClient,
                                  MenuPermissionProvider permissionProvider,
                                  @Value("${menu.sidebar.report-anchor-code:BC_XEM_XUAT}") String reportAnchorCode) {
        this.menuItemService = menuItemService;
        this.reportMenuClient = reportMenuClient;
        this.permissionProvider = permissionProvider;
        this.reportAnchorCode = reportAnchorCode;
    }

    @Override
    public List<SidebarMenuNodeDto> getSidebar() {
        List<SidebarMenuNodeDto> tree = new ArrayList<>(menuItemService.getTree(null).stream().map(this::toNode).toList());
        List<SidebarMenuNodeDto> reports = reportMenuClient.fetchAll().stream().map(this::toReportNode).toList();
        if (!reports.isEmpty() && !insertAfter(tree, reportAnchorCode, reports)) {
            log.warn("Khong thay muc neo {} trong MENU_ITEM, sidebar khong co cay bao cao", reportAnchorCode);
        }
        Optional<Set<String>> granted = permissionProvider.grantedCodes();
        return granted.map(codes -> prune(tree, codes)).orElse(tree);
    }

    private SidebarMenuNodeDto toNode(MenuItemDto item) {
        List<SidebarMenuNodeDto> children = item.getChildren() == null ? new ArrayList<>()
                : new ArrayList<>(item.getChildren().stream().map(this::toNode).toList());
        return SidebarMenuNodeDto.builder()
                .type(SidebarMenuNodeDto.TYPE_MENU)
                .code(item.getCode())
                .label(item.getLabel())
                .icon(item.getIcon())
                .route(item.getRoute())
                .permissionKey(StringUtils.hasText(item.getPermission()) ? item.getPermission().trim() : item.getCode())
                .children(children)
                .build();
    }

    private SidebarMenuNodeDto toReportNode(ReportMenuClient.ReportNode node) {
        boolean group = "GROUP".equals(node.type());
        List<SidebarMenuNodeDto> children = node.children() == null ? new ArrayList<>()
                : new ArrayList<>(node.children().stream().map(this::toReportNode).toList());
        return SidebarMenuNodeDto.builder()
                .type(group ? SidebarMenuNodeDto.TYPE_REPORT_GROUP : SidebarMenuNodeDto.TYPE_REPORT)
                .code(node.code())
                .label(node.name())
                .permissionKey(node.code())
                .children(children)
                .build();
    }

    /** Chèn {@code extra} ngay sau node mã {@code anchorCode} (tìm đệ quy). Không thấy neo trả {@code false}. */
    private static boolean insertAfter(List<SidebarMenuNodeDto> nodes, String anchorCode,
                                       List<SidebarMenuNodeDto> extra) {
        for (int i = 0; i < nodes.size(); i++) {
            SidebarMenuNodeDto node = nodes.get(i);
            if (anchorCode.equalsIgnoreCase(node.getCode())) {
                nodes.addAll(i + 1, extra);
                return true;
            }
            if (insertAfter(node.getChildren(), anchorCode, extra)) {
                return true;
            }
        }
        return false;
    }

    /** Giữ lá có mã được cấp; giữ nhóm khi còn con sau lọc. Trả danh sách MỚI, sửa {@code children} tại chỗ. */
    static List<SidebarMenuNodeDto> prune(List<SidebarMenuNodeDto> nodes, Set<String> granted) {
        List<SidebarMenuNodeDto> kept = new ArrayList<>();
        for (SidebarMenuNodeDto node : nodes) {
            if (node.getChildren().isEmpty()) {
                if (granted.contains(node.getPermissionKey())) {
                    kept.add(node);
                }
                continue;
            }
            node.setChildren(prune(node.getChildren(), granted));
            if (!node.getChildren().isEmpty()) {
                kept.add(node);
            }
        }
        return kept;
    }
}
