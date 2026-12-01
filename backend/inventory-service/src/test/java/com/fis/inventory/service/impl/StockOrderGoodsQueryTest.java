package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.hibernate.DataPermissionStatementInspector;
import com.fis.datapermission.spi.DataPermissionResolver;
import com.fis.inventory.dto.StockOrderGoodsDto;
import com.fis.inventory.repository.StockOrderGoodsRepository;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Chạy đúng câu SQL thật của tra hàng theo Lệnh nhập kho trên CSDL chế độ Oracle cô lập. */
public class StockOrderGoodsQueryTest {
    private static SessionFactory factory;
    private EntityManager em;
    private StockOrderGoodsServiceImpl service;

    /** H2 không có {@code DBMS_LOB.SUBSTR} (lớp phải public để H2 gọi được). */
    public static String lobSubstr(String lob, Integer amount, Integer offset) {
        return lob == null ? null : lob.substring(offset - 1, Math.min(lob.length(), offset - 1 + amount));
    }

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void database() {
        DataPermissionResolver resolver = mock(DataPermissionResolver.class);
        ObjectProvider<DataPermissionResolver> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(resolver);
        when(resolver.scopedEntities()).thenReturn(Set.of());
        Configuration config = new Configuration();
        config.setProperty("hibernate.connection.driver_class", "org.h2.Driver");
        config.setProperty("hibernate.connection.url",
                "jdbc:h2:mem:order_goods;MODE=Oracle;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE,TYPE");
        config.setProperty("hibernate.connection.username", "sa");
        config.getProperties().put("hibernate.session_factory.statement_inspector", new DataPermissionStatementInspector(provider));
        factory = config.buildSessionFactory();
    }

    @AfterAll static void closeDatabase() { if (factory != null) factory.close(); }
    @AfterEach void close() { if (em != null) { em.getTransaction().rollback(); em.close(); } }

    @BeforeEach
    void seed() {
        em = factory.createEntityManager();
        em.getTransaction().begin();
        sql("DROP ALL OBJECTS");
        sql("CREATE SCHEMA DBMS_LOB");
        sql("CREATE ALIAS DBMS_LOB.SUBSTR FOR '" + StockOrderGoodsQueryTest.class.getName() + ".lobSubstr'");
        sql("CREATE TABLE DOC_TYPE(DOC_TYPE_CODE VARCHAR(50) PRIMARY KEY,DOC_GROUP VARCHAR(30))");
        sql("INSERT INTO DOC_TYPE VALUES('LNK','ORDER'),('LXK','ORDER'),('PNK','STOCK_IO'),('QDNH','DECISION')");
        sql("CREATE TABLE GOODS_CATEGORY(GOODS_CATEGORY_ID BIGINT PRIMARY KEY,CATEGORY_NAME VARCHAR(100))");
        sql("CREATE TABLE GOODS(GOODS_ID BIGINT PRIMARY KEY,GOODS_CATEGORY_ID BIGINT,GOODS_CODE VARCHAR(30),GOODS_NAME VARCHAR(255),UOM VARCHAR(30),STORAGE_DURATION INT)");
        sql("CREATE TABLE AP_DOMAIN(TYPE VARCHAR(50),CODE VARCHAR(50),NAME VARCHAR(255))");
        sql("CREATE TABLE DOC_HEADER(DOC_HEADER_ID BIGINT PRIMARY KEY,DOC_TYPE_CODE VARCHAR(50),DOC_NO VARCHAR(50),DIRECTION VARCHAR(20),APPROVAL_STATUS VARCHAR(30),STATUS INT,APPROVED_DATE DATE,CONCLUSION CLOB)");
        sql("CREATE TABLE DOC_ATTR(DOC_HEADER_ID BIGINT,FIELD_KEY VARCHAR(60),VALUE VARCHAR(2000))");
        sql("CREATE TABLE DOC_CROSS_REF(DOC_HEADER_ID BIGINT,LINK_DOC_HEADER_ID BIGINT,LINK_TYPE VARCHAR(30))");
        sql("CREATE TABLE STOCK_MOVEMENT(MOVEMENT_ID BIGINT PRIMARY KEY,WAREHOUSE_ID BIGINT,GOODS_ID BIGINT,MOVEMENT_TYPE VARCHAR(20),TOTAL_QTY DECIMAL(18,3),APPROVED_AT TIMESTAMP,VOUCHER_ID BIGINT,ORDER_ID BIGINT,MOVEMENT_STATUS VARCHAR(20),MOVEMENT_DATE DATE)");
        sql("CREATE TABLE STOCK_MOVEMENT_DETAIL(MOVEMENT_DETAIL_ID BIGINT PRIMARY KEY,MOVEMENT_ID BIGINT,STOCK_INVENTORY_DETAIL_ID BIGINT,QTY DECIMAL(18,3))");
        sql("CREATE TABLE STOCK_INVENTORY_DETAIL(STOCK_INVENTORY_DETAIL_ID BIGINT PRIMARY KEY,QTY DECIMAL(18,3),EXPORT_VOUCHER_NO VARCHAR(50),GOODS_CONDITION VARCHAR(30),QUALITY_GRADE VARCHAR(50),STORAGE_DEADLINE DATE)");
        sql("INSERT INTO GOODS_CATEGORY VALUES(1,'Lương thực')");
        sql("INSERT INTO GOODS VALUES(1,1,'0102','Gạo tẻ','5',24)");
        sql("INSERT INTO AP_DOMAIN VALUES('UNIT','5','kg')");

        // QĐ 10: 1 lệnh duyệt (30). QĐ 11: lệnh 32 duyệt + 33 từ chối. QĐ 12: 2 lệnh duyệt (34, 35) ⇒ không đoán.
        header(10, "QDNH", "QD-10", "DaDuyet"); header(11, "QDNH", "QD-11", "DaDuyet"); header(12, "QDNH", "QD-12", "DaDuyet");
        header(30, "LNK", "LNK-30", "DaDuyet"); link(30, 10, "DECISION");
        header(36, "LNK", "LNK-36", "DaDuyet");
        header(32, "LNK", "LNK-32", "DaDuyet"); link(32, 11, "DECISION");
        header(33, "LNK", "LNK-33", "TuChoi"); link(33, 11, "DECISION");
        header(34, "LNK", "LNK-34", "DaDuyet"); link(34, 12, "DECISION");
        header(35, "LNK", "LNK-35", "DaDuyet"); link(35, 12, "DECISION");
        header(40, "PNK", "PNK-40", "DaDuyet"); link(40, 30, "ORDER"); link(40, 10, "DECISION");
        header(42, "PNK", "PNK-42", "DaDuyet"); link(42, 11, "DECISION");
        header(43, "PNK", "PNK-43", "DaDuyet"); link(43, 12, "DECISION");
        header(44, "PNK", "PNK-44", "DaDuyet"); link(44, 36, "ORDER"); link(44, 11, "DECISION");

        // 100: phiếu gắn lệnh 30 — 60 còn tồn + 1 serial đi bảo hành.
        movement(100, 500, "IMPORT", 70, 40, null, "APPROVED", "2026-10-01");
        sql("INSERT INTO STOCK_INVENTORY_DETAIL VALUES(1,60,NULL,'NORMAL','Loại 1',DATE '2099-01-01')");
        sql("INSERT INTO STOCK_INVENTORY_DETAIL VALUES(2,10,'PXK-BH','OUT_FOR_SERVICE','Loại 1',DATE '2000-01-01')");
        sql("INSERT INTO STOCK_MOVEMENT_DETAIL VALUES(1,100,1,60),(2,100,2,10)");
        // 101: ghi sổ có ORDER_ID = 30, đã xuất thường hết ⇒ dòng tồn chi tiết bị xoá, dòng con còn lại (mồ côi).
        movement(101, 501, "IMPORT", 25, null, 30L, "APPROVED", "2026-09-01");
        sql("INSERT INTO STOCK_MOVEMENT_DETAIL VALUES(3,101,98,20),(4,101,99,5)");
        // 102: phiếu cũ chỉ gắn QĐ 11 ⇒ thuộc lệnh 32 (lệnh duyệt duy nhất của QĐ); ghi sổ kiểu cũ, không dòng con.
        movement(102, 502, "IMPORT", 40, 42, null, "APPROVED", "2026-08-01");
        movement(103, 503, "IMPORT", 15, 43, null, "APPROVED", "2026-08-02");   // QĐ 12 có 2 lệnh ⇒ không đoán
        movement(104, 504, "IMPORT", 15, 44, null, "APPROVED", "2026-08-03");   // gắn lệnh khác ⇒ không về 32
        movement(105, 500, "IMPORT", 99, 40, null, "HOLD", "2026-10-02");       // chưa ghi sổ
        movement(106, 500, "EXPORT", -5, 40, null, "APPROVED", "2026-10-03");   // không phải lần nhập

        // Chất lượng: lệnh 30 có 2 phiếu duyệt — lấy phiếu MỚI hơn (71, không đạt); kho 502 có phiếu "Không phát hiện…".
        quality(70, "PKNCL", "2026-10-05", "Đạt", "RESULT", "Đạt"); link(70, 30, "ORDER");
        quality(71, "PKTCL", "2026-10-10", "Ẩm vượt chuẩn", "RESULT", "Không đạt"); link(71, 30, "ORDER");
        quality(72, "PKNCL", "2026-10-11", "Không phát hiện sâu mọt", "WAREHOUSE_ID", "502");
        sql("INSERT INTO DOC_ATTR VALUES(72,'RESULT','Không phát hiện sâu mọt')");

        WarehouseTreeHelper tree = mock(WarehouseTreeHelper.class);
        when(tree.ancestorsOf(any())).thenReturn(Map.of());
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString())).thenAnswer(c -> c.getArgument(0));
        service = new StockOrderGoodsServiceImpl(new StockOrderGoodsRepository(em), tree, messages, TestCatalogs.execConfig());
        ReflectionTestUtils.setField(service, "nearExpiryDays", 90);
    }

    @Test
    @DisplayName("Lệnh có phiếu gắn lệnh: tầng ORDER (liên kết phiếu + ORDER_ID), bỏ HOLD/xuất, mới nhất trước")
    void orderTier() {
        StockOrderGoodsDto dto = service.byOrder("LNK-30");

        assertThat(dto.items()).extracting(StockOrderGoodsDto.Item::movementId).containsExactly(100L, 101L);
        assertThat(dto.items()).extracting(StockOrderGoodsDto.Item::matchedBy).containsOnly("ORDER");
        var kept = dto.items().get(0);
        assertThat(kept.remainingQty()).isEqualByComparingTo("60");
        assertThat(kept.storageDeadline()).hasToString("2099-01-01");      // chỉ phần còn trong kho
        assertThat(kept.quality()).isEqualTo("Ẩm vượt chuẩn");
        assertThat(kept.goodsCondition()).isEqualTo("WARNING");            // phiếu mới nhất không đạt
        assertThat(kept.uom()).isEqualTo("kg");
    }

    @Test
    @DisplayName("Lệnh xuất (LXK) mang DIRECTION=IMPORT do dữ liệu lỗi KHÔNG phải lệnh nhập: chỉ loại ở import-order-doc-types")
    void exportOrderStampedImportIsNotAnImportOrder() {
        header(37, "LXK", "LXK-37", "DaDuyet");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.byOrder("LXK-37"))
                .isInstanceOf(com.fis.core.exception.NotFoundException.class);
    }

    @Test
    @DisplayName("Xuất thường hết: dòng tồn chi tiết đã xoá ⇒ còn 0, Đã xuất hết (không coi là ghi sổ kiểu cũ)")
    void fullyExported() {
        var gone = service.byOrder("LNK-30").items().get(1);

        assertThat(gone.remainingQty()).isEqualByComparingTo("0");
        assertThat(gone.goodsCondition()).isEqualTo("EXPORTED");
    }

    @Test
    @DisplayName("Phiếu cũ chỉ gắn QĐ: về lệnh duyệt duy nhất của QĐ; lệnh từ chối, QĐ 2 lệnh, phiếu gắn lệnh khác thì không")
    void decisionFallback() {
        var items = service.byOrder("LNK-32").items();

        assertThat(items).extracting(StockOrderGoodsDto.Item::movementId).containsExactly(102L);
        var legacy = items.get(0);
        assertThat(legacy.matchedBy()).isEqualTo("DECISION");
        assertThat(legacy.remainingQty()).isEqualByComparingTo("40");     // không dòng con ⇒ cả số nhập
        assertThat(legacy.storageDeadline()).hasToString("2028-08-01");   // ngày nhập + 24 tháng
        assertThat(legacy.deadlineSource()).isEqualTo("DERIVED");
        assertThat(legacy.quality()).isEqualTo("Không phát hiện sâu mọt");
        assertThat(legacy.goodsCondition()).isEqualTo("NORMAL");          // "Không phát hiện…" không phải không đạt

        assertThat(service.byOrder("LNK-33").items()).isEmpty();
        assertThat(service.byOrder("LNK-34").items()).isEmpty();
    }

    private void header(long id, String type, String no, String approval) {
        sql("INSERT INTO DOC_HEADER(DOC_HEADER_ID,DOC_TYPE_CODE,DOC_NO,DIRECTION,APPROVAL_STATUS,STATUS) VALUES("
                + id + ",'" + type + "','" + no + "','IMPORT','" + approval + "',1)");
    }

    private void link(long from, long to, String type) {
        sql("INSERT INTO DOC_CROSS_REF VALUES(" + from + "," + to + ",'" + type + "')");
    }

    private void movement(long id, long warehouse, String type, int qty, Integer voucher, Long order, String status, String date) {
        sql("INSERT INTO STOCK_MOVEMENT VALUES(" + id + "," + warehouse + ",1,'" + type + "'," + qty + ",NULL," + voucher
                + "," + order + ",'" + status + "',DATE '" + date + "')");
    }

    private void quality(long id, String type, String approved, String conclusion, String key, String value) {
        sql("INSERT INTO DOC_HEADER VALUES(" + id + ",'" + type + "','" + type + "-" + id + "','IMPORT','DaDuyet',1,DATE '"
                + approved + "','" + conclusion + "')");
        sql("INSERT INTO DOC_ATTR VALUES(" + id + ",'" + key + "','" + value + "')");
    }

    private void sql(String sql) {
        em.createNativeQuery(sql).executeUpdate();
    }
}
