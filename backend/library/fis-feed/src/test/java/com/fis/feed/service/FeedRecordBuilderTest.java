package com.fis.feed.service;

import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedFieldDef;
import com.fis.feed.model.FeedKind;
import com.fis.feed.model.SourceRecord;
import com.fis.feed.model.SourceRecord.GridRow;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class FeedRecordBuilderTest {

    private final FeedRecordBuilder builder = new FeedRecordBuilder();

    @SuppressWarnings("unchecked")
    private static Map<String, Object> m(Object o) {
        return (Map<String, Object>) o;
    }

    private FeedDefinition def(String kind, FeedFieldDef... fields) {
        return new FeedDefinition(1L, kind, "PNK", null, List.of(), "pl28_phieu_nhap_kho", "QLHDT", "1.0", "main",
                "t", true, List.of(fields));
    }

    private static FeedFieldDef f(String grid, String ref, String name, String slot) {
        return new FeedFieldDef(null, grid, ref, name, slot, 1);
    }

    @Test
    void banTinDungKhuonSpecMainDataVaMang() {
        FeedDefinition def = def(FeedKind.DOC,
                f(null, "soPhieu", "so_phieu", "MAIN"),
                f(null, "nguoiGiao", "nguoi_giao_hang", "DATA"),
                f("chiTietPhieu", null, "chi_tiet_phieu_nhap_kho", "GRID"),
                f("chiTietPhieu", "matHang", "mat_hang", "MAIN"),
                f("chiTietPhieu", "ghiChu", "ghi_chu", "DATA"));
        Map<String, Object> head = new LinkedHashMap<>();
        head.put("soPhieu", "PNK-001");
        head.put("nguoiGiao", "Nguyễn A");
        Map<String, Object> cells = new LinkedHashMap<>();
        cells.put("matHang", 88L);
        SourceRecord rec = new SourceRecord("123", false, "DaDuyet",
                OffsetDateTime.parse("2026-11-02T10:15:00+07:00"), head,
                Map.of("chiTietPhieu", List.of(new GridRow(1, cells))));

        Map<String, Object> msg = builder.build(def, rec);

        assertThat(msg).containsEntry("bang", "pl28_phieu_nhap_kho").containsEntry("ma_nguon", "QLHDT")
                .containsEntry("khoa_nguon", "123").containsEntry("phien_ban", "1.0")
                .containsEntry("ngay_cap_nhat_nguon", "2026-11-02T10:15:00+07:00").containsEntry("da_xoa", false)
                .containsEntry("trang_thai_nguon", "DaDuyet").containsEntry("so_phieu", "PNK-001");
        assertThat(m(msg.get("du_lieu"))).containsEntry("nguoi_giao_hang", "Nguyễn A");
        List<?> rows = (List<?>) msg.get("chi_tiet_phieu_nhap_kho");
        Map<String, Object> row = m(rows.getFirst());
        assertThat(row).containsEntry("so_dong", 1).containsEntry("mat_hang", 88L);
        assertThat(m(row.get("du_lieu"))).containsEntry("ghi_chu", null);
        // khoá cha không lặp ở dòng con
        assertThat(row).doesNotContainKeys("khoa_nguon", "bang");
    }

    @Test
    void truongKhongChonKhongXuatHienVaDuLieuLuonCo() {
        FeedDefinition def = def(FeedKind.DOC, f(null, "soPhieu", "so_phieu", "MAIN"));
        SourceRecord rec = new SourceRecord("1", false, "Nhap", null,
                Map.of("soPhieu", "A", "ghiChu", "không được chọn"), Map.of());

        Map<String, Object> msg = builder.build(def, rec);

        assertThat(msg).doesNotContainKey("ghi_chu").doesNotContainValue("không được chọn");
        assertThat(m(msg.get("du_lieu"))).isEmpty();
        assertThat(msg.get("ngay_cap_nhat_nguon")).isNull();
    }

    @Test
    void luoiRongVanGuiMangRongDeKhoThayCaBo() {
        FeedDefinition def = def(FeedKind.DOC, f("g", null, "dong", "GRID"), f("g", "x", "x", "MAIN"));
        Map<String, Object> msg = builder.build(def, new SourceRecord("1", false, null, null, Map.of(), Map.of()));

        assertThat((List<?>) msg.get("dong")).isEmpty();
    }

    @Test
    void banGhiXoaMemVanDayDuBanTinVoiDaXoaTrue() {
        FeedDefinition def = def(FeedKind.DOC, f(null, "soPhieu", "so_phieu", "MAIN"));
        Map<String, Object> msg = builder.build(def, new SourceRecord("1", true, "DaDuyet", null,
                Map.of("soPhieu", "A"), Map.of()));

        assertThat(msg).containsEntry("da_xoa", true).containsEntry("so_phieu", "A").containsKey("du_lieu");
    }

    @Test
    void xoaCungChiCoEnvelopeVaDaXoa() {
        FeedDefinition def = def(FeedKind.DOC, f(null, "soPhieu", "so_phieu", "MAIN"));
        Map<String, Object> msg = builder.buildDeleted(def, "7");

        assertThat(msg.keySet()).containsExactly("bang", "ma_nguon", "khoa_nguon", "phien_ban", "ngay_cap_nhat_nguon",
                "da_xoa");
        assertThat(msg).containsEntry("da_xoa", true).containsEntry("khoa_nguon", "7");
    }

    @Test
    void bangThuongKhongCoApprovalStatusThiBoTrangThaiNguon() {
        FeedDefinition def = def(FeedKind.TABLE, f(null, "TOTAL_QTY", "so_luong", "MAIN"));
        Map<String, Object> msg = builder.build(def, new SourceRecord("1", false, null, null,
                Map.of("TOTAL_QTY", 5L), Map.of()));

        assertThat(msg).doesNotContainKey("trang_thai_nguon").containsEntry("so_luong", 5L);
    }
}
