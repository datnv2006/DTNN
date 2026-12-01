package com.fis.configengine.service.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.MenuItemProcess;
import com.fis.configengine.repository.MenuItemProcessRepository;

/**
 * Biến đường dẫn của thông báo chứng từ: thiếu {@code menuCode/goods/method} thì màn chứng từ mở bằng route
 * {@code :direction/:id}, không dựng được cây quy trình (hanx báo 12/10 với chứng từ #645).
 */
class DocApprovalNotifyExtraTest {

    private final MenuItemProcessRepository menus = mock(MenuItemProcessRepository.class);
    private final DocApprovalEngineAdapter adapter =
            new DocApprovalEngineAdapter(null, null, null, null, null, null, null, menus, null);

    private static DocHeader doc() {
        DocHeader d = new DocHeader();
        d.setDocHeaderId(645L);
        d.setDocTypeCode("BBBGK");
        d.setDirection("IMPORT");
        d.setProcessKey("NHAP_LTM_DTHAU");
        return d;
    }

    private static MenuItemProcess row(String menu, String goods, String method, Integer status) {
        MenuItemProcess p = new MenuItemProcess();
        p.setMenuCode(menu);
        p.setCategoryCode(goods);
        p.setMethod(method);
        p.setStatus(status);
        return p;
    }

    @Test
    @DisplayName("Tra ngược MENU_ITEM_PROCESS theo PROCESS_KEY, bỏ dòng ngừng dùng, lấy dòng đầu còn hiệu lực")
    void tra_nguoc_menu() {
        when(menus.findByProcessKeyOrderByMenuItemProcessIdAsc("NHAP_LTM_DTHAU")).thenReturn(List.of(
                row("MENU_CU", "LT", "NHAP_DTHAU", 0), row("NHAP_HANG_QT", "LT", "NHAP_DTHAU", 1),
                row("NHAP_HANG_QT", "MUOI", "NHAP_DTHAU", 1)));

        assertThat(adapter.notifyExtra(doc(), null))
                .containsEntry("menuCode", "NHAP_HANG_QT").containsEntry("goods", "LT")
                .containsEntry("method", "NHAP_DTHAU").containsEntry("direction", "IMPORT")
                .containsEntry("docTypeCode", "BBBGK").containsEntry("docHeaderId", 645L);
    }

    @Test
    @DisplayName("Không có quy trình / không map menu -> menuCode rỗng (mẫu rơi về route :direction), không ném")
    void khong_map_menu() {
        DocHeader d = doc();
        d.setProcessKey(null);

        assertThat(adapter.notifyExtra(d, null)).containsEntry("menuCode", "").containsEntry("goods", "")
                .containsEntry("method", "");
    }

    @Test
    @DisplayName("Ưu tiên dòng cùng hình thức với chứng từ")
    void uu_tien_cung_hinh_thuc() {
        DocHeader d = doc();
        d.setMethod("NHAP_MTT");
        when(menus.findByProcessKeyOrderByMenuItemProcessIdAsc("NHAP_LTM_DTHAU")).thenReturn(List.of(
                row("NHAP_HANG_QT", "LT", "NHAP_DTHAU", 1), row("NHAP_HANG_QT", "MUOI", "NHAP_MTT", 1)));

        assertThat(adapter.notifyExtra(d, null)).containsEntry("goods", "MUOI").containsEntry("method", "NHAP_MTT");
    }

    @Test
    @DisplayName("Tra menu lỗi -> không ném, menuCode rỗng (không làm hỏng Gửi duyệt/Phê duyệt)")
    void tra_loi_khong_nem() {
        when(menus.findByProcessKeyOrderByMenuItemProcessIdAsc("NHAP_LTM_DTHAU"))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("db down"));

        assertThat(adapter.notifyExtra(doc(), null)).containsEntry("menuCode", "");
    }
}
