package com.fis.inventory.model;

import com.fis.inventory.model.QualityMonthlyTemplate.HeaderCell;
import com.fis.inventory.model.QualityMonthlyTemplate.TableColumn;
import org.apache.poi.ss.util.CellRangeAddress;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Khai báo 3 mẫu (Gạo / Thóc / Muối) phải TỰ NHẤT QUÁN: một chỗ sai độ rộng / ô gộp là FE vẽ lệch bảng và file mẫu xuất
 * ra sai tiêu đề mà không có compiler nào báo.
 */
class QualityMonthlyTemplateTest {

    @Test
    void forGoodsName_khopTheoTenBoDauKhongPhanBietHoaThuong() {
        assertSame(QualityMonthlyTemplate.GAO, QualityMonthlyTemplate.forGoodsName("Gạo tẻ"));
        assertSame(QualityMonthlyTemplate.GAO, QualityMonthlyTemplate.forGoodsName("  gao   TE "));
        assertSame(QualityMonthlyTemplate.THOC, QualityMonthlyTemplate.forGoodsName("Thóc tẻ"));
        assertSame(QualityMonthlyTemplate.MUOI, QualityMonthlyTemplate.forGoodsName("Muối ăn"));
        assertNull(QualityMonthlyTemplate.forGoodsName("Ngô"));
        assertNull(QualityMonthlyTemplate.forGoodsName(null));
        // Tên hàng cấp quy cách ("Gạo tẻ hạt dài…") không phải tên hàng có mẫu.
        assertNull(QualityMonthlyTemplate.forGoodsName("Gạo tẻ hạt dài 10% tấm"));
    }

    @Test
    void byCode_khongPhanBietHoaThuong() {
        assertSame(QualityMonthlyTemplate.THOC, QualityMonthlyTemplate.byCode("thoc"));
        assertNull(QualityMonthlyTemplate.byCode("XYZ"));
    }

    @Test
    void normalize_boDauGomKhoangTrang() {
        assertEquals("muoi an", QualityMonthlyTemplate.normalize("  Muối   Ăn "));
        assertEquals("duong", QualityMonthlyTemplate.normalize("Đường"));
        assertEquals("", QualityMonthlyTemplate.normalize(null));
    }

    @Test
    void substitute_thayBienDanhMucHoacDungChuDuPhong() {
        assertEquals("ĐVT: Tấn", QualityMonthlyTemplate.substitute("ĐVT: {UNIT:11|tấn}",
                key -> "UNIT:11".equals(key) ? "Tấn" : null));
        assertEquals("ĐVT: tấn", QualityMonthlyTemplate.substitute("ĐVT: {UNIT:11|tấn}", key -> null));
        assertEquals("ĐVT: tấn", QualityMonthlyTemplate.substitute("ĐVT: {UNIT:11|tấn}", key -> "  "));
        assertEquals("không có biến", QualityMonthlyTemplate.substitute("không có biến", key -> "x"));
        assertEquals("BQ AST - Đổ rời - Đóng bao",
                QualityMonthlyTemplate.substitute("BQ AST - {PADDY_SPEC:0|Đổ rời} - {PADDY_SPEC:1|Đóng bao}", key -> null));
        assertNull(QualityMonthlyTemplate.substitute(null, key -> null));
    }

    @Test
    void substitute_lowerEpChuThuongKhiLayTheoBanGhi() {
        // Danh mục UNIT mã 11 tên "Tấn", md ghi nguyên văn "ĐVT: tấn".
        assertEquals("ĐVT: tấn", QualityMonthlyTemplate.substitute("ĐVT: {UNIT:11|tấn|lower}",
                key -> "UNIT:11".equals(key) ? "Tấn" : null));
        assertEquals("ĐVT: tấn", QualityMonthlyTemplate.substitute("ĐVT: {UNIT:11|tấn|lower}", key -> null));
        // Không có `lower` thì giữ nguyên chữ hoa của bản ghi.
        assertEquals("ĐVT: Tấn", QualityMonthlyTemplate.substitute("ĐVT: {UNIT:11|tấn}", key -> "Tấn"));
        assertEquals("Đổ rời", QualityMonthlyTemplate.substitute("{PADDY_SPEC:0|Đổ rời}", key -> "Đổ rời"));
    }

    @Test
    void nhanDonViTinhCuaBangLaChuThuongDungMd() {
        QualityMonthlyTemplate gao = QualityMonthlyTemplate.GAO.resolve(key -> "UNIT:11".equals(key) ? "Tấn" : null);
        assertEquals("ĐVT: tấn", gao.unitLabel());
    }

    @Test
    void resolve_thayBienTrongMoiNhan() {
        QualityMonthlyTemplate resolved = QualityMonthlyTemplate.THOC.resolve(
                key -> "PADDY_SPEC:0".equals(key) ? "Hàng rời" : null);
        assertEquals("ĐVT: tấn", resolved.unitLabel());
        assertEquals("BQ AST - Hàng rời", resolved.input("QTY_AST_BULK").label());
        assertEquals("BQ AST - Đóng bao", resolved.input("QTY_AST_BAG").label());
        assertTrue(resolved.importHeader().get(2).contains("Hàng rời"));
        // Không còn biến nào sót lại.
        for (List<String> row : resolved.importHeader()) {
            row.stream().filter(java.util.Objects::nonNull).forEach(cell -> assertTrue(!cell.contains("{"), cell));
        }
    }

    // -------------------------------------------------------------------------------------------- nhất quán từng mẫu

    @Test
    void fileNhap_soCotKhopHaiMuoiBayCotTheoMd() {
        assertEquals(14, QualityMonthlyTemplate.GAO.inputs().size(), "Gạo A→N");
        assertEquals(18, QualityMonthlyTemplate.THOC.inputs().size(), "Thóc A→R");
        assertEquals(9, QualityMonthlyTemplate.MUOI.inputs().size(), "Muối A→I");
    }

    @Test
    void fileNhap_tieuDeOGopVaDoRongKhop() {
        for (QualityMonthlyTemplate template : QualityMonthlyTemplate.ALL) {
            String name = template.code();
            int columns = template.inputs().size();
            int tiers = template.importHeader().size();
            assertEquals(tiers + 1, template.importHeights().size(), name + ": chiều cao theo số tầng tiêu đề + dòng ví dụ");
            assertEquals(columns, template.importWidths().size(), name + ": độ rộng theo số cột");
            assertEquals(columns, template.importAligns().size(), name + ": căn lề theo số cột");

            boolean[][] merged = new boolean[tiers][columns];
            for (String range : template.importMerges()) {
                CellRangeAddress address = CellRangeAddress.valueOf(range);
                assertTrue(address.getLastRow() < tiers && address.getLastColumn() < columns, name + ": ô gộp ngoài bảng " + range);
                for (int r = address.getFirstRow(); r <= address.getLastRow(); r++) {
                    for (int c = address.getFirstColumn(); c <= address.getLastColumn(); c++) {
                        assertTrue(!merged[r][c], name + ": ô gộp chồng nhau tại " + range);
                        merged[r][c] = true;
                        boolean topLeft = r == address.getFirstRow() && c == address.getFirstColumn();
                        String label = template.importHeader().get(r).get(c);
                        if (topLeft) {
                            assertNotNull(label, name + ": ô trên-trái của " + range + " phải có nhãn");
                        } else {
                            assertNull(label, name + ": ô bị gộp trong " + range + " phải null, đang là " + label);
                        }
                    }
                }
            }
            for (int r = 0; r < tiers; r++) {
                assertEquals(columns, template.importHeader().get(r).size(), name + ": tầng " + r + " đủ số cột");
                for (int c = 0; c < columns; c++) {
                    if (!merged[r][c]) {
                        assertNotNull(template.importHeader().get(r).get(c), name + ": ô (" + r + "," + c + ") không gộp phải có nhãn");
                    }
                }
            }
        }
    }

    @Test
    void bang_moiOTieuDeDatDungCotVaOLaChamDay() {
        for (QualityMonthlyTemplate template : QualityMonthlyTemplate.ALL) {
            String name = template.code();
            List<List<HeaderCell>> header = template.tableHeader();
            List<TableColumn> columns = template.tableColumns();
            int tiers = header.size();
            int width = columns.size();
            assertEquals(width + 1, template.exportWidths().size(), name + ": độ rộng xuất = TT + cột lá");

            boolean[][] grid = new boolean[tiers][width];
            Set<String> leafKeys = new HashSet<>();
            for (int tier = 0; tier < tiers; tier++) {
                int column = 0;
                for (HeaderCell cell : header.get(tier)) {
                    while (column < width && grid[tier][column]) {
                        column++;
                    }
                    assertTrue(column < width, name + ": tầng " + tier + " tràn bảng");
                    assertTrue(cell.colSpan() >= 1 && cell.rowSpan() >= 1, name + ": span phải ≥ 1");
                    for (int r = tier; r < tier + cell.rowSpan(); r++) {
                        for (int c = column; c < column + cell.colSpan(); c++) {
                            assertTrue(r < tiers && c < width, name + ": ô \"" + cell.label() + "\" tràn bảng");
                            assertTrue(!grid[r][c], name + ": ô \"" + cell.label() + "\" chồng lên ô khác");
                            grid[r][c] = true;
                        }
                    }
                    if (cell.columnKey() != null) {
                        // Ô lá: đúng cột dữ liệu, rộng 1 cột, kéo tới tầng cuối.
                        assertEquals(1, cell.colSpan(), name + ": ô lá " + cell.columnKey() + " rộng 1 cột");
                        assertEquals(tiers, tier + cell.rowSpan(), name + ": ô lá " + cell.columnKey() + " phải kéo tới tầng cuối");
                        assertEquals(columns.get(column).key(), cell.columnKey(),
                                name + ": ô lá " + cell.label() + " đặt sai cột dữ liệu");
                        assertTrue(leafKeys.add(cell.columnKey()), name + ": khoá lá trùng " + cell.columnKey());
                    }
                    column += cell.colSpan();
                }
            }
            for (int r = 0; r < tiers; r++) {
                for (int c = 0; c < width; c++) {
                    assertTrue(grid[r][c], name + ": ô (" + r + "," + c + ") của tiêu đề bảng bị hở");
                }
            }
            assertEquals(width, leafKeys.size(), name + ": mọi cột dữ liệu phải có đúng một ô lá");
        }
    }

    @Test
    void bang_moiCotDuLieuCoNguon() {
        // Khoá cột nào cũng phải suy ra được từ dữ liệu: cột nhập, cột tính sẵn, hoặc <MÃ>_NAME của cột mã.
        Set<String> derived = Set.of("chiCuc", "diemKho", "tenKho", "tenNganLo", "tenHang", "tong", "anToan", "khongAnToan",
                "ngayXuat", "luongXuat", "nguoiImport", "ngayImport");
        for (QualityMonthlyTemplate template : QualityMonthlyTemplate.ALL) {
            for (TableColumn column : template.tableColumns()) {
                String key = column.key();
                boolean known = derived.contains(key) || template.input(key) != null
                        || (key.endsWith("_NAME") && template.input(key.substring(0, key.length() - 5)) != null
                        && template.input(key.substring(0, key.length() - 5)).type() == QualityMonthlyTemplate.ColumnType.CODE);
                assertTrue(known, template.code() + ": cột bảng \"" + key + "\" không có nguồn dữ liệu");
                if (column.secondaryKey() != null) {
                    assertEquals("maNganLo", column.secondaryKey());
                }
            }
        }
    }

    @Test
    void cotLuongVaCotAnToanLaCotNhapCuaMau() {
        for (QualityMonthlyTemplate template : QualityMonthlyTemplate.ALL) {
            for (String code : template.quantityCodes()) {
                assertNotNull(template.input(code), template.code() + ": cột lượng " + code);
                assertEquals(QualityMonthlyTemplate.ColumnType.NUMBER, template.input(code).type());
            }
            for (String code : template.safetyCodes()) {
                assertNotNull(template.input(code), template.code() + ": cột cảm quan " + code);
                assertEquals(QualityMonthlyTemplate.ColumnType.CODE, template.input(code).type());
                assertTrue(template.input(code).required(), "mã cảm quan bắt buộc");
            }
            if (template.liveInsectCode() != null) {
                assertNotNull(template.input(template.liveInsectCode()));
            }
            assertNotNull(template.input(QualityMonthlyTemplate.COL_CONCLUSION), template.code() + " có cột Kết luận");
            assertTrue(!template.input(QualityMonthlyTemplate.COL_CONCLUSION).required(), "Kết luận không bắt buộc");
        }
    }

    @Test
    void cotNhapDauTienLaMaKhoVaMaNganLo() {
        for (QualityMonthlyTemplate template : QualityMonthlyTemplate.ALL) {
            assertEquals(QualityMonthlyTemplate.COL_BUILDING, template.inputs().get(0).code());
            assertEquals(QualityMonthlyTemplate.COL_LOT, template.inputs().get(1).code());
            assertEquals(2, template.inputs().stream().filter(QualityMonthlyTemplate.InputColumn::isLocation).count());
            assertTrue(template.inputs().get(0).required() && template.inputs().get(1).required());
        }
    }

    @Test
    void editableColumns_boHaiCotViTri_vaStoredAsValueBoNgayVaGhiChu() {
        QualityMonthlyTemplate gao = QualityMonthlyTemplate.GAO;
        assertEquals(gao.inputs().size() - 2, gao.editableColumns().size());
        assertTrue(gao.editableColumns().stream().noneMatch(QualityMonthlyTemplate.InputColumn::isLocation));
        assertTrue(!gao.input("CHECK_DATE").storedAsValue());
        assertTrue(!gao.input("NOTE").storedAsValue());
        assertTrue(gao.input("QTY_N2").storedAsValue());
    }

    @Test
    void ghiChuToiDa1000VaCotChuToiDa100Ky_tu() {
        assertEquals(1000, QualityMonthlyTemplate.GAO.input("NOTE").maxLength());
        assertEquals(100, QualityMonthlyTemplate.GAO.input("NEG_PRESSURE").maxLength());
        assertEquals(100, QualityMonthlyTemplate.THOC.input("FUMIGANT").maxLength());
    }

    @Test
    void appliesTo_vaTenFileMau() {
        assertTrue(QualityMonthlyTemplate.GAO.appliesTo("gao te"));
        assertEquals("Mau-import-ket-qua-kiem-tra-muoi.xlsx", QualityMonthlyTemplate.MUOI.templateFileName());
        assertEquals("Cột I, J, L sheet Gạo", QualityMonthlyTemplate.GAO.conclusionUsedFor());
    }
}
