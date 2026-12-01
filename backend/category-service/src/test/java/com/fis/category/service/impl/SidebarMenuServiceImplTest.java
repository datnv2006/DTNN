package com.fis.category.service.impl;

import com.fis.category.dto.MenuItemDto;
import com.fis.category.dto.SidebarMenuNodeDto;
import com.fis.category.service.MenuItemService;
import com.fis.category.service.MenuPermissionProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Gộp cây MENU_ITEM + cây báo cáo, và lọc quyền một chỗ (hanx chốt 26/10). */
class SidebarMenuServiceImplTest {

    private MenuItemService menuItemService;
    private ReportMenuClient reportMenuClient;
    private MenuPermissionProvider permissionProvider;
    private SidebarMenuServiceImpl service;

    @BeforeEach
    void setUp() {
        menuItemService = mock(MenuItemService.class);
        reportMenuClient = mock(ReportMenuClient.class);
        permissionProvider = mock(MenuPermissionProvider.class);
        service = new SidebarMenuServiceImpl(menuItemService, reportMenuClient, permissionProvider, "BC_XEM_XUAT");
        when(permissionProvider.grantedCodes()).thenReturn(Optional.empty());
        when(menuItemService.getTree(null)).thenReturn(menuTree());
        when(reportMenuClient.fetchAll()).thenReturn(List.of(
                new ReportMenuClient.ReportNode("GROUP", "NHOM_CL", "Chất lượng",
                        List.of(new ReportMenuClient.ReportNode("REPORT", "CLGNK", "BC CL nhập", null))),
                new ReportMenuClient.ReportNode("REPORT", "BC_LE", "BC lẻ", null)));
    }

    private static MenuItemDto item(String code, String route, MenuItemDto... children) {
        return MenuItemDto.builder().code(code).label("Nhãn " + code).route(route)
                .children(new ArrayList<>(List.of(children))).build();
    }

    /** Việc của tôi · Báo cáo > [Xem/Xuất, Lịch sử] · Hệ thống > [Quản lý menu]. */
    private static List<MenuItemDto> menuTree() {
        return List.of(
                item("VIEC_CUA_TOI", "/"),
                item("BAO_CAO", null, item("BC_XEM_XUAT", "/report/viewer"), item("BC_LICH_SU", "/report/history")),
                item("HE_THONG", null, item("HT_QUAN_LY_MENU", "/menu-item")));
    }

    private static List<String> codes(List<SidebarMenuNodeDto> nodes) {
        return nodes.stream().map(SidebarMenuNodeDto::getCode).toList();
    }

    @Test
    @DisplayName("Cây báo cáo chèn ngay sau mục neo Xem/Xuất, trước Lịch sử")
    void chenBaoCaoSauMucNeo() {
        List<SidebarMenuNodeDto> tree = service.getSidebar();

        assertThat(codes(tree)).containsExactly("VIEC_CUA_TOI", "BAO_CAO", "HE_THONG");
        SidebarMenuNodeDto baoCao = tree.get(1);
        assertThat(codes(baoCao.getChildren())).containsExactly("BC_XEM_XUAT", "NHOM_CL", "BC_LE", "BC_LICH_SU");
        SidebarMenuNodeDto nhom = baoCao.getChildren().get(1);
        assertThat(nhom.getType()).isEqualTo(SidebarMenuNodeDto.TYPE_REPORT_GROUP);
        assertThat(nhom.getChildren().get(0).getType()).isEqualTo(SidebarMenuNodeDto.TYPE_REPORT);
        assertThat(tree.get(0).getType()).isEqualTo(SidebarMenuNodeDto.TYPE_MENU);
        assertThat(tree.get(0).getRoute()).isEqualTo("/");
    }

    @Test
    @DisplayName("report-service hỏng (cây rỗng) ⇒ vẫn trả đủ MENU_ITEM")
    void reportServiceHong_vanCoMenuItem() {
        when(reportMenuClient.fetchAll()).thenReturn(List.of());

        List<SidebarMenuNodeDto> tree = service.getSidebar();

        assertThat(codes(tree.get(1).getChildren())).containsExactly("BC_XEM_XUAT", "BC_LICH_SU");
    }

    @Test
    @DisplayName("Không có mục neo ⇒ bỏ cây báo cáo, không ném lỗi")
    void khongCoMucNeo_boCayBaoCao() {
        service = new SidebarMenuServiceImpl(menuItemService, reportMenuClient, permissionProvider, "KHONG_CO");

        List<SidebarMenuNodeDto> tree = service.getSidebar();

        assertThat(codes(tree.get(1).getChildren())).containsExactly("BC_XEM_XUAT", "BC_LICH_SU");
    }

    @Test
    @DisplayName("Có quyền: giữ lá được cấp, cắt nhóm rỗng — áp cả lá MENU_ITEM lẫn báo cáo")
    void locQuyen_catNhomRong() {
        when(permissionProvider.grantedCodes()).thenReturn(Optional.of(Set.of("VIEC_CUA_TOI", "BC_XEM_XUAT", "CLGNK")));

        List<SidebarMenuNodeDto> tree = service.getSidebar();

        assertThat(codes(tree)).containsExactly("VIEC_CUA_TOI", "BAO_CAO");
        assertThat(codes(tree.get(1).getChildren())).containsExactly("BC_XEM_XUAT", "NHOM_CL");
        assertThat(codes(tree.get(1).getChildren().get(1).getChildren())).containsExactly("CLGNK");
    }

    @Test
    @DisplayName("MENU_ITEM.PERMISSION có giá trị thì lọc theo nó, không theo MENU_CODE")
    void permissionCotUuTienHonMa() {
        MenuItemDto menu = item("HT_QUAN_LY_MENU", "/menu-item");
        menu.setPermission("QTHT_MENU");
        when(menuItemService.getTree(null)).thenReturn(List.of(item("HE_THONG", null, menu)));
        when(permissionProvider.grantedCodes()).thenReturn(Optional.of(Set.of("QTHT_MENU")));

        assertThat(codes(service.getSidebar())).containsExactly("HE_THONG");
    }

    @Test
    @DisplayName("Tập quyền rỗng ⇒ sidebar rỗng (fail-closed)")
    void tapQuyenRong_sidebarRong() {
        when(permissionProvider.grantedCodes()).thenReturn(Optional.of(Set.of()));

        assertThat(service.getSidebar()).isEmpty();
    }
}
