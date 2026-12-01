package com.fis.configengine.repository;

import com.fis.feed.service.FeedService;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Điểm đẩy tường minh sang Kho dữ liệu dùng chung (feed Kafka): ghi sổ kho / số dư khởi tạo bằng SQL thô không phát sự
 * kiện Hibernate nên repository phải báo {@link FeedService}. SQL production chạy trên H2 chế độ Oracle.
 */
class StockFeedHooksTest {

    private static SessionFactory factory;
    private EntityManager em;
    private FeedService feed;
    private StockPostingRepository stock;
    private OpeningBalanceRepository opening;

    @BeforeAll
    static void database() {
        Configuration config = new Configuration();
        config.setProperty("hibernate.connection.driver_class", "org.h2.Driver");
        config.setProperty("hibernate.connection.url",
                "jdbc:h2:mem:stock_feed_hooks;MODE=Oracle;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE");
        config.setProperty("hibernate.connection.username", "sa");
        factory = config.buildSessionFactory();
    }

    @AfterAll
    static void closeDatabase() {
        if (factory != null) {
            factory.close();
        }
    }

    @AfterEach
    void close() {
        em.getTransaction().rollback();
        em.close();
    }

    @BeforeEach
    void seed() {
        em = factory.createEntityManager();
        em.getTransaction().begin();
        sql("DROP ALL OBJECTS");
        for (String seq : List.of("SEQ_STOCK_INVENTORY", "SEQ_STOCK_INVENTORY_DETAIL", "SEQ_STOCK_MOVEMENT",
                "SEQ_STOCK_MOVEMENT_DETAIL")) {
            sql("CREATE SEQUENCE " + seq + " START WITH 1000");
        }
        sql("CREATE TABLE DOC_CROSS_REF(DOC_HEADER_ID BIGINT, LINK_DOC_HEADER_ID BIGINT, LINK_TYPE VARCHAR(30))");
        sql("CREATE TABLE STOCK_INVENTORY(STOCK_INVENTORY_ID BIGINT PRIMARY KEY, GOODS_ID BIGINT, WAREHOUSE_ID BIGINT,"
                + " TOTAL_QTY DECIMAL(18,3), HOLD_QTY DECIMAL(18,3), CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP,"
                + " UPDATED_BY VARCHAR(100), UPDATED_AT TIMESTAMP)");
        sql("CREATE TABLE STOCK_INVENTORY_DETAIL(STOCK_INVENTORY_DETAIL_ID BIGINT PRIMARY KEY, STOCK_INVENTORY_ID BIGINT,"
                + " SERIAL_NO VARCHAR(100), QTY DECIMAL(18,3), UNIT_PRICE DECIMAL(18,2), IMPORT_VOUCHER_NO VARCHAR(50),"
                + " EXPORT_VOUCHER_NO VARCHAR(50), GOODS_CONDITION VARCHAR(20), WARRANTY_START_DATE DATE,"
                + " WARRANTY_END_DATE DATE, SERVICE_COUNT INT, OPENING_QTY DECIMAL(18,3), OPENING_DATE DATE,"
                + " USED_AREA DECIMAL(18,2), CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP, UPDATED_BY VARCHAR(100),"
                + " UPDATED_AT TIMESTAMP)");
        sql("CREATE TABLE STOCK_MOVEMENT(MOVEMENT_ID BIGINT PRIMARY KEY, STOCK_INVENTORY_ID BIGINT, MOVEMENT_TYPE VARCHAR(20),"
                + " TOTAL_QTY DECIMAL(18,3), BALANCE_AFTER DECIMAL(18,3), WAREHOUSE_ID BIGINT, GOODS_ID BIGINT,"
                + " METHOD VARCHAR(30), VOUCHER_ID BIGINT, ORDER_ID BIGINT, DECISION_ID BIGINT, FROM_MOVEMENT_ID BIGINT,"
                + " APPROVED_AT TIMESTAMP, MOVEMENT_DATE DATE, MOVEMENT_STATUS VARCHAR(20) DEFAULT 'APPROVED' NOT NULL,"
                + " CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP, UPDATED_BY VARCHAR(100), UPDATED_AT TIMESTAMP)");
        sql("CREATE TABLE STOCK_MOVEMENT_DETAIL(MOVEMENT_DETAIL_ID BIGINT PRIMARY KEY, MOVEMENT_ID BIGINT,"
                + " STOCK_INVENTORY_DETAIL_ID BIGINT, SERIAL_NO VARCHAR(100), QTY DECIMAL(18,3), UNIT_PRICE DECIMAL(18,2),"
                + " USED_AREA DECIMAL(18,2), CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP)");
        feed = mock(FeedService.class);
        when(feed.interested(any(), any())).thenReturn(true);
        stock = new StockPostingRepository();
        ReflectionTestUtils.setField(stock, "entityManager", em);
        ReflectionTestUtils.setField(stock, "feedService", feed);
        opening = new OpeningBalanceRepository();
        ReflectionTestUtils.setField(opening, "entityManager", em);
        ReflectionTestUtils.setField(opening, "feedService", feed);
    }

    private void sql(String text) {
        em.createNativeQuery(text).executeUpdate();
    }

    private Long movement(Long inv, String status, LocalDateTime approvedAt, BigDecimal balance) {
        return stock.insertMovement(new StockPostingRepository.NewMovement(inv, "IMPORT", BigDecimal.ONE, balance, 1L, 2L,
                "M", 77L, null, approvedAt, LocalDate.of(2026, 11, 1), status, "u"));
    }

    @Test
    void taoDongTonBaoTheKho() {
        Long inv = stock.createInventory(1L, 2L, "u").id();

        verify(feed).publishTable("STOCK_INVENTORY", List.of(inv));
    }

    @Test
    void ghiBienDongVaDuyetBaoSoKho() {
        Long mv = movement(5L, "HOLD", null, null);
        stock.approveMovement(mv, BigDecimal.TEN, LocalDateTime.now(), LocalDate.now(), "u");

        verify(feed, times(2)).publishTable("STOCK_MOVEMENT", List.of(mv));
    }

    @Test
    void ghiChiTietBienDongVaTonTheoLo() {
        Long detail = stock.insertDetail(5L, "S1", BigDecimal.ONE, null, null, StockPostingRepository.Warranty.NONE, "u");
        stock.insertMovementDetail(9L, detail, "S1", BigDecimal.ONE, null, "u");
        stock.setDetailQty(detail, BigDecimal.TEN, "u");

        verify(feed, times(2)).publishTable("STOCK_INVENTORY_DETAIL", List.of(detail));
        verify(feed).publishTable(eq("STOCK_MOVEMENT_DETAIL"), anyCollection());
    }

    @Test
    void xoaCungChiTietTonBaoDaXoa() {
        Long detail = stock.insertDetail(5L, "S1", BigDecimal.ONE, null, null, StockPostingRepository.Warranty.NONE, "u");
        stock.deleteDetail(detail);

        verify(feed).publishTableDeleted("STOCK_INVENTORY_DETAIL", List.of(detail));
    }

    @Test
    void xoaChiTietBienDongBaoDungCacKhoaDaXoa() {
        Long d1 = 41L;
        Long d2 = 42L;
        stock.insertMovementDetail(9L, d1, "A", BigDecimal.ONE, null, "u");
        stock.insertMovementDetail(9L, d2, "B", BigDecimal.ONE, null, "u");
        clearInvocations(feed);

        stock.deleteMovementDetails(9L);

        // C2: xoá chi tiết biến động KHÔNG chạy SELECT lấy khoá trong transaction và không báo feed
        verify(feed, never()).publishTableDeleted(any(), anyCollection());
        Number left = (Number) em.createNativeQuery("SELECT COUNT(*) FROM STOCK_MOVEMENT_DETAIL").getSingleResult();
        org.assertj.core.api.Assertions.assertThat(left.intValue()).isZero();
    }

    @Test
    void huyDongDoiSoDuBaoCacDongGhiSoSau() {
        LocalDateTime t = LocalDateTime.of(2026, 11, 1, 8, 0);
        Long cancelled = movement(5L, "APPROVED", t, BigDecimal.TEN);
        Long later = movement(5L, "APPROVED", t.plusHours(1), BigDecimal.valueOf(11));
        Long otherInventory = movement(6L, "APPROVED", t.plusHours(2), BigDecimal.valueOf(5));
        clearInvocations(feed);

        stock.shiftLaterBalances(5L, cancelled, BigDecimal.valueOf(-1));

        // C2: trong transaction chỉ GHI NHẬN câu chọn khoá + tham số; SELECT chạy sau commit trong executor feed
        @SuppressWarnings("unchecked")
        org.mockito.ArgumentCaptor<java.util.Map<String, Object>> params = org.mockito.ArgumentCaptor.forClass(java.util.Map.class);
        verify(feed).publishTableByQuery(eq(com.fis.feed.model.FeedKeyQuery.LATER_APPROVED_MOVEMENTS), params.capture());
        org.assertj.core.api.Assertions.assertThat(params.getValue()).containsEntry("inv", 5L).containsEntry("cancelled", cancelled);
        // câu chọn khoá chạy THẬT (sau commit) trả đúng dòng ghi sổ sau, không lấy dòng của kho khác
        List<?> ids = em.createNativeQuery(com.fis.feed.model.FeedKeyQuery.LATER_APPROVED_MOVEMENTS.sql().replace(":inv", "5").replace(":cancelled", String.valueOf(cancelled)))
                .getResultList();
        org.assertj.core.api.Assertions.assertThat(ids).extracting(o -> ((Number) o).longValue()).containsExactly(later);
        org.assertj.core.api.Assertions.assertThat(ids).extracting(o -> ((Number) o).longValue()).doesNotContain(otherInventory);
    }

    @Test
    void khongCoFeedServiceThiGhiSoVanChayBinhThuong() {
        ReflectionTestUtils.setField(stock, "feedService", null);

        Long inv = stock.createInventory(1L, 2L, "u").id();
        stock.saveQuantities(inv, BigDecimal.ONE, BigDecimal.ZERO, "u");

        verify(feed, never()).publishTable(any(), anyCollection());
    }

    @Test
    void soDuKhoiTaoThemSuaXoaDeuBaoFeed() {
        Long id = opening.insertOpening(5L, BigDecimal.TEN, BigDecimal.ONE, null, LocalDate.of(2026, 1, 1), "u");
        verify(feed).publishTable("STOCK_INVENTORY_DETAIL", List.of(id));

        opening.updateOpening(id, BigDecimal.ONE, BigDecimal.ONE, null, "u");
        verify(feed, times(2)).publishTable("STOCK_INVENTORY_DETAIL", List.of(id));

        opening.deleteOpening(id);
        verify(feed).publishTableDeleted("STOCK_INVENTORY_DETAIL", List.of(id));
    }

    @Test
    void xoaSoDuKhongKhopDieuKienThiKhongBaoXoa() {
        opening.deleteOpening(12345L);

        verify(feed, never()).publishTableDeleted(any(), anyCollection());
    }

    @Test
    void doiMocKhoiTaoBaoCacDongBiDoi() {
        opening.insertOpening(5L, BigDecimal.TEN, BigDecimal.ONE, null, LocalDate.of(2026, 1, 1), "u");
        opening.insertOpening(5L, BigDecimal.TEN, BigDecimal.ONE, null, LocalDate.of(2026, 3, 1), "u");
        clearInvocations(feed);

        opening.applyOpeningDate(LocalDate.of(2026, 3, 1), "u"); // chỉ dòng a lệch mốc

        verify(feed).publishTableByQuery(com.fis.feed.model.FeedKeyQuery.OPENING_BALANCE_DETAILS, java.util.Map.of());
    }

    // ---- C2: không làm gì khi feed tắt / không có cấu hình; lỗi feed không vỡ nghiệp vụ

    @Test
    void c2KhiFeedKhongQuanTamKhongChayCauSelectPhuVaKhongBaoGi() {
        when(feed.interested(any(), any())).thenReturn(false); // feed.enabled=false / không có cấu hình
        Long d1 = 41L;
        stock.insertMovementDetail(9L, d1, "A", BigDecimal.ONE, null, "u");
        LocalDateTime t = LocalDateTime.of(2026, 11, 1, 8, 0);
        Long cancelled = movement(5L, "APPROVED", t, BigDecimal.TEN);
        movement(5L, "APPROVED", t.plusHours(1), BigDecimal.valueOf(11));
        Long od = opening.insertOpening(5L, BigDecimal.TEN, BigDecimal.ONE, null, LocalDate.of(2026, 1, 1), "u");
        clearInvocations(feed);

        stock.deleteMovementDetails(9L);
        stock.shiftLaterBalances(5L, cancelled, BigDecimal.valueOf(-1));
        opening.applyOpeningDate(LocalDate.of(2026, 3, 1), "u");

        // nghiệp vụ vẫn chạy đúng: chi tiết biến động đã xoá, mốc đã đổi
        Number left = (Number) em.createNativeQuery("SELECT COUNT(*) FROM STOCK_MOVEMENT_DETAIL").getSingleResult();
        org.assertj.core.api.Assertions.assertThat(left.intValue()).isZero();
        Number moved = (Number) em.createNativeQuery("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE STOCK_INVENTORY_DETAIL_ID = "
                + od + " AND OPENING_DATE = DATE '2026-03-01'").getSingleResult();
        org.assertj.core.api.Assertions.assertThat(moved.intValue()).isEqualTo(1);
        verify(feed, never()).publishTable(any(), anyCollection());
        verify(feed, never()).publishTableDeleted(any(), anyCollection());
    }

    @Test
    void c2LoiFeedKhongLamVoGhiSoKho() {
        doThrow(new IllegalStateException("feed hỏng")).when(feed).publishTable(any(), anyCollection());
        doThrow(new IllegalStateException("feed hỏng")).when(feed).publishTableDeleted(any(), anyCollection());

        Long inv = stock.createInventory(1L, 2L, "u").id();
        stock.saveQuantities(inv, BigDecimal.ONE, BigDecimal.ZERO, "u");
        Long detail = stock.insertDetail(inv, "S1", BigDecimal.ONE, null, null, StockPostingRepository.Warranty.NONE, "u");
        stock.deleteDetail(detail);

        Number qty = (Number) em.createNativeQuery("SELECT TOTAL_QTY FROM STOCK_INVENTORY WHERE STOCK_INVENTORY_ID = " + inv)
                .getSingleResult();
        org.assertj.core.api.Assertions.assertThat(qty.intValue()).isEqualTo(1);
    }

    /** Đếm số câu native chạy qua EntityManager — chứng minh hook không chạy SQL phụ trong transaction (C2). */
    private int nativeQueriesDuring(Runnable action) {
        int[] count = {0};
        EntityManager real = em;
        EntityManager counting = (EntityManager) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{EntityManager.class}, (proxy, method, args) -> {
                    if (method.getName().equals("createNativeQuery")) {
                        count[0]++;
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        ReflectionTestUtils.setField(stock, "entityManager", counting);
        ReflectionTestUtils.setField(opening, "entityManager", counting);
        try {
            action.run();
        } finally {
            ReflectionTestUtils.setField(stock, "entityManager", real);
            ReflectionTestUtils.setField(opening, "entityManager", real);
        }
        return count[0];
    }

    @Test
    void c2HookKhongChaySqlPhuTrongTransaction() {
        LocalDateTime t = LocalDateTime.of(2026, 11, 1, 8, 0);
        Long cancelled = movement(5L, "APPROVED", t, BigDecimal.TEN);
        movement(5L, "APPROVED", t.plusHours(1), BigDecimal.valueOf(11));
        Long od = opening.insertOpening(5L, BigDecimal.TEN, BigDecimal.ONE, null, LocalDate.of(2026, 1, 1), "u");

        // mỗi thao tác hàng loạt chỉ được chạy ĐÚNG 1 câu native (chính câu UPDATE/DELETE nghiệp vụ), không SELECT khoá
        org.assertj.core.api.Assertions.assertThat(nativeQueriesDuring(
                () -> stock.shiftLaterBalances(5L, cancelled, BigDecimal.valueOf(-1)))).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(nativeQueriesDuring(
                () -> opening.applyOpeningDate(LocalDate.of(2026, 3, 1), "u"))).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(nativeQueriesDuring(() -> stock.deleteMovementDetails(9L))).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(od).isNotNull();
        verify(feed).publishTableByQuery(eq(com.fis.feed.model.FeedKeyQuery.LATER_APPROVED_MOVEMENTS), any());
        verify(feed).publishTableByQuery(eq(com.fis.feed.model.FeedKeyQuery.OPENING_BALANCE_DETAILS), any());
    }
}
