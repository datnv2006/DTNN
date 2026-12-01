package com.fis.configengine.service;

import com.fis.configengine.dto.DocSerialDto;
import com.fis.configengine.model.request.DocSerialRequest;
import com.fis.core.helper.MessageHelper;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * "Serial còn trong kho" của màn Xuất hàng theo serial — cùng quy tắc với ghi sổ kho (14/10): bỏ serial đang đi bảo
 * hành, bỏ serial bị phiếu KHÁC giữ, GIỮ serial đã bảo hành về kho dù còn số phiếu xuất của lần đi trước.
 */
class DocGridSerialInStockTest {

    private static SessionFactory factory;
    private EntityManager em;
    private DocGridSerialService service;

    @BeforeAll
    static void database() {
        Configuration config = new Configuration();
        config.setProperty("hibernate.connection.driver_class", "org.h2.Driver");
        config.setProperty("hibernate.connection.url",
                "jdbc:h2:mem:doc_grid_serial;MODE=Oracle;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE");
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
        if (em != null) {
            em.getTransaction().rollback();
            em.close();
        }
    }

    @BeforeEach
    void seed() {
        em = factory.createEntityManager();
        em.getTransaction().begin();
        sql("DROP ALL OBJECTS");
        sql("CREATE TABLE WAREHOUSE(WAREHOUSE_ID BIGINT PRIMARY KEY, CODE VARCHAR(50), WH_LEVEL VARCHAR(20), PARENT_ID BIGINT)");
        sql("CREATE TABLE GOODS(GOODS_ID BIGINT PRIMARY KEY, GOODS_CODE VARCHAR(30), GOODS_NAME VARCHAR(255))");
        sql("CREATE TABLE STOCK_INVENTORY(STOCK_INVENTORY_ID BIGINT PRIMARY KEY, GOODS_ID BIGINT, WAREHOUSE_ID BIGINT)");
        sql("CREATE TABLE STOCK_INVENTORY_DETAIL(STOCK_INVENTORY_DETAIL_ID BIGINT PRIMARY KEY, STOCK_INVENTORY_ID BIGINT,"
                + " SERIAL_NO VARCHAR(100), GOODS_CONDITION VARCHAR(20), EXPORT_VOUCHER_NO VARCHAR(50))");
        sql("CREATE TABLE STOCK_MOVEMENT(MOVEMENT_ID BIGINT PRIMARY KEY, VOUCHER_ID BIGINT, MOVEMENT_STATUS VARCHAR(20))");
        sql("CREATE TABLE STOCK_MOVEMENT_DETAIL(MOVEMENT_DETAIL_ID BIGINT PRIMARY KEY, MOVEMENT_ID BIGINT,"
                + " STOCK_INVENTORY_DETAIL_ID BIGINT)");
        sql("INSERT INTO WAREHOUSE VALUES (1, 'L1', 'LOT', NULL)");
        sql("INSERT INTO GOODS VALUES (20, '020101', 'Nhà bạt')");
        sql("INSERT INTO STOCK_INVENTORY VALUES (2, 20, 1)");
        sql("INSERT INTO STOCK_INVENTORY_DETAIL VALUES"
                + " (101, 2, 'S-NEW', 'NORMAL', NULL),"           // mới nhập
                + " (102, 2, 'S-BACK', 'NORMAL', 'PXK-BH'),"      // đã bảo hành về: còn số phiếu xuất lần đi trước
                + " (103, 2, 'S-OUT', 'OUT_FOR_SERVICE', 'PXK-BH'),"  // đang đi bảo hành
                + " (104, 2, 'S-HELD', 'NORMAL', NULL),"          // phiếu 500 đang giữ
                + " (105, 2, 'S-MINE', 'NORMAL', NULL),"          // chính phiếu 600 đang giữ
                + " (106, 2, 'S-FREED', NULL, NULL)");            // từng bị giữ nhưng phiếu đã từ chối
        sql("INSERT INTO STOCK_MOVEMENT VALUES (1, 500, 'HOLD'), (2, 600, 'HOLD'), (3, 700, 'CANCEL')");
        sql("INSERT INTO STOCK_MOVEMENT_DETAIL VALUES (1, 1, 104), (2, 2, 105), (3, 3, 106)");
        service = new DocGridSerialService(mock(MessageHelper.class));
        ReflectionTestUtils.setField(service, "entityManager", em);
    }

    @Test
    void returnedSerialIsInStockButOutForServiceAndHeldByOthersAreNot() {
        DocSerialRequest req = new DocSerialRequest();
        req.setWarehouseId(1L);
        req.setGoodsId(20L);
        assertThat(service.listSerials(req)).extracting(DocSerialDto::getSerialNo)
                .containsExactly("S-BACK", "S-FREED", "S-NEW");
    }

    @Test
    void serialHeldByTheOpenVoucherStillShowsForThatVoucher() {
        DocSerialRequest req = new DocSerialRequest();
        req.setWarehouseId(1L);
        req.setExcludeDocHeaderId(600L);
        assertThat(service.listSerials(req)).extracting(DocSerialDto::getSerialNo)
                .contains("S-MINE").doesNotContain("S-HELD", "S-OUT");
        req.setExcludeDocHeaderId(500L);
        assertThat(service.listSerials(req)).extracting(DocSerialDto::getSerialNo)
                .contains("S-HELD").doesNotContain("S-MINE");
    }

    private void sql(String statement) {
        em.createNativeQuery(statement).executeUpdate();
    }
}
