package com.fis.inventory.service.impl;

import com.fis.inventory.dto.QualityMonthlyLocationNodeDto;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Suy vị trí từ cây kho cho màn Import báo cáo chất lượng theo tháng. Cây dựng tay trộn CẢ HAI hình thái của DEV: Lô lồng
 * trong Ngăn (L1 trong N2) và Lô ngang hàng Ngăn dưới Nhà kho (L9).
 *
 * <pre>
 * 100 DEPT
 *  └ 1 BRANCH CC1 "Chi cục Hà Nội"
 *     └ 2 SITE DK1 "Điểm kho 1"
 *        ├ 3 BUILDING K1 "Kho 1"
 *        │   ├ 4 COMPARTMENT N1 "Ngăn 1"                 (không chia lô → lưu được)
 *        │   ├ 5 COMPARTMENT N2 "Ngăn 2"                 (chia lô → không lưu được)
 *        │   │   └ 6 LOT L1 "Lô 1"                       (lồng trong Ngăn)
 *        │   └ 7 LOT L9 "Lô 9"                           (ngang hàng Ngăn)
 *        ├ 8 BUILDING K2 "Kho 2" (ngừng dùng)
 *        │   └ 9 COMPARTMENT N5 "Ngăn 5"                 (bị loại vì kho cha ngừng dùng)
 *        └ 10 COMPARTMENT N7 "Ngăn 7"                    (không có Nhà kho → bị loại)
 * </pre>
 */
class QualityMonthlyLocationsTest {

    private WarehouseRepository warehouseRepository;
    private WarehouseTreeHelper treeHelper;
    private QualityMonthlyLocations locations;
    private final Map<Long, Warehouse> all = new LinkedHashMap<>();

    private Warehouse node(long id, String code, String name, Integer parentId, String level, Integer sortOrder, int status) {
        Warehouse warehouse = Warehouse.builder().id(id).code(code).name(name)
                .parentId(parentId == null ? null : parentId.longValue()).whLevel(level)
                .sortOrder(sortOrder).status(status).build();
        all.put(id, warehouse);
        return warehouse;
    }

    @BeforeEach
    void setUp() {
        node(100, "CUC", "Cục DTNN", null, "DEPT", null, 1);
        node(1, "CC1", "Chi cục Hà Nội", 100, WarehouseTreeHelper.BRANCH, 1, 1);
        node(2, "DK1", "Điểm kho 1", 1, WarehouseTreeHelper.SITE, 1, 1);
        node(3, "K1", "Kho 1", 2, WarehouseTreeHelper.BUILDING, 1, 1);
        node(4, "N1", "Ngăn 1", 3, WarehouseTreeHelper.COMPARTMENT, 1, 1);
        node(5, "N2", "Ngăn 2", 3, WarehouseTreeHelper.COMPARTMENT, 2, 1);
        node(6, "L1", "Lô 1", 5, WarehouseTreeHelper.LOT, 1, 1);
        node(7, "L9", "Lô 9", 3, WarehouseTreeHelper.LOT, 3, 1);
        node(8, "K2", "Kho 2", 2, WarehouseTreeHelper.BUILDING, 2, 0);
        node(9, "N5", "Ngăn 5", 8, WarehouseTreeHelper.COMPARTMENT, 1, 1);
        node(10, "N7", "Ngăn 7", 2, WarehouseTreeHelper.COMPARTMENT, 3, 1);

        warehouseRepository = mock(WarehouseRepository.class);
        treeHelper = mock(WarehouseTreeHelper.class);
        when(treeHelper.allNodes()).thenReturn(all);
        // Chuỗi tổ tiên của các nút cần tra: chính nút + mọi cha (đủ để tra tên các cấp).
        when(treeHelper.ancestorsOf(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            Map<Long, Warehouse> chain = new LinkedHashMap<>();
            for (Long id : ids) {
                Warehouse cur = all.get(id);
                while (cur != null && chain.put(cur.getId(), cur) == null) {
                    cur = cur.getParentId() == null ? null : all.get(cur.getParentId());
                }
            }
            return chain;
        });
        when(warehouseRepository.findByParentIdIn(anyList())).thenAnswer(invocation -> {
            List<Long> parents = invocation.getArgument(0);
            return all.values().stream().filter(w -> w.getParentId() != null && parents.contains(w.getParentId())).toList();
        });
        when(warehouseRepository.findByCodeIn(anyList())).thenAnswer(invocation -> {
            List<String> codes = invocation.getArgument(0);
            return all.values().stream().filter(w -> codes.contains(w.getCode())).toList();
        });
        locations = new QualityMonthlyLocations(warehouseRepository, treeHelper);
    }

    // -------------------------------------------------------------------------------------------- hiển thị

    @Test
    void describe_suyChiCucDiemKhoKhoVaTenNganLo() {
        Map<Long, QualityMonthlyLocations.Info> infos = locations.describe(List.of(4L, 6L, 7L));

        QualityMonthlyLocations.Info bin = infos.get(4L);
        assertEquals("N1", bin.binCode());
        assertEquals("Ngăn 1", bin.binName());
        assertEquals("K1", bin.buildingCode());
        assertEquals("Kho 1", bin.buildingName());
        assertEquals("DK1 - Điểm kho 1", bin.siteLabel());
        assertEquals("Chi cục Hà Nội", bin.branchName());
        // Lô lồng trong Ngăn: "Tên ngăn - Tên lô"; Lô ngang hàng Ngăn: chỉ tên lô.
        assertEquals("Ngăn 2 - Lô 1", infos.get(6L).binName());
        assertEquals("Lô 9", infos.get(7L).binName());
        assertEquals("K1", infos.get(6L).buildingCode());
        assertEquals("K1", infos.get(7L).buildingCode());
    }

    @Test
    void describe_idKhongCoTrongCayBiBo_vaRongThiRong() {
        assertEquals(List.of(4L), List.copyOf(locations.describe(Arrays.asList(4L, 999L, null)).keySet()));
        assertTrue(locations.describe(List.of()).isEmpty());
        assertTrue(locations.describe(null).isEmpty());
    }

    // -------------------------------------------------------------------------------------------- Danh mục kho

    @Test
    void allLeaves_chiNganLoLuuDuocCoDuNhaKho_theoThuTuCay() {
        List<QualityMonthlyLocations.LeafRow> rows = locations.allLeaves();

        assertEquals(List.of("N1", "L1", "L9"), rows.stream().map(QualityMonthlyLocations.LeafRow::binCode).toList());
        QualityMonthlyLocations.LeafRow first = rows.get(0);
        assertEquals("CC1", first.branchCode());
        assertEquals("Chi cục Hà Nội", first.branchName());
        assertEquals("DK1", first.siteCode());
        assertEquals("Điểm kho 1", first.siteName());
        assertEquals("K1", first.buildingCode());
        assertEquals("Kho 1", first.buildingName());
        assertFalse(first.lot(), "Ngăn không chia lô");
        assertTrue(rows.get(1).lot());
        assertEquals("Ngăn 2 - Lô 1", rows.get(1).binName());
    }

    @Test
    void allLeaves_boNganDaChiaLo_khoNgungDung_vaNganKhongThuocNhaKho() {
        List<String> codes = locations.allLeaves().stream().map(QualityMonthlyLocations.LeafRow::binCode).toList();

        assertFalse(codes.contains("N2"), "Ngăn đã chia lô phải nhập mã lô");
        assertFalse(codes.contains("N5"), "Nhà kho ngừng dùng kéo theo mọi con");
        assertFalse(codes.contains("N7"), "Ngăn nằm thẳng dưới Điểm kho không có Nhà kho");
    }

    // -------------------------------------------------------------------------------------------- nhập file

    @Test
    void importLookup_nhapDungMaVaTraDungViTri() {
        QualityMonthlyLocations.ImportLookup lookup = locations.importLookup(List.of("k1", "N1", "l1", "L9", "N2"));

        assertTrue(lookup.resolve("K1", "N1").valid());
        assertEquals(4L, lookup.resolve("k1", "n1").leaf().getId(), "mã không phân biệt hoa/thường");
        assertEquals(6L, lookup.resolve("K1", "L1").leaf().getId());
        assertEquals(7L, lookup.resolve("K1", "L9").leaf().getId());
    }

    @Test
    void importLookup_nganDaChiaLoPhaiNhapMaLo_vaMaSaiBaoDungKhoaLoi() {
        QualityMonthlyLocations.ImportLookup lookup = locations.importLookup(List.of("K1", "N2", "ZZ", "DK1", "N1"));

        assertEquals("qualityMonthly.import.compartmentHasLots", lookup.resolve("K1", "N2").errorKey());
        assertEquals("qualityMonthly.import.buildingNotFound", lookup.resolve("ZZ", "N1").errorKey());
        // DK1 là Điểm kho, không phải nhà kho.
        assertEquals("qualityMonthly.import.buildingNotFound", lookup.resolve("DK1", "N1").errorKey());
        assertEquals("qualityMonthly.import.binNotFound", lookup.resolve("K1", "ZZ").errorKey());
        assertNull(lookup.resolve("K1", "N2").leaf());
    }

    @Test
    void importLookup_khoNgungDungKhongNhanDang() {
        QualityMonthlyLocations.ImportLookup lookup = locations.importLookup(List.of("K2", "N5"));

        assertEquals("qualityMonthly.import.buildingNotFound", lookup.resolve("K2", "N5").errorKey());
    }

    @Test
    void importLookup_nganKhongThuocNhaKhoDaNhap() {
        // Dựng thêm Nhà kho K3 cùng Điểm kho nhưng Ngăn N1 thuộc K1.
        node(11, "K3", "Kho 3", 2, WarehouseTreeHelper.BUILDING, 4, 1);
        QualityMonthlyLocations.ImportLookup lookup = locations.importLookup(List.of("K3", "N1"));

        assertEquals("qualityMonthly.import.binNotInBuilding", lookup.resolve("K3", "N1").errorKey());
    }

    // -------------------------------------------------------------------------------------------- cây chọn

    private static List<String> codes(List<QualityMonthlyLocationNodeDto> nodes) {
        List<String> out = new ArrayList<>();
        for (QualityMonthlyLocationNodeDto node : nodes) {
            out.add(node.getCode());
            out.addAll(codes(node.getChildren()));
        }
        return out;
    }

    @Test
    void tree_chiGomNhanhDanTinNganLoUngVien_boCapCuc() {
        List<QualityMonthlyLocationNodeDto> roots = locations.tree(List.of(4L, 6L), null);

        assertEquals(1, roots.size(), "cây bắt đầu từ Chi cục, bỏ cấp Cục");
        assertEquals("CC1", roots.get(0).getCode());
        assertEquals(List.of("CC1", "DK1", "K1", "N1", "N2", "L1"), codes(roots));
    }

    @Test
    void tree_nutLuuDuocDanhDauLeaf_nutCapCaoThiKhong() {
        List<QualityMonthlyLocationNodeDto> roots = locations.tree(List.of(4L, 6L, 7L), null);
        Map<String, QualityMonthlyLocationNodeDto> byCode = flatten(roots);

        assertTrue(byCode.get("N1").isLeaf());
        assertTrue(byCode.get("L1").isLeaf());
        assertTrue(byCode.get("L9").isLeaf());
        assertFalse(byCode.get("N2").isLeaf(), "Ngăn đã chia lô chọn tiếp tới Lô");
        assertFalse(byCode.get("K1").isLeaf());
        assertFalse(byCode.get("CC1").isLeaf());
    }

    @Test
    void tree_luonKemViTriDangLuuDuHetTon() {
        // Ứng viên chỉ có L1 nhưng bản ghi đang lưu ở N1: N1 vẫn hiện để mở bản cũ còn thấy vị trí.
        List<QualityMonthlyLocationNodeDto> roots = locations.tree(List.of(6L), 4L);

        assertEquals(List.of("CC1", "DK1", "K1", "N1", "N2", "L1"), codes(roots));
        assertTrue(flatten(roots).get("N1").isLeaf());
    }

    @Test
    void tree_viTriDangLuuLaNutCapCao_vanHienDeKhongMatViTri() {
        List<QualityMonthlyLocationNodeDto> roots = locations.tree(List.of(4L), 3L);

        QualityMonthlyLocationNodeDto building = flatten(roots).get("K1");
        assertFalse(building.isLeaf());
        assertEquals(List.of("N1"), building.getChildren().stream().map(QualityMonthlyLocationNodeDto::getCode).toList());
    }

    @Test
    void tree_khongCoUngVienThiRong() {
        assertTrue(locations.tree(List.of(), null).isEmpty());
        assertTrue(locations.tree(null, null).isEmpty());
    }

    private static Map<String, QualityMonthlyLocationNodeDto> flatten(List<QualityMonthlyLocationNodeDto> roots) {
        Map<String, QualityMonthlyLocationNodeDto> out = new LinkedHashMap<>();
        for (QualityMonthlyLocationNodeDto node : roots) {
            out.put(node.getCode(), node);
            out.putAll(flatten(node.getChildren()));
        }
        return out.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a,
                LinkedHashMap::new));
    }
}
