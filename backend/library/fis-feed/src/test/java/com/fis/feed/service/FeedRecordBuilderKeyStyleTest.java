package com.fis.feed.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedFieldDef;
import com.fis.feed.model.FeedKind;
import com.fis.feed.model.SourceRecord;
import com.fis.feed.model.SourceRecord.GridRow;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Spec §9: mọi khoá của bản tin theo KEY_STYLE, giá trị không đổi. */
class FeedRecordBuilderKeyStyleTest {

    private final FeedRecordBuilder builder = new FeedRecordBuilder();

    private static FeedFieldDef f(String grid, String ref, String name, String slot) {
        return new FeedFieldDef(null, grid, ref, name, slot, 1);
    }

    /** Cấu hình khai tên kiểu TRỘN (snake + camel) để chứng minh chuẩn hoá thật sự chạy. */
    private static FeedDefinition def(String style) {
        return new FeedDefinition(1L, FeedKind.DOC, "PNK", null, List.of(), "pl28_phieu_nhap_kho", "QLHDT", "1.0", "dwh",
                "dtnn.dwh.pl28_phieu_nhap_kho", true, List.of(
                f(null, "soPhieu", "so_phieu", "MAIN"),
                f(null, "nguoiGiao", "nguoiGiaoHang", "DATA"),
                f("chiTiet", null, "pl28_chi_tiet_phieu_nhap_kho", "GRID"),
                f("chiTiet", "matHang", "matHang", "MAIN"),
                f("chiTiet", "ghiChu", "ghi_chu", "DATA")), style);
    }

    private static SourceRecord sampleRecord() {
        Map<String, Object> head = new LinkedHashMap<>();
        head.put("soPhieu", "PNK-001");
        head.put("nguoiGiao", "Nguyễn A");
        Map<String, Object> cells = new LinkedHashMap<>();
        cells.put("matHang", 88L);
        cells.put("ghiChu", "ghi_chu_gia_tri");
        return new SourceRecord("123", false, "DaDuyet", OffsetDateTime.parse("2026-11-02T10:15:00+07:00"), head,
                Map.of("chiTiet", List.of(new GridRow(1, cells))));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> m(Object o) {
        return (Map<String, Object>) o;
    }

    private static List<String> allKeys(JsonNode node) {
        List<String> keys = new ArrayList<>();
        if (node.isObject()) {
            for (Iterator<Map.Entry<String, JsonNode>> it = node.fields(); it.hasNext(); ) {
                Map.Entry<String, JsonNode> e = it.next();
                keys.add(e.getKey());
                keys.addAll(allKeys(e.getValue()));
            }
        } else if (node.isArray()) {
            node.forEach(n -> keys.addAll(allKeys(n)));
        }
        return keys;
    }

    @Test
    void camelDoiMoiKhoaNhungGiuNguyenGiaTri() {
        Map<String, Object> msg = builder.build(def("CAMEL"), sampleRecord());

        assertThat(msg).containsEntry("bang", "pl28_phieu_nhap_kho") // GIÁ TRỊ giữ nguyên
                .containsEntry("maNguon", "QLHDT").containsEntry("khoaNguon", "123").containsEntry("phienBan", "1.0")
                .containsEntry("ngayCapNhatNguon", "2026-11-02T10:15:00+07:00").containsEntry("daXoa", false)
                .containsEntry("trangThaiNguon", "DaDuyet").containsEntry("soPhieu", "PNK-001");
        assertThat(m(msg.get("duLieu"))).containsEntry("nguoiGiaoHang", "Nguyễn A");
        List<?> rows = (List<?>) msg.get("pl28ChiTietPhieuNhapKho");
        Map<String, Object> row = m(rows.getFirst());
        assertThat(row).containsEntry("soDong", 1).containsEntry("matHang", 88L);
        assertThat(m(row.get("duLieu"))).containsEntry("ghiChu", "ghi_chu_gia_tri"); // giá trị snake KHÔNG bị đổi
        // không còn khoá snake nào ở bất kỳ mức nào
        JsonNode tree = FeedRecordBuilder.toTree(msg);
        assertThat(allKeys(tree)).noneMatch(k -> k.contains("_"));
        assertThat(msg).doesNotContainKeys("ma_nguon", "khoa_nguon", "phien_ban", "du_lieu", "pl28_chi_tiet_phieu_nhap_kho");
    }

    @Test
    void snakeDoiMoiKhoaVeSnakeKeCaTenKhaiBangCamel() {
        Map<String, Object> msg = builder.build(def("SNAKE"), sampleRecord());

        assertThat(msg.keySet()).containsExactly("bang", "ma_nguon", "khoa_nguon", "phien_ban", "ngay_cap_nhat_nguon",
                "da_xoa", "trang_thai_nguon", "so_phieu", "du_lieu", "pl28_chi_tiet_phieu_nhap_kho");
        assertThat(m(msg.get("du_lieu"))).containsOnlyKeys("nguoi_giao_hang");
        Map<String, Object> row = m(((List<?>) msg.get("pl28_chi_tiet_phieu_nhap_kho")).getFirst());
        assertThat(row.keySet()).containsExactly("so_dong", "mat_hang", "du_lieu");
        assertThat(m(row.get("du_lieu"))).containsOnlyKeys("ghi_chu");
    }

    @Test
    void snakeKhongDoiSoVoiTruocKhiCoKeyStyle() {
        // 78 seed khai tên snake: cùng định nghĩa không chỉ định kiểu (constructor cũ) ⇒ bản tin y hệt SNAKE tường minh
        FeedDefinition legacy = new FeedDefinition(1L, FeedKind.DOC, "PNK", null, List.of(), "pl28_phieu_nhap_kho",
                "QLHDT", "1.0", "dwh", "t", true, List.of(
                f(null, "soPhieu", "so_phieu", "MAIN"), f(null, "nguoiGiao", "nguoi_giao_hang", "DATA"),
                f("chiTiet", null, "chi_tiet_phieu_nhap_kho", "GRID"), f("chiTiet", "matHang", "mat_hang", "MAIN")));
        FeedDefinition explicit = new FeedDefinition(1L, FeedKind.DOC, "PNK", null, List.of(), "pl28_phieu_nhap_kho",
                "QLHDT", "1.0", "dwh", "t", true, legacy.fields(), "SNAKE");

        assertThat(legacy.keyStyle()).isEqualTo("SNAKE");
        Map<String, Object> a = builder.build(legacy, sampleRecord());
        assertThat(FeedRecordBuilder.toTree(a)).isEqualTo(FeedRecordBuilder.toTree(builder.build(explicit, sampleRecord())));
        assertThat(a.keySet()).containsExactly("bang", "ma_nguon", "khoa_nguon", "phien_ban", "ngay_cap_nhat_nguon",
                "da_xoa", "trang_thai_nguon", "so_phieu", "du_lieu", "chi_tiet_phieu_nhap_kho");
    }

    @Test
    void camelXoaCungChiCoEnvelopeDaXoaVaKhongCoTrangThai() {
        Map<String, Object> msg = builder.buildDeleted(def("CAMEL"), "9");

        assertThat(msg).containsOnlyKeys("bang", "maNguon", "khoaNguon", "phienBan", "ngayCapNhatNguon", "daXoa")
                .containsEntry("daXoa", true).containsEntry("khoaNguon", "9");
    }

    @Test
    void camelMangRongVaTruongNullVanDungKhoa() {
        SourceRecord rec = new SourceRecord("5", false, null, null, Map.of(), Map.of());
        Map<String, Object> msg = builder.build(def("CAMEL"), rec);

        assertThat(msg).containsEntry("soPhieu", null).containsEntry("pl28ChiTietPhieuNhapKho", List.of());
        assertThat(m(msg.get("duLieu"))).containsEntry("nguoiGiaoHang", null);
    }

    @Test
    void enCamelBanTinTiengAnhDayDu() {
        Map<String, Object> msg = builder.build(def("EN_CAMEL"), sampleRecord());

        assertThat(msg.keySet()).containsExactly("table", "sourceCode", "sourceKey", "schemaVersion", "sourceUpdatedAt",
                "deleted", "sourceStatus", "soPhieu", "data", "pl28ChiTietPhieuNhapKho");
        assertThat(msg).containsEntry("table", "pl28_phieu_nhap_kho").containsEntry("sourceCode", "QLHDT")
                .containsEntry("sourceKey", "123").containsEntry("schemaVersion", "1.0")
                .containsEntry("sourceUpdatedAt", "2026-11-02T10:15:00+07:00").containsEntry("deleted", false)
                .containsEntry("sourceStatus", "DaDuyet").containsEntry("soPhieu", "PNK-001");
        assertThat(m(msg.get("data"))).containsOnlyKeys("nguoiGiaoHang").containsEntry("nguoiGiaoHang", "Nguyễn A");
        Map<String, Object> row = m(((List<?>) msg.get("pl28ChiTietPhieuNhapKho")).getFirst());
        assertThat(row.keySet()).containsExactly("rowNo", "matHang", "data");
        assertThat(row).containsEntry("rowNo", 1).containsEntry("matHang", 88L);
        assertThat(m(row.get("data"))).containsEntry("ghiChu", "ghi_chu_gia_tri");
        assertThat(allKeys(FeedRecordBuilder.toTree(msg))).noneMatch(k -> k.contains("_"));
        assertThat(msg).doesNotContainKeys("bang", "maNguon", "khoaNguon", "duLieu", "ma_nguon");
    }

    @Test
    void enCamelXoaCungVaTruongNull() {
        Map<String, Object> deleted = builder.buildDeleted(def("EN_CAMEL"), "9");
        assertThat(deleted).containsOnlyKeys("table", "sourceCode", "sourceKey", "schemaVersion", "sourceUpdatedAt", "deleted");
        assertThat(deleted).containsEntry("deleted", true).containsEntry("sourceKey", "9");

        Map<String, Object> empty = builder.build(def("EN_CAMEL"), new SourceRecord("5", false, null, null, Map.of(), Map.of()));
        assertThat(empty).containsEntry("soPhieu", null).containsEntry("pl28ChiTietPhieuNhapKho", List.of());
        assertThat(m(empty.get("data"))).containsEntry("nguoiGiaoHang", null);
    }

    @Test
    void snakeVaCamelBanTinGiongHetTruocKhiCoEnCamel() {
        Map<String, Object> snake = builder.build(def("SNAKE"), sampleRecord());
        assertThat(snake.keySet()).containsExactly("bang", "ma_nguon", "khoa_nguon", "phien_ban", "ngay_cap_nhat_nguon",
                "da_xoa", "trang_thai_nguon", "so_phieu", "du_lieu", "pl28_chi_tiet_phieu_nhap_kho");
        Map<String, Object> camel = builder.build(def("CAMEL"), sampleRecord());
        assertThat(camel.keySet()).containsExactly("bang", "maNguon", "khoaNguon", "phienBan", "ngayCapNhatNguon", "daXoa",
                "trangThaiNguon", "soPhieu", "duLieu", "pl28ChiTietPhieuNhapKho");
    }
}
