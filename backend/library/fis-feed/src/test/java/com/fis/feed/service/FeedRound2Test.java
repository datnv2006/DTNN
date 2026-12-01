package com.fis.feed.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.feed.config.FeedProperties;
import com.fis.feed.model.FeedConfigException;
import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedFieldDef;
import com.fis.feed.model.FeedKeyQuery;
import com.fis.feed.model.FeedKeys;
import com.fis.feed.model.FeedKind;
import com.fis.feed.model.SourceRecord;
import com.fis.messaging.core.MessagePublisher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Đợt sửa 2: N1 (không gian khoá), N2 (backfill báo FAIL), C2/N4 (truy vấn khoá sau commit), N5, null. */
class FeedRound2Test {

    @Test
    void rawKeyNhanCaKhoaNguonLanKhoaTho() {
        com.fis.feed.model.FeedDefinition rep = new com.fis.feed.model.FeedDefinition(1L, com.fis.feed.model.FeedKind.REPORT,
                "CLBQG", null, List.of(), "b", "KTBQ", "1.0", "dwh", "dtnn.dwh.b", true, List.of());
        com.fis.feed.model.FeedDefinition tbl = new com.fis.feed.model.FeedDefinition(2L, com.fis.feed.model.FeedKind.TABLE,
                "WAREHOUSE", null, List.of(), "k", "QLHDT", "1.0", "dwh", "dtnn.dwh.k", true, List.of());
        com.fis.feed.model.FeedDefinition doc = new com.fis.feed.model.FeedDefinition(3L, com.fis.feed.model.FeedKind.DOC,
                "PNK", null, List.of(), "p", "QLHDT", "1.0", "dwh", "dtnn.dwh.p", true, List.of());

        org.assertj.core.api.Assertions.assertThat(com.fis.feed.model.FeedKeys.rawKey(rep, "R153")).isEqualTo("153");
        org.assertj.core.api.Assertions.assertThat(com.fis.feed.model.FeedKeys.rawKey(rep, "153")).isEqualTo("153");
        org.assertj.core.api.Assertions.assertThat(com.fis.feed.model.FeedKeys.rawKey(tbl, "warehouse:581")).isEqualTo("581");
        org.assertj.core.api.Assertions.assertThat(com.fis.feed.model.FeedKeys.rawKey(tbl, " 581 ")).isEqualTo("581");
        org.assertj.core.api.Assertions.assertThat(com.fis.feed.model.FeedKeys.rawKey(doc, "7031")).isEqualTo("7031");
        org.assertj.core.api.Assertions.assertThat(com.fis.feed.model.FeedKeys.sourceKey(tbl,
                com.fis.feed.model.FeedKeys.rawKey(tbl, "WAREHOUSE:581"))).isEqualTo("WAREHOUSE:581");
    }

    private final FeedProperties properties = new FeedProperties();
    private final FeedConfigCache cache = mock(FeedConfigCache.class);
    private final FeedRecordReader reader = mock(FeedRecordReader.class);
    private final FeedPublisher publisher = mock(FeedPublisher.class);
    private final FeedSourceMetadata metadata = mock(FeedSourceMetadata.class);
    private final FeedRecordBuilder builder = new FeedRecordBuilder();
    private static final Map<String, Object> PARAMS = Map.of("inv", 5L, "cancelled", 1L);

    @BeforeEach
    void setUp() {
        properties.setEnabled(true);
    }

    @AfterEach
    void cleanup() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static FeedDefinition def(String kind, String ref, String table, FeedFieldDef... fields) {
        return new FeedDefinition(1L, kind, ref, null, List.of(), table, "QLHDT", "1.0", "dwh", "dtnn.dwh." + table, true,
                List.of(fields));
    }

    private static FeedFieldDef f(String ref, String name, String slot) {
        return new FeedFieldDef(null, null, ref, name, slot, 1);
    }

    private FeedService service() {
        return new FeedService(properties, cache, reader, builder, publisher, Runnable::run, metadata);
    }

    // ------------------------------------------------------------------ N1

    @Test
    void n1KhoaNguonTachKhongGianTheoLoai() {
        assertThat(FeedKeys.sourceKey(def(FeedKind.DOC, "PNK", "b"), "86")).isEqualTo("86");
        assertThat(FeedKeys.sourceKey(def(FeedKind.REPORT, "BC01", "b"), "86")).isEqualTo("R86");
        assertThat(FeedKeys.sourceKey(def(FeedKind.TABLE, "warehouse", "b"), "86")).isEqualTo("WAREHOUSE:86");
    }

    @Test
    void n1DongTronReportVaDocCungBangVaCungIdThoKhongTrungKhoa() {
        // dòng 86 trộn REPORT + DOC vào cùng bảng Kho "pl_tron"; id thô 9 trùng nhau ở 2 bảng nguồn
        FeedDefinition doc = def(FeedKind.DOC, "PNK", "pl_tron", f("DOC_NO", "so", "MAIN"));
        FeedDefinition report = def(FeedKind.REPORT, "BC01", "pl_tron", f("REPORT_CODE", "so", "MAIN"));
        FeedDefinition table = def(FeedKind.TABLE, "WAREHOUSE", "pl_tron", f("NAME", "so", "MAIN"));
        SourceRecord rec = new SourceRecord("9", false, null, null, Map.of(), Map.of());

        Map<String, Object> md = builder.build(doc, rec);
        Map<String, Object> mr = builder.build(report, rec);
        Map<String, Object> mt = builder.build(table, rec);

        assertThat(List.of(md.get("khoa_nguon"), mr.get("khoa_nguon"), mt.get("khoa_nguon")))
                .containsExactly("9", "R9", "WAREHOUSE:9").doesNotHaveDuplicates();
        assertThat(List.of(FeedPublisher.kafkaKey(doc, "9"), FeedPublisher.kafkaKey(report, "9"),
                FeedPublisher.kafkaKey(table, "9")))
                .containsExactly("QLHDT#pl_tron#9", "QLHDT#pl_tron#R9", "QLHDT#pl_tron#WAREHOUSE:9")
                .doesNotHaveDuplicates();
    }

    @Test
    void n1XoaCungCungDungKhongGianKhoa() {
        FeedDefinition report = def(FeedKind.REPORT, "BC01", "bc");

        assertThat(builder.buildDeleted(report, "5")).containsEntry("khoa_nguon", "R5").containsEntry("da_xoa", true);
    }

    @Test
    @SuppressWarnings("unchecked")
    void n1PublisherGuiDungKafkaKeyDaTach() {
        ObjectProvider<MessagePublisher> provider = mock(ObjectProvider.class);
        MessagePublisher kafka = mock(MessagePublisher.class);
        when(provider.getIfAvailable()).thenReturn(kafka);
        FeedDefinition report = def(FeedKind.REPORT, "BC01", "pl_tron");

        new FeedPublisher(provider, new ObjectMapper(), properties).publish(report, "9", Map.of("a", 1));

        verify(kafka).publishToKafka(eq("dwh"), eq("dtnn.dwh.pl_tron"), eq("QLHDT#pl_tron#R9"), any(), org.mockito.ArgumentMatchers.isNull());
    }

    // ------------------------------------------------------------------ N2

    private FeedBackfillService backfill(FeedService feed, FeedDefinition def) {
        when(cache.load(1L)).thenReturn(Optional.of(def));
        when(reader.scanKeys(any(), any(), anyInt())).thenReturn(List.of("1", "2", "3")).thenReturn(List.of());
        return new FeedBackfillService(cache, reader, feed);
    }

    @Test
    void n2BackfillCoBanTinGuiLoiThiJobFail() {
        FeedDefinition doc = def(FeedKind.DOC, "PNK", "pnk");
        when(reader.read(any(), anyList())).thenAnswer(inv -> ((List<String>) inv.getArgument(1)).stream()
                .map(k -> new SourceRecord(k, false, null, null, Map.of(), Map.of())).toList());
        when(publisher.publish(any(), any(), any())).thenReturn(false); // vd thiếu connection dwh / Kafka sập
        FeedBackfillService service = backfill(service(), doc);

        assertThatThrownBy(() -> service.backfill(1L, 500, m -> { }))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("3 bản tin gửi lỗi");
    }

    @Test
    void n2BackfillLoiDocNguonCungTinhLaLoi() {
        FeedDefinition doc = def(FeedKind.DOC, "PNK", "pnk");
        when(reader.read(any(), anyList())).thenThrow(new IllegalStateException("db"));
        FeedBackfillService service = backfill(service(), doc);

        assertThatThrownBy(() -> service.backfill(1L, 500, m -> { })).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void n2BackfillTronVenThiTraSoBanTin() {
        FeedDefinition doc = def(FeedKind.DOC, "PNK", "pnk");
        when(reader.read(any(), anyList())).thenAnswer(inv -> ((List<String>) inv.getArgument(1)).stream()
                .map(k -> new SourceRecord(k, false, null, null, Map.of(), Map.of())).toList());
        when(publisher.publish(any(), any(), any())).thenReturn(true);

        assertThat(backfill(service(), doc).backfill(1L, 500, m -> { })).isEqualTo(3L);
    }

    @Test
    void n2CauHinhTatBiTuChoi() {
        FeedDefinition off = new FeedDefinition(1L, FeedKind.DOC, "PNK", null, List.of(), "t", "X", "1.0", "dwh", "dtnn.dwh.t",
                false, List.of());
        when(cache.load(1L)).thenReturn(Optional.of(off));

        FeedBackfillService backfillService = new FeedBackfillService(cache, reader, service());
        assertThatThrownBy(() -> backfillService.backfill(1L, 10, m -> { }))
                .isInstanceOf(FeedConfigException.class);
    }

    // ------------------------------------------------------------------ C2 + N4

    private void stubTable() {
        when(cache.hasTable("STOCK_MOVEMENT")).thenReturn(true);
        FeedDefinition table = def(FeedKind.TABLE, "STOCK_MOVEMENT", "pl_so_kho", f("TOTAL_QTY", "sl", "MAIN"));
        when(cache.forKind(FeedKind.TABLE)).thenReturn(List.of(table));
        when(cache.forKind(FeedKind.DOC)).thenReturn(List.of());
        when(cache.forKind(FeedKind.REPORT)).thenReturn(List.of());
        when(reader.read(any(), anyList())).thenAnswer(inv -> ((List<String>) inv.getArgument(1)).stream()
                .map(k -> new SourceRecord(k, false, null, null, Map.of("TOTAL_QTY", 1L), Map.of())).toList());
        when(publisher.publish(any(), any(), any())).thenReturn(true);
    }

    @Test
    void c2TruyVanKhoaChiChaySauCommitKhongChayTrongTransaction() {
        stubTable();
        when(metadata.queryKeys(any(FeedKeyQuery.class), anyMap(), anyInt())).thenReturn(List.of(11L, 12L));
        FeedService service = service();

        TransactionSynchronizationManager.initSynchronization();
        service.publishTableByQuery(FeedKeyQuery.LATER_APPROVED_MOVEMENTS, Map.of("inv", 5L, "cancelled", 1L));

        verify(metadata, never()).queryKeys(any(FeedKeyQuery.class), anyMap(), anyInt()); // TRONG transaction: không chạy SQL nào
        verify(publisher, never()).publish(any(), any(), any());

        List.copyOf(TransactionSynchronizationManager.getSynchronizations()).forEach(TransactionSynchronization::afterCommit);

        verify(metadata, times(1)).queryKeys(eq(FeedKeyQuery.LATER_APPROVED_MOVEMENTS), eq(Map.of("inv", 5L, "cancelled", 1L)), anyInt());
        verify(publisher).publish(any(), eq("11"), any());
        verify(publisher).publish(any(), eq("12"), any());
    }

    @Test
    void c2RollbackThiKhongBaoGioChayTruyVanKhoa() {
        stubTable();
        FeedService service = service();

        TransactionSynchronizationManager.initSynchronization();
        service.publishTableByQuery(FeedKeyQuery.LATER_APPROVED_MOVEMENTS, PARAMS);
        List.copyOf(TransactionSynchronizationManager.getSynchronizations())
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        verify(metadata, never()).queryKeys(any(FeedKeyQuery.class), anyMap(), anyInt());
        verify(publisher, never()).publish(any(), any(), any());
    }

    @Test
    void c2KhongCoCauHinhHoacFeedTatThiKhongGhiNhanGi() {
        stubTable();
        when(cache.hasTable("STOCK_MOVEMENT")).thenReturn(false);

        TransactionSynchronizationManager.initSynchronization();
        service().publishTableByQuery(FeedKeyQuery.LATER_APPROVED_MOVEMENTS, PARAMS);

        assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
        properties.setEnabled(false);
        when(cache.hasTable("STOCK_MOVEMENT")).thenReturn(true);
        service().publishTableByQuery(FeedKeyQuery.LATER_APPROVED_MOVEMENTS, PARAMS);
        assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
    }

    @Test
    void n4VuotTranKhoaThiCatGhiFallbackCanBackfill() {
        stubTable();
        properties.setMaxResolvedKeys(2);
        when(metadata.queryKeys(any(FeedKeyQuery.class), anyMap(), eq(3))).thenReturn(List.of(1L, 2L, 3L)); // cap+1 dòng => đã vượt
        FeedService service = service();

        service.publishTableByQuery(FeedKeyQuery.LATER_APPROVED_MOVEMENTS, PARAMS);

        verify(publisher).fallbackNeedsBackfill("STOCK_MOVEMENT", "truncated", 2);
        verify(publisher).publish(any(), eq("1"), any());
        verify(publisher).publish(any(), eq("2"), any());
        verify(publisher, never()).publish(any(), eq("3"), any()); // phần bị cắt không đẩy, nhưng đã có dấu vết
    }

    @Test
    void n4DungTranKhongBaoCat() {
        stubTable();
        properties.setMaxResolvedKeys(2);
        when(metadata.queryKeys(any(FeedKeyQuery.class), anyMap(), eq(3))).thenReturn(List.of(1L, 2L));

        service().publishTableByQuery(FeedKeyQuery.LATER_APPROVED_MOVEMENTS, PARAMS);

        verify(publisher, never()).fallbackNeedsBackfill(anyString(), anyString(), anyInt());
        verify(publisher, times(2)).publish(any(), any(), any());
    }

    @Test
    void n4LoiTraKhoaKhongNemVaGhiDauVet() {
        stubTable();
        when(metadata.queryKeys(any(FeedKeyQuery.class), anyMap(), anyInt())).thenThrow(new IllegalStateException("db"));

        service().publishTableByQuery(FeedKeyQuery.LATER_APPROVED_MOVEMENTS, PARAMS);

        verify(publisher).fallbackNeedsBackfill(eq("STOCK_MOVEMENT"), eq("resolve-failed"), anyInt());
        verify(publisher, never()).publish(any(), any(), any());
    }

    @Test
    void n4HangDoiDayThiGhiDauVetCanBackfillChoTruyVan() {
        stubTable();
        FeedService service = new FeedService(properties, cache, reader, builder, publisher, r -> {
            throw new java.util.concurrent.RejectedExecutionException("full");
        }, metadata);

        service.publishTableByQuery(FeedKeyQuery.LATER_APPROVED_MOVEMENTS, PARAMS);

        verify(publisher).fallbackNeedsBackfill("STOCK_MOVEMENT", "queue-full", 0);
        verify(metadata, never()).queryKeys(any(FeedKeyQuery.class), anyMap(), anyInt());
    }

    // ------------------------------------------------------------------ null

    @Test
    void nullTruongDaCauHinhVanCoMatVoiNullOMoiViTri() throws Exception {
        FeedDefinition def = def(FeedKind.DOC, "PNK", "pnk",
                f("soPhieu", "so_phieu", "MAIN"), f("ghiChu", "ghi_chu", "MAIN"), f("nguoi", "nguoi_giao", "DATA"),
                f("rong", "truong_rong", "MAIN"),
                new FeedFieldDef(null, "g", null, "dong", "GRID", 9),
                new FeedFieldDef(null, "g", "matHang", "mat_hang", "MAIN", 10),
                new FeedFieldDef(null, "g", "ghiChuDong", "ghi_chu_dong", "DATA", 11));
        Map<String, Object> head = new LinkedHashMap<>();
        head.put("soPhieu", "PNK-1");
        head.put("ghiChu", null);          // cột NULL
        head.put("rong", "");              // chuỗi rỗng
        // "nguoi" KHÔNG có trong map (DOC_ATTR không có dòng) — vẫn phải có mặt
        Map<String, Object> cells = new LinkedHashMap<>();
        cells.put("matHang", "77");        // ghiChuDong thiếu
        SourceRecord rec = new SourceRecord("1", false, "Nhap", null, head,
                Map.of("g", List.of(new SourceRecord.GridRow(1, cells))));

        Map<String, Object> msg = builder.build(def, rec);

        assertThat(msg).containsEntry("so_phieu", "PNK-1").containsKeys("ghi_chu", "truong_rong");
        assertThat(msg.get("ghi_chu")).isNull();
        assertThat(msg.get("truong_rong")).isNull();                 // rỗng => null
        Map<String, Object> data = asMap(msg.get("du_lieu"));
        assertThat(data).containsKey("nguoi_giao");
        assertThat(data.get("nguoi_giao")).isNull();
        Map<String, Object> row = asMap(((List<?>) msg.get("dong")).getFirst());
        assertThat(row).containsEntry("mat_hang", "77");
        Map<String, Object> rowData = asMap(row.get("du_lieu"));
        assertThat(rowData).containsKey("ghi_chu_dong");
        assertThat(rowData.get("ghi_chu_dong")).isNull();

        // trên dây: JSON giữ khoá với giá trị null (Kho phân biệt "xoá giá trị" với "không cấu hình trường")
        String json = new ObjectMapper().writeValueAsString(msg);
        assertThat(json).contains("\"ghi_chu\":null").contains("\"truong_rong\":null").contains("\"nguoi_giao\":null")
                .contains("\"ghi_chu_dong\":null");
    }

    @Test
    void nullGiaTriHangRongVanLaChuoiRong() {
        FeedDefinition def = def(FeedKind.DOC, "PNK", "pnk", f("=", "hang_rong", "MAIN"));

        Map<String, Object> msg = builder.build(def, new SourceRecord("1", false, null, null, Map.of(), Map.of()));

        assertThat(msg).containsEntry("hang_rong", ""); // hằng "=" là chuỗi rỗng do người cấu hình đặt, không phải NULL nguồn
    }

    // ------------------------------------------------------------------ R1

    @Test
    void r1KhongConMethodNhanSqlTho() {
        for (java.lang.reflect.Method m : FeedService.class.getMethods()) {
            if (m.getName().equals("publishTableByQuery")) {
                assertThat(m.getParameterTypes()).containsExactly(FeedKeyQuery.class, Map.class);
            }
        }
        for (java.lang.reflect.Method m : FeedSourceMetadata.class.getMethods()) {
            if (m.getName().equals("queryKeys")) {
                assertThat(m.getParameterTypes()[0]).isEqualTo(FeedKeyQuery.class);
            }
        }
    }

    @SuppressWarnings("unchecked") // ép kiểu cây bản tin (Object → Map) trong test, giống FeedRecordBuilderTest
    private static Map<String, Object> asMap(Object o) {
        return (Map<String, Object>) o;
    }

    @Test
    void r1ThamSoPhaiKhopDungTapDaDangKy() {
        Map<String, Object> thieu = Map.of("inv", 1L);
        Map<String, Object> thua = Map.of("inv", 1L, "cancelled", 2L, "x", "1; DROP TABLE A");
        Map<String, Object> khongKhop = Map.of("a", 1);
        assertThatThrownBy(() -> FeedKeyQuery.LATER_APPROVED_MOVEMENTS.requireParams(thieu))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FeedKeyQuery.LATER_APPROVED_MOVEMENTS.requireParams(thua))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FeedKeyQuery.OPENING_BALANCE_DETAILS.requireParams(khongKhop))
                .isInstanceOf(IllegalArgumentException.class);
        FeedKeyQuery.LATER_APPROVED_MOVEMENTS.requireParams(PARAMS);
        FeedKeyQuery.OPENING_BALANCE_DETAILS.requireParams(Map.of());
    }

    @Test
    void r1ThamSoSaiThiKhongXepHangVaKhongNem() {
        stubTable();

        TransactionSynchronizationManager.initSynchronization();
        service().publishTableByQuery(FeedKeyQuery.LATER_APPROVED_MOVEMENTS, Map.of("inv", 1L)); // thiếu "cancelled"

        assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
    }

    @Test
    void r1MoiCauDangKyLaSelectMotCotKhoaVaGanVoiBangTable() {
        for (FeedKeyQuery q : FeedKeyQuery.values()) {
            String sql = q.sql().toUpperCase();
            assertThat(sql).startsWith("SELECT ").doesNotContain(";").doesNotContain("INSERT ").doesNotContain("UPDATE ")
                    .doesNotContain("DELETE ").doesNotContain("DROP ");
            assertThat(q.table()).startsWith("STOCK_");
        }
        assertThat(FeedKeyQuery.OPENING_BALANCE_DETAILS.table()).isEqualTo("STOCK_INVENTORY_DETAIL");
    }
}
