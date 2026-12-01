package com.fis.configengine.service.approval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fis.configengine.entity.Warehouse;
import com.fis.configengine.repository.WarehouseRepository;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Kho xuất phát tra người ký = CHÍNH kho trên form (hanx 12/10), không leo lên SITE. Cây mẫu:
 * Chi cục 1 (BRANCH) → Điểm kho 9 (SITE) → Nhà kho 16 (BUILDING); Điểm kho 30 ở nhánh khác.
 */
class DocFormWarehouseTest {

    private DocFormWarehouse formWarehouse;

    @BeforeEach
    void setUp() {
        WarehouseRepository repo = mock(WarehouseRepository.class);
        when(repo.findById(any())).thenReturn(Optional.empty());
        put(repo, 1L, null, "BRANCH");
        put(repo, 9L, 1L, "SITE");
        put(repo, 16L, 9L, "BUILDING");
        put(repo, 30L, 1L, "SITE");
        formWarehouse = new DocFormWarehouse(repo);
    }

    private static void put(WarehouseRepository repo, Long id, Long parentId, String level) {
        Warehouse w = new Warehouse();
        w.setId(id);
        w.setParentId(parentId);
        w.setWhLevel(level);
        when(repo.findById(id)).thenReturn(Optional.of(w));
    }

    private Long start(Map<String, String> attrs) {
        Warehouse w = formWarehouse.fromAttrs(attrs);
        return w == null ? null : w.getId();
    }

    @Test
    void nhaKhoNamDuoiDiemKho_layNhaKho_khongLeoLenSite() {
        assertEquals(16L, start(Map.of("WAREHOUSE_ID", "9", "STOREHOUSE_ID", "16")));
    }

    @Test
    void chiCoMotO_layDungKhoDo_kecaCapTrenSite() {
        assertEquals(16L, start(Map.of("WAREHOUSE_ID", "16")));
        assertEquals(1L, start(Map.of("WAREHOUSE_ID", "1")));
        assertEquals(16L, start(Map.of("STOREHOUSE_ID", "16")));
    }

    @Test
    void haiOKhacNhanh_giuWarehouseId() {
        assertEquals(30L, start(Map.of("WAREHOUSE_ID", "30", "STOREHOUSE_ID", "16")));
    }

    @Test
    void oKhoRongHoacKhongPhaiSoHoacKhongTonTai_boQua() {
        assertEquals(9L, start(Map.of("WAREHOUSE_ID", "9", "STOREHOUSE_ID", "abc")));
        assertEquals(16L, start(Map.of("WAREHOUSE_ID", "999", "STOREHOUSE_ID", "16")));
        assertNull(start(Map.of("WAREHOUSE_ID", " ")));
        assertNull(start(Map.of()));
        assertNull(start(null));
    }
}
