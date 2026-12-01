package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.repository.StockPostingRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.persistence.EntityManager;
import jakarta.validation.ValidationException;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Ghi sổ kho theo cấu hình chứng từ — chạy đúng SQL production trên H2 chế độ Oracle.
 * Kịch bản: PNK (IN) nhập kho · PXK (OUT) giữ → duyệt / từ chối / hủy · xuất bảo hành rồi nhập về · STOCK_POST_ON.
 */
class StockPostingServiceTest {

    private static SessionFactory factory;
    private EntityManager em;
    private StockPostingServiceImpl service;
    private DocTypeRepository docTypes;

    @BeforeAll
    static void database() {
        Configuration config = new Configuration();
        config.setProperty("hibernate.connection.driver_class", "org.h2.Driver");
        config.setProperty("hibernate.connection.url",
                "jdbc:h2:mem:stock_posting;MODE=Oracle;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE");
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
        for (String seq : List.of("SEQ_STOCK_INVENTORY", "SEQ_STOCK_INVENTORY_DETAIL", "SEQ_STOCK_MOVEMENT",
                "SEQ_STOCK_MOVEMENT_DETAIL")) {
            sql("CREATE SEQUENCE " + seq + " START WITH 1000");
        }
        sql("CREATE TABLE DOC_GRID_ATTR(DOC_HEADER_ID BIGINT, GRID_KEY VARCHAR(60), ROW_NO INT, FIELD_KEY VARCHAR(60), VALUE VARCHAR(4000))");
        sql("CREATE TABLE DOC_ATTR(DOC_HEADER_ID BIGINT, FIELD_KEY VARCHAR(60), VALUE VARCHAR(4000))");
        sql("CREATE TABLE DOC_CROSS_REF(DOC_HEADER_ID BIGINT, LINK_DOC_HEADER_ID BIGINT, LINK_TYPE VARCHAR(30))");
        sql("CREATE TABLE GOODS(GOODS_ID BIGINT PRIMARY KEY, MANAGE_SERIAL INT)");
        sql("INSERT INTO GOODS VALUES (10, 0), (20, 0), (30, 1)");   // 30 = vật tư quản lý theo serial
        sql("CREATE TABLE DOC_HEADER(DOC_HEADER_ID BIGINT PRIMARY KEY, DOC_NO VARCHAR(50), STATUS INT,"
                + " APPROVAL_STATUS VARCHAR(30), METHOD VARCHAR(30), VOUCHER_NO VARCHAR(50))");
        sql("CREATE TABLE DOC_TYPE(DOC_TYPE_ID BIGINT PRIMARY KEY, DOC_TYPE_CODE VARCHAR(50))");
        sql("CREATE TABLE DOC_TYPE_FIELD(DOC_TYPE_ID BIGINT, GRID_KEY VARCHAR(60), FIELD_KEY VARCHAR(60), STATUS INT)");
        sql("INSERT INTO DOC_TYPE VALUES (1, 'NHVK'), (2, 'XHTT')");
        sql("INSERT INTO DOC_TYPE_FIELD VALUES (1, 'SERIAL', 'SERIAL_NO', 1), (1, 'SERIAL', 'WARRANTY_START_DATE', 1),"
                + " (1, 'SERIAL', 'WARRANTY_END_DATE', 1), (2, 'SERIAL', 'SERIAL_NO', 1)");
        sql("CREATE TABLE STOCK_INVENTORY(STOCK_INVENTORY_ID BIGINT PRIMARY KEY, GOODS_ID BIGINT, WAREHOUSE_ID BIGINT,"
                + " TOTAL_QTY DECIMAL(18,3), HOLD_QTY DECIMAL(18,3), CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP,"
                + " UPDATED_BY VARCHAR(100), UPDATED_AT TIMESTAMP)");
        sql("CREATE TABLE STOCK_INVENTORY_DETAIL(STOCK_INVENTORY_DETAIL_ID BIGINT PRIMARY KEY, STOCK_INVENTORY_ID BIGINT,"
                + " SERIAL_NO VARCHAR(100), QTY DECIMAL(18,3), UNIT_PRICE DECIMAL(18,2), IMPORT_VOUCHER_NO VARCHAR(50),"
                + " EXPORT_VOUCHER_NO VARCHAR(50), GOODS_CONDITION VARCHAR(20), WARRANTY_START_DATE DATE, WARRANTY_END_DATE DATE, SERVICE_COUNT INT, OPENING_QTY DECIMAL(18,3), USED_AREA DECIMAL(18,2),"
                + " CREATED_BY VARCHAR(100),"
                + " CREATED_AT TIMESTAMP, UPDATED_BY VARCHAR(100), UPDATED_AT TIMESTAMP)");
        sql("CREATE TABLE STOCK_MOVEMENT(MOVEMENT_ID BIGINT PRIMARY KEY, STOCK_INVENTORY_ID BIGINT, MOVEMENT_TYPE VARCHAR(20),"
                + " TOTAL_QTY DECIMAL(18,3), BALANCE_AFTER DECIMAL(18,3), WAREHOUSE_ID BIGINT, GOODS_ID BIGINT,"
                + " METHOD VARCHAR(30), VOUCHER_ID BIGINT, ORDER_ID BIGINT, DECISION_ID BIGINT, FROM_MOVEMENT_ID BIGINT,"
                + " APPROVED_AT TIMESTAMP, MOVEMENT_DATE DATE, MOVEMENT_STATUS VARCHAR(20) DEFAULT 'APPROVED' NOT NULL,"
                + " CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP, UPDATED_BY VARCHAR(100), UPDATED_AT TIMESTAMP)");
        sql("CREATE TABLE STOCK_MOVEMENT_DETAIL(MOVEMENT_DETAIL_ID BIGINT PRIMARY KEY, MOVEMENT_ID BIGINT,"
                + " STOCK_INVENTORY_DETAIL_ID BIGINT, SERIAL_NO VARCHAR(100), QTY DECIMAL(18,3), UNIT_PRICE DECIMAL(18,2),"
                + " USED_AREA DECIMAL(18,2), CREATED_BY VARCHAR(100),"
                + " CREATED_AT TIMESTAMP)");

        docTypes = mock(DocTypeRepository.class);
        type("PNK", "IN", "APPROVED");
        type("PXK", "OUT", "APPROVED");
        type("BBGN", "NONE", "APPROVED");
        type("XHTT", "OUT", "CREATED");
        type("NHVK", "NONE", "APPROVED");
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(inv -> inv.getArgument(0));
        ExportServiceMethods serviceMethods = new ExportServiceMethods(TestApDomain.withServiceMethods());
        StockPostingRepository repository = new StockPostingRepository();
        ReflectionTestUtils.setField(repository, "entityManager", em);
        StockPostingWriter writer = new StockPostingWriter(repository, messages);
        registration = new StockSerialRegistration(repository, messages);
        service = new StockPostingServiceImpl(docTypes, repository, writer,
                new StockSerialConfirmation(repository, writer, messages, serviceMethods), registration,
                serviceMethods, messages);
    }

    private StockSerialRegistration registration;

    @Test
    void importApprovedCreatesInventoryLotAndSerialsWithBalance() {
        DocHeader pnk = doc(1, "PNK", null, "PNK-1");
        line(1, 1, 10, 5, "100", null);
        line(1, 2, 20, 5, "1", "S1");
        line(1, 3, 20, 5, "1", "S2");
        attr(1, "RECEIVE_DATE", "2026-10-10");

        status(pnk, AppConstants.ApprovalStatus.APPROVED);

        assertThat(qty(10, 5)).containsExactly(dec("100"), dec("0"));
        assertThat(qty(20, 5)).containsExactly(dec("2"), dec("0"));
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IN ('S1','S2') AND IMPORT_VOUCHER_NO='PNK-1'")).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=1 AND MOVEMENT_TYPE='IMPORT'"
                + " AND MOVEMENT_STATUS='APPROVED' AND MOVEMENT_DATE=DATE '2026-10-10'")).isEqualTo(2);
        assertThat(one("SELECT BALANCE_AFTER FROM STOCK_MOVEMENT WHERE VOUCHER_ID=1 AND GOODS_ID=10")).isEqualByComparingTo("100");
        // Duyệt lại (gọi trùng) không ghi thêm.
        status(pnk, AppConstants.ApprovalStatus.APPROVED);
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=1")).isEqualTo(2);
    }

    @Test
    void exportHoldsOnSubmitThenApprovesSameRowAndConsumesStock() {
        receive(1, 10, 5, "100", null);
        receive(2, 20, 5, "1", "S1");
        DocHeader pxk = doc(10, "PXK", "XUAT_XBAN", "PXK-1");
        line(10, 1, 10, 5, "30", null);
        line(10, 2, 20, 5, "1", "S1");

        status(pxk, AppConstants.ApprovalStatus.PENDING);
        assertThat(qty(10, 5)).containsExactly(dec("100"), dec("30"));
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10 AND MOVEMENT_STATUS='HOLD'"
                + " AND MOVEMENT_TYPE='EXPORT' AND BALANCE_AFTER IS NULL")).isEqualTo(2);
        status(pxk, AppConstants.ApprovalStatus.PENDING);
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10")).isEqualTo(2);

        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        assertThat(qty(10, 5)).containsExactly(dec("70"), dec("0"));
        assertThat(qty(20, 5)).containsExactly(dec("0"), dec("0"));
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10 AND MOVEMENT_STATUS='APPROVED'")).isEqualTo(2);
        assertThat(one("SELECT BALANCE_AFTER FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10 AND GOODS_ID=10")).isEqualByComparingTo("70");
        assertThat(one("SELECT SUM(QTY) FROM STOCK_INVENTORY_DETAIL d JOIN STOCK_INVENTORY i"
                + " ON i.STOCK_INVENTORY_ID=d.STOCK_INVENTORY_ID WHERE i.GOODS_ID=10")).isEqualByComparingTo("70");
        // Xuất thường: serial rời kho ⇒ xoá dòng chi tiết.
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO='S1'")).isZero();
    }

    @Test
    void holdBlocksOverIssueAndDoubleHoldOfSameSerial() {
        receive(1, 10, 5, "50", null);
        receive(2, 20, 5, "1", "S1");
        receive(3, 20, 5, "1", "S2");
        DocHeader first = doc(10, "PXK", null, "PXK-1");
        line(10, 1, 10, 5, "40", null);
        line(10, 2, 20, 5, "1", "S1");
        status(first, AppConstants.ApprovalStatus.PENDING);

        DocHeader second = doc(11, "PXK", null, "PXK-2");
        line(11, 1, 10, 5, "20", null);
        assertThatThrownBy(() -> status(second, AppConstants.ApprovalStatus.PENDING))
                .isInstanceOf(ValidationException.class).hasMessage("stock.exceeded");

        DocHeader third = doc(12, "PXK", null, "PXK-3");
        line(12, 1, 20, 5, "1", "S1");
        assertThatThrownBy(() -> status(third, AppConstants.ApprovalStatus.PENDING))
                .isInstanceOf(ValidationException.class).hasMessage("stock.serial.notAvailable");
    }

    @Test
    void rejectReleasesHoldAndResubmitHoldsAgain() {
        receive(1, 10, 5, "50", null);
        DocHeader pxk = doc(10, "PXK", null, "PXK-1");
        line(10, 1, 10, 5, "40", null);
        status(pxk, AppConstants.ApprovalStatus.PENDING);

        status(pxk, AppConstants.ApprovalStatus.REJECTED);
        assertThat(qty(10, 5)).containsExactly(dec("50"), dec("0"));
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10 AND MOVEMENT_STATUS='CANCEL'")).isEqualTo(1);

        status(pxk, AppConstants.ApprovalStatus.PENDING);
        assertThat(qty(10, 5)).containsExactly(dec("50"), dec("40"));
    }

    @Test
    void cancelApprovedVoucherReversesStockAndShiftsLaterBalances() {
        DocHeader pnk = receive(1, 10, 5, "100", null);
        DocHeader pxk = doc(10, "PXK", null, "PXK-1");
        line(10, 1, 10, 5, "30", null);
        status(pxk, AppConstants.ApprovalStatus.PENDING);
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        receive(2, 10, 5, "5", null);
        assertThat(one("SELECT BALANCE_AFTER FROM STOCK_MOVEMENT WHERE VOUCHER_ID=2")).isEqualByComparingTo("75");

        status(pxk, AppConstants.ApprovalStatus.CANCELLED);

        assertThat(qty(10, 5)).containsExactly(dec("105"), dec("0"));
        assertThat(one("SELECT BALANCE_AFTER FROM STOCK_MOVEMENT WHERE VOUCHER_ID=2")).isEqualByComparingTo("105");
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10 AND MOVEMENT_STATUS='CANCEL'"
                + " AND BALANCE_AFTER IS NULL")).isEqualTo(1);
        assertThat(one("SELECT SUM(QTY) FROM STOCK_INVENTORY_DETAIL")).isEqualByComparingTo("105");

        // Nhập đã bị xuất/giữ quá phần còn lại thì không cho hủy.
        DocHeader hold = doc(11, "PXK", null, "PXK-2");
        line(11, 1, 10, 5, "100", null);
        status(hold, AppConstants.ApprovalStatus.PENDING);
        assertThatThrownBy(() -> status(pnk, AppConstants.ApprovalStatus.CANCELLED))
                .isInstanceOf(ValidationException.class).hasMessage("stock.cancel.alreadyUsed");
    }

    @Test
    void movementDetailsCarryUnitPriceOfTheirOwnVoucherLine() {
        DocHeader pnk = doc(1, "PNK", null, "PNK-1");
        line(1, 1, 10, 5, "100", null);
        grid(1, 1, "UNIT_PRICE", "12000");
        status(pnk, AppConstants.ApprovalStatus.APPROVED);
        DocHeader pxk = doc(10, "PXK", null, "PXK-1");
        line(10, 1, 10, 5, "30", null);
        grid(10, 1, "UNIT_PRICE", "15000");
        status(pxk, AppConstants.ApprovalStatus.PENDING);
        status(pxk, AppConstants.ApprovalStatus.APPROVED);

        assertThat(one("SELECT md.UNIT_PRICE FROM STOCK_MOVEMENT_DETAIL md JOIN STOCK_MOVEMENT m"
                + " ON m.MOVEMENT_ID = md.MOVEMENT_ID WHERE m.VOUCHER_ID = 1")).as("nhập = giá lô").isEqualByComparingTo("12000");
        assertThat(one("SELECT md.UNIT_PRICE FROM STOCK_MOVEMENT_DETAIL md JOIN STOCK_MOVEMENT m"
                + " ON m.MOVEMENT_ID = md.MOVEMENT_ID WHERE m.VOUCHER_ID = 10")).as("xuất = đơn giá phiếu xuất")
                .isEqualByComparingTo("15000");
        assertThat(one("SELECT UNIT_PRICE FROM STOCK_INVENTORY_DETAIL")).as("giá gốc của lô giữ nguyên")
                .isEqualByComparingTo("12000");
    }

    @Test
    void cancelImportIsBlockedWhenItsOwnLotWasPartlyIssuedEvenIfOtherLotsCoverIt() {
        DocHeader pnk1 = receive(1, 10, 5, "100", null);
        receive(2, 10, 5, "50", null);
        DocHeader pxk = doc(10, "PXK", null, "PXK-1");
        line(10, 1, 10, 5, "30", null);
        status(pxk, AppConstants.ApprovalStatus.PENDING);
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        assertThat(qty(10, 5)).as("tổng tồn 120 vẫn đủ 100 cần hoàn").containsExactly(dec("120"), dec("0"));

        assertThatThrownBy(() -> status(pnk1, AppConstants.ApprovalStatus.CANCELLED))
                .isInstanceOf(ValidationException.class).hasMessage("stock.cancel.alreadyUsed");
        // Lô của PNK-2 không bị trừ bù.
        assertThat(one("SELECT QTY FROM STOCK_INVENTORY_DETAIL WHERE IMPORT_VOUCHER_NO = 'PNK-2'"))
                .isEqualByComparingTo("50");
    }

    @Test
    void cancelOfFullExportRestoresLotWithOriginalIdSoMovementHistoryStillLinks() {
        receive(1, 10, 5, "100", null);
        header(1, "PNK-1", "DaDuyet", null);
        grid(1, 1, "UNIT_PRICE", "12000");
        long lotId = count("SELECT STOCK_INVENTORY_DETAIL_ID FROM STOCK_INVENTORY_DETAIL");
        DocHeader pxk = doc(10, "PXK", null, "PXK-1");
        line(10, 1, 10, 5, "100", null);
        status(pxk, AppConstants.ApprovalStatus.PENDING);
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL")).as("xuất hết ⇒ dòng lô bị xoá").isZero();

        status(pxk, AppConstants.ApprovalStatus.CANCELLED);

        assertThat(count("SELECT STOCK_INVENTORY_DETAIL_ID FROM STOCK_INVENTORY_DETAIL")).isEqualTo(lotId);
        assertThat(text("SELECT IMPORT_VOUCHER_NO FROM STOCK_INVENTORY_DETAIL")).isEqualTo("PNK-1");
        assertThat(one("SELECT QTY FROM STOCK_INVENTORY_DETAIL")).isEqualByComparingTo("100");
        assertThat(one("SELECT UNIT_PRICE FROM STOCK_INVENTORY_DETAIL")).as("đơn giá lấy lại từ dòng hàng phiếu nhập")
                .isEqualByComparingTo("12000");
    }

    @Test
    void openingLotEmptiedByExportKeepsItsRowAndIsRefilledOnCancel() {
        receive(1, 10, 5, "1", null);
        long inv = count("SELECT STOCK_INVENTORY_ID FROM STOCK_INVENTORY");
        sql("INSERT INTO STOCK_INVENTORY_DETAIL (STOCK_INVENTORY_DETAIL_ID, STOCK_INVENTORY_ID, QTY, UNIT_PRICE, OPENING_QTY)"
                + " VALUES (1, " + inv + ", 40, 9000, 40)");   // số dư khởi tạo, ID nhỏ nhất ⇒ bị trừ trước
        sql("UPDATE STOCK_INVENTORY SET TOTAL_QTY = 41");
        DocHeader pxk = doc(10, "PXK", null, "PXK-1");
        line(10, 1, 10, 5, "40", null);
        status(pxk, AppConstants.ApprovalStatus.PENDING);
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        assertThat(one("SELECT QTY FROM STOCK_INVENTORY_DETAIL WHERE STOCK_INVENTORY_DETAIL_ID = 1"))
                .as("số dư khởi tạo hết hàng vẫn giữ dòng").isEqualByComparingTo("0");

        status(pxk, AppConstants.ApprovalStatus.CANCELLED);

        assertThat(one("SELECT QTY FROM STOCK_INVENTORY_DETAIL WHERE STOCK_INVENTORY_DETAIL_ID = 1")).isEqualByComparingTo("40");
        assertThat(one("SELECT OPENING_QTY FROM STOCK_INVENTORY_DETAIL WHERE STOCK_INVENTORY_DETAIL_ID = 1"))
                .isEqualByComparingTo("40");
        assertThat(one("SELECT UNIT_PRICE FROM STOCK_INVENTORY_DETAIL WHERE STOCK_INVENTORY_DETAIL_ID = 1"))
                .isEqualByComparingTo("9000");
    }

    @Test
    void serviceExportKeepsSerialOutForServiceAndReturnImportRestoresIt() {
        receive(1, 20, 5, "1", "S1");
        DocHeader out = doc(10, "PXK", "XUAT_BHANH", "PXK-BH");
        line(10, 1, 20, 5, "1", "S1");
        status(out, AppConstants.ApprovalStatus.PENDING);
        status(out, AppConstants.ApprovalStatus.APPROVED);
        assertThat(text("SELECT GOODS_CONDITION || '|' || EXPORT_VOUCHER_NO FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO='S1'"))
                .isEqualTo("OUT_FOR_SERVICE|PXK-BH");

        DocHeader back = doc(11, "PNK", "NHAP_BHANH", "PNK-BH");
        line(11, 1, 20, 5, "1", "S1");
        status(back, AppConstants.ApprovalStatus.APPROVED);

        assertThat(text("SELECT GOODS_CONDITION || '|' || SERVICE_COUNT || '|' || EXPORT_VOUCHER_NO FROM STOCK_INVENTORY_DETAIL"
                + " WHERE SERIAL_NO='S1'")).isEqualTo("NORMAL|1|PXK-BH");
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO='S1'")).isEqualTo(1);
        assertThat(one("SELECT FROM_MOVEMENT_ID FROM STOCK_MOVEMENT WHERE VOUCHER_ID=11")).isEqualByComparingTo(
                one("SELECT MOVEMENT_ID FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10"));
        assertThat(qty(20, 5)).containsExactly(dec("1"), dec("0"));
    }

    @Test
    void noneEffectWritesNothingAndPostOnCreatedPostsAtSubmit() {
        DocHeader bbgn = doc(1, "BBGN", null, "BB-1");
        line(1, 1, 10, 5, "10", null);
        status(bbgn, AppConstants.ApprovalStatus.APPROVED);
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT")).isZero();

        type("PNK", "IN", "CREATED");
        DocHeader pnk = doc(2, "PNK", null, "PNK-2");
        line(2, 1, 10, 5, "10", null);
        status(pnk, AppConstants.ApprovalStatus.PENDING);
        assertThat(qty(10, 5)).containsExactly(dec("10"), dec("0"));
        status(pnk, AppConstants.ApprovalStatus.APPROVED);
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=2")).isEqualTo(1);
    }

    @Test
    void invalidLineAndMissingStockAreRejected() {
        DocHeader pnk = doc(1, "PNK", null, "PNK-1");
        line(1, 1, 10, 5, "abc", null);
        // Chặn ngay lúc gửi duyệt, không đợi bước ký cuối.
        assertThatThrownBy(() -> status(pnk, AppConstants.ApprovalStatus.PENDING))
                .isInstanceOf(ValidationException.class).hasMessage("stock.line.invalid");
        assertThatThrownBy(() -> status(pnk, AppConstants.ApprovalStatus.APPROVED))
                .isInstanceOf(ValidationException.class).hasMessage("stock.line.invalid");

        DocHeader pxk = doc(2, "PXK", null, "PXK-1");
        line(2, 1, 99, 5, "1", null);
        assertThatThrownBy(() -> status(pxk, AppConstants.ApprovalStatus.PENDING))
                .isInstanceOf(ValidationException.class).hasMessage("stock.notInStock");
    }

    @Test
    void balanceChainFollowsPostingTimeNotMovementId() {
        receive(1, 10, 5, "100", null);
        DocHeader pxk = doc(10, "PXK", null, "PXK-1");
        line(10, 1, 10, 5, "30", null);
        status(pxk, AppConstants.ApprovalStatus.PENDING);          // dòng xuất nhận ID NHỎ lúc giữ
        DocHeader pnk = receive(2, 10, 5, "10", null);             // nhập ghi sổ trước, ID lớn hơn
        status(pxk, AppConstants.ApprovalStatus.APPROVED);         // xuất ghi sổ SAU
        sql("UPDATE STOCK_MOVEMENT SET APPROVED_AT = TIMESTAMP '2026-10-14 08:00:00' WHERE VOUCHER_ID = 1");
        sql("UPDATE STOCK_MOVEMENT SET APPROVED_AT = TIMESTAMP '2026-10-14 09:00:00' WHERE VOUCHER_ID = 2");
        sql("UPDATE STOCK_MOVEMENT SET APPROVED_AT = TIMESTAMP '2026-10-14 10:00:00' WHERE VOUCHER_ID = 10");
        assertThat(one("SELECT BALANCE_AFTER FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10")).isEqualByComparingTo("80");

        status(pnk, AppConstants.ApprovalStatus.CANCELLED);

        assertThat(qty(10, 5)).containsExactly(dec("70"), dec("0"));
        assertThat(one("SELECT BALANCE_AFTER FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10")).isEqualByComparingTo("70");
        assertThat(one("SELECT BALANCE_AFTER FROM STOCK_MOVEMENT WHERE VOUCHER_ID=1")).isEqualByComparingTo("100");
    }

    @Test
    void cancelIsBlockedWhenSerialsMovedAfterTheVoucher() {
        DocHeader pnk = receive(1, 20, 5, "1", "S1");
        receive(2, 20, 5, "1", "S2");
        DocHeader pxk = doc(10, "PXK", null, "PXK-1");
        line(10, 1, 20, 5, "1", "S1");
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        // S1 đã xuất thường: hủy phiếu nhập S1 sẽ làm tổng tồn lệch dòng chi tiết.
        assertThatThrownBy(() -> status(pnk, AppConstants.ApprovalStatus.CANCELLED))
                .isInstanceOf(ValidationException.class).hasMessage("stock.cancel.serialMoved");

        // S1 được nhập lại bằng phiếu khác: hủy phiếu xuất không được dựng bản trùng.
        receive(3, 20, 5, "1", "S1");
        assertThatThrownBy(() -> status(pxk, AppConstants.ApprovalStatus.CANCELLED))
                .isInstanceOf(ValidationException.class).hasMessage("stock.cancel.serialMoved");
    }

    @Test
    void serialLineMustBeExactlyOneUnit() {
        DocHeader pnk = doc(1, "PNK", null, "PNK-1");
        line(1, 1, 20, 5, "5", "S1");
        assertThatThrownBy(() -> status(pnk, AppConstants.ApprovalStatus.APPROVED))
                .isInstanceOf(ValidationException.class).hasMessage("stock.serial.qtyNotOne");
    }

    @Test
    void serialGoodsStayHeldAtVoucherApprovalAndAreDeductedWhenSerialsAreSaved() {
        receive(1, 30, 5, "1", "VT-1");
        receive(2, 30, 5, "1", "VT-2");
        receive(3, 30, 5, "1", "VT-3");
        header(2, "PNK-2", "DaDuyet", null);
        long vt2Id = count("SELECT STOCK_INVENTORY_DETAIL_ID FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO = 'VT-2'");
        DocHeader pxk = doc(10, "PXK", "XUAT_XBAN", "PXK-VT");
        header(10, "PXK-VT", "DaDuyet", "XUAT_XBAN");
        line(10, 1, 30, 5, "2", null);
        status(pxk, AppConstants.ApprovalStatus.PENDING);
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        // Duyệt phiếu xuất: hàng serial CHƯA trừ, vẫn tạm giữ.
        assertThat(qty(30, 5)).containsExactly(dec("3"), dec("2"));
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10 AND MOVEMENT_STATUS='HOLD'")).isEqualTo(1);

        DocHeader xhtt = doc(20, "XHTT", null, "XHTT-1");
        xhtt.setVoucherNo("PXK-VT");
        serial(20, 1, "VT-1");
        serial(20, 2, "VT-2");
        service.onSave(xhtt);
        assertThat(qty(30, 5)).containsExactly(dec("1"), dec("0"));
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10 AND MOVEMENT_STATUS='APPROVED'"
                + " AND BALANCE_AFTER=1")).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IN ('VT-1','VT-2')")).isZero();

        // Lưu lại không đổi gì: không ghi thêm.
        service.onSave(xhtt);
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT_DETAIL md JOIN STOCK_MOVEMENT m ON m.MOVEMENT_ID=md.MOVEMENT_ID"
                + " WHERE m.VOUCHER_ID=10")).isEqualTo(2);

        // BR6: sửa serial → trả về giữ rồi chốt lại theo danh sách mới.
        sql("DELETE FROM DOC_GRID_ATTR WHERE DOC_HEADER_ID=20 AND ROW_NO=2");
        serial(20, 2, "VT-3");
        service.onSave(xhtt);
        assertThat(qty(30, 5)).containsExactly(dec("1"), dec("0"));
        assertThat(text("SELECT SERIAL_NO FROM STOCK_INVENTORY_DETAIL")).isEqualTo("VT-2");
        // Serial dựng lại giữ ĐÚNG ID + số phiếu nhập cũ ⇒ lịch sử biến động vẫn nối về lần nhập gốc.
        assertThat(count("SELECT STOCK_INVENTORY_DETAIL_ID FROM STOCK_INVENTORY_DETAIL")).isEqualTo(vt2Id);
        assertThat(text("SELECT IMPORT_VOUCHER_NO FROM STOCK_INVENTORY_DETAIL")).isEqualTo("PNK-2");
        assertThat(text("SELECT LISTAGG(md.SERIAL_NO, ',') WITHIN GROUP (ORDER BY md.SERIAL_NO) FROM STOCK_MOVEMENT_DETAIL md"
                + " JOIN STOCK_MOVEMENT m ON m.MOVEMENT_ID = md.MOVEMENT_ID WHERE m.VOUCHER_ID = 10")).isEqualTo("VT-1,VT-3");
    }

    @Test
    void serialDocumentPostedOnApprovalOnlyHoldsAtSaveAndDeductsExactlyOnceWhenApproved() {
        // xuat-hang-theo-serial.md BR6 (28/10/2026): STOCK_POST_ON = APPROVED ⇒ Lưu / Gửi duyệt chỉ giữ chỗ, Đã duyệt mới trừ
        type("XHTT", "OUT", "APPROVED");
        receive(1, 30, 5, "1", "VT-1");
        receive(2, 30, 5, "1", "VT-2");
        DocHeader pxk = doc(10, "PXK", "XUAT_XBAN", "PXK-VT");
        header(10, "PXK-VT", "DaDuyet", "XUAT_XBAN");
        line(10, 1, 30, 5, "2", null);
        status(pxk, AppConstants.ApprovalStatus.PENDING);
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        DocHeader xhtt = doc(20, "XHTT", null, "XHTT-1");
        xhtt.setVoucherNo("PXK-VT");
        serial(20, 1, "VT-1");

        // Lưu bản thiếu serial: không trừ, không chặn (BR2 — Dự thảo được lưu thiếu)
        xhtt.setApprovalStatus(AppConstants.ApprovalStatus.DRAFT);
        service.onSave(xhtt);
        assertThat(qty(30, 5)).containsExactly(dec("2"), dec("2"));

        // Gửi duyệt khi chưa đủ serial ⇒ chặn (BR2)
        assertThatThrownBy(() -> status(xhtt, AppConstants.ApprovalStatus.PENDING))
                .isInstanceOf(ValidationException.class).hasMessage("stock.serial.countMismatch");

        serial(20, 2, "VT-2");
        status(xhtt, AppConstants.ApprovalStatus.PENDING);
        assertThat(qty(30, 5)).containsExactly(dec("2"), dec("2"));
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10 AND MOVEMENT_STATUS='HOLD'")).isEqualTo(1);

        // Đã duyệt ⇒ trừ đúng 1 lần; đồng bộ lại không trừ thêm
        status(xhtt, AppConstants.ApprovalStatus.APPROVED);
        assertThat(qty(30, 5)).containsExactly(dec("0"), dec("0"));
        service.sync(xhtt);
        service.onSave(xhtt);
        assertThat(qty(30, 5)).containsExactly(dec("0"), dec("0"));
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10 AND MOVEMENT_STATUS='APPROVED'")).isEqualTo(1);

        // Hủy văn bản ⇒ serial trả về tồn, phiếu xuất giữ hàng lại
        status(xhtt, AppConstants.ApprovalStatus.CANCELLED);
        assertThat(qty(30, 5)).containsExactly(dec("2"), dec("2"));
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IN ('VT-1','VT-2')")).isEqualTo(2);
    }

    @Test
    void onlyOutDocumentPointingAtAVoucherPostsThroughThatVoucher() {
        // XG-01: XHTT ghi sổ trên dòng giữ của phiếu xuất (VOUCHER_NO) ⇒ không đòi khoá hệ thống trong lưới của nó
        header(10, "PXK-VT", "DaDuyet", null);
        DocHeader xhtt = doc(20, "XHTT", null, "XHTT-1");
        xhtt.setVoucherNo("PXK-VT");
        assertThat(service.postsThroughVoucher(xhtt)).isTrue();

        DocHeader orphan = doc(21, "XHTT", null, "XHTT-2");
        orphan.setVoucherNo("PXK-KHONG-CO");
        assertThat(service.postsThroughVoucher(orphan)).isFalse();
        DocHeader noVoucher = doc(22, "XHTT", null, "XHTT-3");
        assertThat(service.postsThroughVoucher(noVoucher)).isFalse();
        // PXK tự ghi dòng hàng của nó; loại không tác động kho trỏ phiếu (NHVK) không tính
        assertThat(service.postsThroughVoucher(doc(11, "PXK", null, "PXK-2"))).isFalse();
        DocHeader nhvk = doc(23, "NHVK", null, "NHVK-1");
        nhvk.setVoucherNo("PXK-VT");
        assertThat(service.postsThroughVoucher(nhvk)).isFalse();
    }

    @Test
    void rejectedSerialDocumentPostedOnApprovalNeverTouchesStock() {
        type("XHTT", "OUT", "APPROVED");
        receive(1, 30, 5, "1", "VT-1");
        DocHeader pxk = doc(10, "PXK", null, "PXK-VT");
        header(10, "PXK-VT", "DaDuyet", null);
        line(10, 1, 30, 5, "1", null);
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        DocHeader xhtt = doc(20, "XHTT", null, "XHTT-1");
        xhtt.setVoucherNo("PXK-VT");
        serial(20, 1, "VT-1");

        status(xhtt, AppConstants.ApprovalStatus.PENDING);
        status(xhtt, AppConstants.ApprovalStatus.REJECTED);

        assertThat(qty(30, 5)).containsExactly(dec("1"), dec("1"));
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10 AND MOVEMENT_STATUS='HOLD'")).isEqualTo(1);
    }

    @Test
    void serialCountMustMatchHeldQuantity() {
        receive(1, 30, 5, "1", "VT-1");
        receive(2, 30, 5, "1", "VT-2");
        DocHeader pxk = doc(10, "PXK", null, "PXK-VT");
        header(10, "PXK-VT", "DaDuyet", null);
        line(10, 1, 30, 5, "2", null);
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        DocHeader xhtt = doc(20, "XHTT", null, "XHTT-1");
        xhtt.setVoucherNo("PXK-VT");
        serial(20, 1, "VT-1");
        assertThatThrownBy(() -> service.onSave(xhtt))
                .isInstanceOf(ValidationException.class).hasMessage("stock.serial.countMismatch");
    }

    @Test
    void postOnCreatedWritesAtSaveAndRewritesOnlyWhenLinesChange() {
        type("PNK", "IN", "CREATED");
        DocHeader pnk = doc(2, "PNK", null, "PNK-2");
        line(2, 1, 10, 5, "10", null);
        service.onSave(pnk);
        assertThat(qty(10, 5)).containsExactly(dec("10"), dec("0"));
        service.onSave(pnk);
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=2")).isEqualTo(1);

        sql("UPDATE DOC_GRID_ATTR SET VALUE='15' WHERE DOC_HEADER_ID=2 AND FIELD_KEY='ACTUAL_QTY'");
        service.onSave(pnk);
        assertThat(qty(10, 5)).containsExactly(dec("15"), dec("0"));
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=2 AND MOVEMENT_STATUS='CANCEL'")).isEqualTo(1);

        // Loại ghi lúc duyệt thì lưu không đụng kho.
        DocHeader normal = doc(3, "PXK", null, "PXK-3");
        line(3, 1, 10, 5, "1", null);
        service.onSave(normal);
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=3")).isZero();
    }

    // ---------------------------------------------------------------- helpers

    // ── Tích lượng kho sử dụng (phieu-nhap-kho.md 12b, cột USED_AREA thêm 29/10) ──

    @Test
    void usedAreaOfImportVoucherIsSplitByQuantityAndRemovedWhenVoucherIsCancelled() {
        DocHeader pnk = doc(1, "PNK", null, "PNK-1");
        line(1, 1, 10, 5, "100", null);
        line(1, 2, 20, 5, "1", "S1");
        line(1, 3, 20, 5, "1", "S2");
        attr(1, "WH_USED_AREA", "10");

        status(pnk, AppConstants.ApprovalStatus.APPROVED);

        // 102 đơn vị: hàng 10 (100) nhận 9.80, hàng 20 (2) nhận phần còn lại 0.20 chia đều 2 serial.
        assertThat(one("SELECT USED_AREA FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NULL")).isEqualByComparingTo("9.80");
        assertThat(one("SELECT USED_AREA FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO='S1'")).isEqualByComparingTo("0.10");
        assertThat(one("SELECT USED_AREA FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO='S2'")).isEqualByComparingTo("0.10");
        assertThat(one("SELECT SUM(USED_AREA) FROM STOCK_INVENTORY_DETAIL")).isEqualByComparingTo("10");
        assertThat(one("SELECT SUM(md.USED_AREA) FROM STOCK_MOVEMENT_DETAIL md JOIN STOCK_MOVEMENT m"
                + " ON m.MOVEMENT_ID = md.MOVEMENT_ID WHERE m.VOUCHER_ID = 1")).isEqualByComparingTo("10");

        status(pnk, AppConstants.ApprovalStatus.CANCELLED);

        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL")).isZero();
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=1 AND MOVEMENT_STATUS='CANCEL'")).isEqualTo(2);
    }

    @Test
    void voucherWithoutUsedAreaLeavesColumnEmptyAndExportDoesNotTouchIt() {
        receive(1, 10, 5, "100", null);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE USED_AREA IS NULL")).isEqualTo(1);

        DocHeader pnk = doc(2, "PNK", null, "PNK-2");
        line(2, 1, 10, 5, "50", null);
        attr(2, "WH_USED_AREA", "abc");            // không phải số ⇒ không ghi
        status(pnk, AppConstants.ApprovalStatus.APPROVED);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE USED_AREA IS NULL")).isEqualTo(2);

        DocHeader pnk3 = doc(3, "PNK", null, "PNK-3");
        line(3, 1, 10, 5, "20", null);
        attr(3, "WH_USED_AREA", "7.5");
        status(pnk3, AppConstants.ApprovalStatus.APPROVED);
        DocHeader pxk = doc(10, "PXK", null, "PXK-1");
        line(10, 1, 10, 5, "160", null);               // xuất hết lô 1, 2 và một phần lô 3
        status(pxk, AppConstants.ApprovalStatus.PENDING);
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        assertThat(one("SELECT USED_AREA FROM STOCK_INVENTORY_DETAIL WHERE IMPORT_VOUCHER_NO='PNK-3'")).isEqualByComparingTo("7.5");
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT_DETAIL md JOIN STOCK_MOVEMENT m ON m.MOVEMENT_ID = md.MOVEMENT_ID"
                + " WHERE m.VOUCHER_ID = 10 AND md.USED_AREA IS NOT NULL")).isZero();
    }

    @Test
    void cancellingFullExportRestoresLotWithUsedAreaOfItsImport() {
        header(1, "PNK-1", "DaDuyet", null);
        DocHeader pnk = doc(1, "PNK", null, "PNK-1");
        line(1, 1, 10, 5, "100", null);
        attr(1, "WH_USED_AREA", "12.34");
        status(pnk, AppConstants.ApprovalStatus.APPROVED);
        DocHeader pxk = doc(10, "PXK", null, "PXK-1");
        line(10, 1, 10, 5, "100", null);
        status(pxk, AppConstants.ApprovalStatus.PENDING);
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL")).isZero();

        status(pxk, AppConstants.ApprovalStatus.CANCELLED);

        assertThat(one("SELECT USED_AREA FROM STOCK_INVENTORY_DETAIL WHERE IMPORT_VOUCHER_NO='PNK-1'")).isEqualByComparingTo("12.34");
    }

    @Test
    void returnFromServiceAddsUsedAreaToSerialRowAndCancelSubtractsIt() {
        receive(1, 20, 5, "1", "S1");
        DocHeader out = doc(10, "PXK", "XUAT_BHANH", "PXK-BH");
        line(10, 1, 20, 5, "1", "S1");
        status(out, AppConstants.ApprovalStatus.PENDING);
        status(out, AppConstants.ApprovalStatus.APPROVED);
        DocHeader back = doc(11, "PNK", "NHAP_BHANH", "PNK-BH");
        line(11, 1, 20, 5, "1", "S1");
        attr(11, "WH_USED_AREA", "3");
        status(back, AppConstants.ApprovalStatus.APPROVED);
        assertThat(one("SELECT USED_AREA FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO='S1'")).isEqualByComparingTo("3");

        status(back, AppConstants.ApprovalStatus.CANCELLED);

        assertThat(text("SELECT GOODS_CONDITION || '|' || COALESCE(TO_CHAR(USED_AREA), 'null') FROM STOCK_INVENTORY_DETAIL"
                + " WHERE SERIAL_NO='S1'")).isEqualTo("OUT_FOR_SERVICE|null");
    }

    @Test
    void nhvkSplitAndMergeKeepTheVoucherUsedArea() {
        header(1, "PNK-1", "DaDuyet", null);
        DocHeader pnk = doc(1, "PNK", null, "PNK-1");
        line(1, 1, 30, 5, "3", null);
        attr(1, "WH_USED_AREA", "10");
        status(pnk, AppConstants.ApprovalStatus.APPROVED);
        DocHeader nhvk = nhvk(50, "PNK-1");
        serialRow(50, 1, "S1", "2026-10-14", "2028-10-14");
        serialRow(50, 2, "S2", "2026-10-14", "2028-10-14");
        serialRow(50, 3, "S3", "2026-10-14", "2028-10-14");

        service.onSave(nhvk);

        assertThat(one("SELECT USED_AREA FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO='S1'")).isEqualByComparingTo("3.33");
        assertThat(one("SELECT USED_AREA FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO='S3'")).isEqualByComparingTo("3.34");
        assertThat(one("SELECT SUM(md.USED_AREA) FROM STOCK_MOVEMENT_DETAIL md JOIN STOCK_MOVEMENT m"
                + " ON m.MOVEMENT_ID = md.MOVEMENT_ID WHERE m.VOUCHER_ID = 1")).isEqualByComparingTo("10");

        service.onDelete(nhvk);

        assertThat(one("SELECT USED_AREA FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NULL")).isEqualByComparingTo("10");
        status(pnk, AppConstants.ApprovalStatus.CANCELLED);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL")).isZero();
    }

    @Test
    void usedAreaSplitKeepsTotalAndSkipsNonPositiveWeights() {
        assertThat(StockUsedArea.split(new BigDecimal("10"), List.of(BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE)))
                .extracting(BigDecimal::toPlainString).containsExactly("3.33", "3.33", "3.34");
        assertThat(StockUsedArea.split(new BigDecimal("5"), List.of(BigDecimal.ONE, BigDecimal.ZERO)))
                .extracting(v -> v == null ? null : v.toPlainString()).containsExactly("5.00", null);
        assertThat(StockUsedArea.split(null, List.of(BigDecimal.ONE))).containsExactly((BigDecimal) null);
    }

    private void header(long id, String docNo, String status, String method) {
        em.createNativeQuery("INSERT INTO DOC_HEADER (DOC_HEADER_ID, DOC_NO, STATUS, APPROVAL_STATUS, METHOD)"
                        + " VALUES (:id, :no, 1, :st, :m)")
                .setParameter("id", id).setParameter("no", docNo).setParameter("st", status).setParameter("m", method)
                .executeUpdate();
    }

    // ------------------------------------------- Nhập hàng vào kho theo serial (NHVK) — ngày bảo hành

    @Test
    void nhvkSplitsLotOfSerialGoodsIntoSerialRowsWithWarrantyDates() {
        receiveForNhvk(1, 30, "2");
        DocHeader nhvk = nhvk(50, "PNK-1");
        serialRow(50, 1, "S1", "2026-10-14", "2028-10-14T00:00:00");
        serialRow(50, 2, "S2", "14/10/2026", "không phải ngày");

        service.onSave(nhvk);

        assertThat(warranty("S1")).isEqualTo("2026-10-14|2028-10-14");
        assertThat(warranty("S2")).isEqualTo("2026-10-14|null");
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NULL")).isZero();
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE IMPORT_VOUCHER_NO='PNK-1' AND QTY=1")).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT_DETAIL WHERE SERIAL_NO IN ('S1','S2') AND QTY=1")).isEqualTo(2);
        assertThat(qty(30, 5)).containsExactly(dec("2"), dec("0"));
    }

    @Test
    void nhvkSplitsSerialsEvenWithoutGoodsFlagAndExportThenWaitsForSerialConfirmation() {
        receiveForNhvk(1, 20, "2");                // hàng 20: MANAGE_SERIAL = 0
        DocHeader nhvk = nhvk(50, "PNK-1");
        serialRow(50, 1, "S1", "2026-10-14", "2028-10-14");
        serialRow(50, 2, "S2", "2026-11-01", "2028-11-01");

        service.onSave(nhvk);

        assertThat(warranty("S1")).isEqualTo("2026-10-14|2028-10-14");
        assertThat(warranty("S2")).isEqualTo("2026-11-01|2028-11-01");
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NULL")).isZero();

        // Tồn đã theo serial ⇒ duyệt phiếu xuất chỉ giữ hàng, trừ khi lưu Xuất hàng theo serial.
        DocHeader pxk = doc(10, "PXK", null, "PXK-1");
        header(10, "PXK-1", "DaDuyet", null);
        line(10, 1, 20, 5, "1", null);
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        assertThat(qty(20, 5)).containsExactly(dec("2"), dec("1"));
        DocHeader xhtt = doc(20, "XHTT", null, "XHTT-1");
        xhtt.setVoucherNo("PXK-1");
        serial(20, 1, "S2");
        service.onSave(xhtt);
        assertThat(qty(20, 5)).containsExactly(dec("1"), dec("0"));
        assertThat(text("SELECT SERIAL_NO FROM STOCK_INVENTORY_DETAIL")).isEqualTo("S1");
    }

    @Test
    void deletingNhvkMergesSerialsBackIntoTheLot() {
        receiveForNhvk(1, 30, "2");
        DocHeader nhvk = nhvk(50, "PNK-1");
        serialRow(50, 1, "S1", "2026-10-14", "2028-10-14");
        serialRow(50, 2, "S2", "2026-10-14", "2028-10-14");
        service.onSave(nhvk);

        service.onDelete(nhvk);

        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NOT NULL")).isZero();
        assertThat(text("SELECT QTY || '|' || IMPORT_VOUCHER_NO FROM STOCK_INVENTORY_DETAIL")).startsWith("2");
        assertThat(text("SELECT IMPORT_VOUCHER_NO FROM STOCK_INVENTORY_DETAIL")).isEqualTo("PNK-1");
        assertThat(text("SELECT COUNT(*) || '|' || MAX(QTY) FROM STOCK_MOVEMENT_DETAIL md JOIN STOCK_MOVEMENT m"
                + " ON m.MOVEMENT_ID = md.MOVEMENT_ID WHERE m.VOUCHER_ID = 1 AND md.SERIAL_NO IS NULL")).startsWith("1|2");
        assertThat(qty(30, 5)).containsExactly(dec("2"), dec("0"));
        // Lập lại NHVK sau khi xoá vẫn gắn được.
        service.onSave(nhvk);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IN ('S1','S2')")).isEqualTo(2);
    }

    @Test
    void deletingNhvkIsBlockedWhenASerialAlreadyLeft() {
        receiveForNhvk(1, 30, "2");
        DocHeader nhvk = nhvk(50, "PNK-1");
        serialRow(50, 1, "S1", null, null);
        serialRow(50, 2, "S2", null, null);
        service.onSave(nhvk);
        DocHeader pxk = doc(10, "PXK", null, "PXK-1");
        header(10, "PXK-1", "DaDuyet", null);
        line(10, 1, 30, 5, "1", null);
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        DocHeader xhtt = doc(20, "XHTT", null, "XHTT-1");
        xhtt.setVoucherNo("PXK-1");
        serial(20, 1, "S1");
        service.onSave(xhtt);                    // S1 đã xuất

        assertThatThrownBy(() -> service.onDelete(nhvk)).isInstanceOf(ValidationException.class)
                .hasMessage("stock.serial.registeredMoved");
    }

    // ------------------------------------------- NHVK kiểu 1 (serial theo lô) / kiểu 3 (thiết bị + bộ phận)

    @Test
    void nhvkLotSerialsSplitAcrossReceiptLinesWithTheirQuantities() {
        DocHeader pnk = doc(1, "PNK", null, "PNK-1");
        header(1, "PNK-1", "DaDuyet", null);
        line(1, 1, 30, 5, "3", null);
        line(1, 2, 30, 6, "2", null);
        status(pnk, AppConstants.ApprovalStatus.APPROVED);
        DocHeader nhvk = nhvk(50, "PNK-1");
        attr(50, "SERIAL_TYPE", "1");
        lotRow(50, 1, "LO-A", "4", "2026-10-28");
        lotRow(50, 2, "LO-B", "1", null);
        serial(50, 1, "CU-1");                      // dòng cũ của lưới thiết bị (đổi kiểu) — không được đọc

        service.onSave(nhvk);

        assertThat(text("SELECT LISTAGG(SERIAL_NO || ':' || CAST(QTY AS INT), ',') WITHIN GROUP (ORDER BY SERIAL_NO, QTY)"
                + " FROM STOCK_INVENTORY_DETAIL")).isEqualTo("LO-A:1,LO-A:3,LO-B:1");
        assertThat(warranty("LO-B")).isEqualTo("null|null");
        assertThat(qty(30, 5)).containsExactly(dec("3"), dec("0"));
        assertThat(qty(30, 6)).containsExactly(dec("2"), dec("0"));
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO = 'CU-1'")).isZero();

        // Lưu lại cùng danh sách: không ghi lại; đổi số lượng lô: gộp về lô rồi tách theo danh sách mới
        service.onSave(nhvk);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL")).isEqualTo(3);
        em.createNativeQuery("UPDATE DOC_GRID_ATTR SET VALUE = '3' WHERE DOC_HEADER_ID = 50 AND GRID_KEY = 'SERIAL_LOT'"
                + " AND ROW_NO = 1 AND FIELD_KEY = 'LOT_QTY'").executeUpdate();
        em.createNativeQuery("UPDATE DOC_GRID_ATTR SET VALUE = '2' WHERE DOC_HEADER_ID = 50 AND GRID_KEY = 'SERIAL_LOT'"
                + " AND ROW_NO = 2 AND FIELD_KEY = 'LOT_QTY'").executeUpdate();
        service.onSave(nhvk);
        assertThat(text("SELECT LISTAGG(SERIAL_NO || ':' || CAST(QTY AS INT), ',') WITHIN GROUP (ORDER BY SERIAL_NO, QTY)"
                + " FROM STOCK_INVENTORY_DETAIL")).isEqualTo("LO-A:3,LO-B:2");

        service.onDelete(nhvk);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NOT NULL")).isZero();
    }

    @Test
    void nhvkLotTotalMayBeBelowButNotAboveTheReceivedQuantity() {
        receiveForNhvk(1, 30, "5");
        DocHeader nhvk = nhvk(50, "PNK-1");
        attr(50, "SERIAL_TYPE", "1");
        lotRow(50, 1, "LO-A", "4", null);

        // Lưu dở (vòng 8 Q17): chưa đủ thì chưa gắn serial vào tồn
        service.onSave(nhvk);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NOT NULL")).isZero();

        lotRow(50, 2, "LO-B", "2", null);
        assertThatThrownBy(() -> service.onSave(nhvk)).isInstanceOf(ValidationException.class)
                .hasMessage("stock.serial.importCountMismatch");
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NOT NULL")).isZero();
    }

    @Test
    void nhvkDeviceAndPartTypeRegistersOnlyDeviceSerialsAsUnits() {
        receiveForNhvk(1, 30, "2");
        DocHeader nhvk = nhvk(50, "PNK-1");
        attr(50, "SERIAL_TYPE", "3");
        serialRow(50, 1, "TB-1", null, null);
        serialRow(50, 2, "TB-2", null, null);
        em.createNativeQuery("INSERT INTO DOC_GRID_ATTR VALUES (50, 'SERIAL_PART', 1, 'SERIAL_NO', 'BP-1'),"
                + " (50, 'SERIAL_PART', 1, 'DEVICE_SERIAL_NO', 'TB-1')").executeUpdate();

        service.onSave(nhvk);

        assertThat(text("SELECT LISTAGG(SERIAL_NO || ':' || CAST(QTY AS INT), ',') WITHIN GROUP (ORDER BY SERIAL_NO)"
                + " FROM STOCK_INVENTORY_DETAIL")).isEqualTo("TB-1:1,TB-2:1");
    }

    private void lotRow(long doc, int row, String serial, String qty, String start) {
        em.createNativeQuery("INSERT INTO DOC_GRID_ATTR VALUES (:d, 'SERIAL_LOT', :r, 'SERIAL_NO', :v)")
                .setParameter("d", doc).setParameter("r", row).setParameter("v", serial).executeUpdate();
        em.createNativeQuery("INSERT INTO DOC_GRID_ATTR VALUES (:d, 'SERIAL_LOT', :r, 'LOT_QTY', :v)")
                .setParameter("d", doc).setParameter("r", row).setParameter("v", qty).executeUpdate();
        if (start != null) {
            em.createNativeQuery("INSERT INTO DOC_GRID_ATTR VALUES (:d, 'SERIAL_LOT', :r, 'WARRANTY_START_DATE', :v)")
                    .setParameter("d", doc).setParameter("r", row).setParameter("v", start).executeUpdate();
        }
    }

    @Test
    void deletingOrRejectingXhttReturnsSerialsToStockAndVoucherHoldsAgain() {
        receive(1, 30, 5, "1", "VT-1");
        receive(2, 30, 5, "1", "VT-2");
        DocHeader pxk = doc(10, "PXK", null, "PXK-VT");
        header(10, "PXK-VT", "DaDuyet", null);
        line(10, 1, 30, 5, "2", null);
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        DocHeader xhtt = doc(20, "XHTT", null, "XHTT-1");
        xhtt.setVoucherNo("PXK-VT");
        serial(20, 1, "VT-1");
        serial(20, 2, "VT-2");
        service.onSave(xhtt);
        assertThat(qty(30, 5)).containsExactly(dec("0"), dec("0"));

        service.onDelete(xhtt);
        assertThat(qty(30, 5)).containsExactly(dec("2"), dec("2"));
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IN ('VT-1','VT-2')")).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT WHERE VOUCHER_ID=10 AND MOVEMENT_STATUS='HOLD'")).isEqualTo(1);

        service.onSave(xhtt);
        assertThat(qty(30, 5)).containsExactly(dec("0"), dec("0"));
        status(xhtt, AppConstants.ApprovalStatus.REJECTED);
        assertThat(qty(30, 5)).containsExactly(dec("2"), dec("2"));

        service.onSave(xhtt);                    // từ chối: lưu không chốt lại
        assertThat(qty(30, 5)).containsExactly(dec("2"), dec("2"));
    }

    @Test
    void nhvkRowCountMustEqualReceivedQtyAndSerialsMustBeDistinct() {
        receiveForNhvk(1, 30, "2");
        DocHeader nhvk = nhvk(50, "PNK-1");
        serialRow(50, 1, "S1", null, null);

        // Lưu dở (BA chốt vòng 8 Q17): thiếu serial thì chưa gắn vào tồn, lô giữ nguyên
        service.onSave(nhvk);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NULL AND QTY=2")).isEqualTo(1);

        serialRow(50, 2, "S2", null, null);
        serialRow(50, 3, "S3", null, null);
        assertThatThrownBy(() -> service.onSave(nhvk)).isInstanceOf(ValidationException.class)
                .hasMessage("stock.serial.importCountMismatch");

        sql("DELETE FROM DOC_GRID_ATTR WHERE DOC_HEADER_ID = 50 AND ROW_NO > 1");
        serialRow(50, 2, "S1", null, null);
        assertThatThrownBy(() -> service.onSave(nhvk)).isInstanceOf(ValidationException.class)
                .hasMessage("stock.serial.duplicateInList");
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NULL AND QTY=2")).isEqualTo(1);
    }

    @Test
    void nhvkReducedBelowReceivedQtyGoesBackToTheLot() {
        receiveForNhvk(1, 30, "2");
        DocHeader nhvk = nhvk(50, "PNK-1");
        serialRow(50, 1, "S1", null, null);
        serialRow(50, 2, "S2", null, null);
        service.onSave(nhvk);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NOT NULL")).isEqualTo(2);

        sql("DELETE FROM DOC_GRID_ATTR WHERE DOC_HEADER_ID = 50 AND ROW_NO = 2");
        service.onSave(nhvk);

        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NOT NULL")).isZero();
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NULL AND QTY=2")).isEqualTo(1);
    }

    private DocHeader draftVoucherWithSerials(String progressStatus) {
        DocSerialProgress progress = mock(DocSerialProgress.class);
        ReflectionTestUtils.setField(registration, "serialProgress", progress);
        header(1, "PNK-1", "DuThao", null);
        DocHeader nhvk = nhvk(50, "PNK-1");
        serialRow(50, 1, "S1", "2026-10-14", null);
        serialRow(50, 2, "S2", "2026-10-14", null);
        DocHeader pnk = doc(1, "PNK", null, "PNK-1");
        line(1, 1, 30, 5, "2", null);
        when(progress.docsOfVoucher(pnk)).thenReturn(List.of(nhvk));
        when(progress.statusOf(nhvk)).thenReturn(progressStatus);
        // Phiếu còn Dự thảo: lưu NHVK chưa gắn gì (chưa có dòng nhập Đã duyệt)
        service.onSave(nhvk);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL")).isZero();
        return pnk;
    }

    @Test
    void serialsEnteredWhileTheVoucherWasDraftAreRegisteredWhenItIsApproved() {
        DocHeader pnk = draftVoucherWithSerials(DocSerialProgress.COMPLETED);

        status(pnk, AppConstants.ApprovalStatus.APPROVED);

        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE IMPORT_VOUCHER_NO='PNK-1' AND QTY=1"))
                .isEqualTo(2);
        assertThat(warranty("S1")).isEqualTo("2026-10-14|null");
    }

    @Test
    void incompleteSerialsStayOutOfStockWhenTheVoucherIsApproved() {
        DocHeader pnk = draftVoucherWithSerials(DocSerialProgress.IN_PROGRESS);

        status(pnk, AppConstants.ApprovalStatus.APPROVED);

        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NOT NULL")).isZero();
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NULL AND QTY=2")).isEqualTo(1);
    }

    @Test
    void nhvkResaveUpdatesDatesOrReRegistersChangedSerials() {
        receiveForNhvk(1, 30, "2");
        DocHeader nhvk = nhvk(50, "PNK-1");
        serialRow(50, 1, "S1", "2026-10-14", "2028-10-14");
        serialRow(50, 2, "S2", "2026-10-14", "2028-10-14");
        service.onSave(nhvk);
        long s1 = count("SELECT STOCK_INVENTORY_DETAIL_ID FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO='S1'");

        sql("UPDATE DOC_GRID_ATTR SET VALUE='2027-01-01' WHERE DOC_HEADER_ID=50 AND ROW_NO=1"
                + " AND FIELD_KEY='WARRANTY_END_DATE'");
        service.onSave(nhvk);
        assertThat(warranty("S1")).isEqualTo("2026-10-14|2027-01-01");
        assertThat(count("SELECT STOCK_INVENTORY_DETAIL_ID FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO='S1'"))
                .isEqualTo(s1);   // cùng danh sách serial: chỉ cập nhật ngày, giữ dòng

        sql("UPDATE DOC_GRID_ATTR SET VALUE='S3' WHERE DOC_HEADER_ID=50 AND ROW_NO=2 AND FIELD_KEY='SERIAL_NO'");
        service.onSave(nhvk);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IN ('S1','S3')")).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO='S2'")).isZero();
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT_DETAIL md JOIN STOCK_MOVEMENT m"
                + " ON m.MOVEMENT_ID=md.MOVEMENT_ID WHERE m.VOUCHER_ID=1")).isEqualTo(2);
        assertThat(qty(30, 5)).containsExactly(dec("2"), dec("0"));
    }

    @Test
    void nhvkCannotChangeSerialThatAlreadyLeftTheLot() {
        receiveForNhvk(1, 30, "2");
        DocHeader nhvk = nhvk(50, "PNK-1");
        serialRow(50, 1, "S1", null, null);
        serialRow(50, 2, "S2", null, null);
        service.onSave(nhvk);
        // S1 đã nằm trong một biến động khác (đã xuất rồi hủy, đang giữ…)
        sql("INSERT INTO STOCK_MOVEMENT_DETAIL (MOVEMENT_DETAIL_ID, MOVEMENT_ID, STOCK_INVENTORY_DETAIL_ID, SERIAL_NO, QTY)"
                + " SELECT 9999, 777, STOCK_INVENTORY_DETAIL_ID, 'S1', -1 FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO='S1'");
        sql("UPDATE DOC_GRID_ATTR SET VALUE='S9' WHERE DOC_HEADER_ID=50 AND ROW_NO=2 AND FIELD_KEY='SERIAL_NO'");

        assertThatThrownBy(() -> service.onSave(nhvk)).isInstanceOf(ValidationException.class)
                .hasMessage("stock.serial.registeredMoved");
    }

    @Test
    void nhvkIgnoresVoucherWithoutPostedImportAndDocTypesWithoutSerialGrid() {
        header(1, "PNK-1", "DaDuyet", null);      // phiếu nhập duyệt trước khi có ghi sổ kho: không có dòng nhập
        DocHeader nhvk = nhvk(50, "PNK-1");
        serialRow(50, 1, "S1", null, null);
        service.onSave(nhvk);

        receiveForNhvk(2, 30, "1");
        DocHeader bbgn = doc(60, "BBGN", null, "BBGN-1");
        bbgn.setVoucherNo("PNK-2");
        service.onSave(bbgn);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO IS NOT NULL")).isZero();
    }

    @Test
    void cancellingExportRestoresRegisteredSerialWithItsWarranty() {
        receiveForNhvk(1, 30, "1");
        DocHeader nhvk = nhvk(50, "PNK-1");
        serialRow(50, 1, "S1", "2026-10-01", "2027-10-01");
        service.onSave(nhvk);
        DocHeader pxk = doc(10, "PXK", null, "PXK-1");
        line(10, 1, 30, 5, "1", "S1");
        status(pxk, AppConstants.ApprovalStatus.APPROVED);
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO='S1'")).isZero();

        status(pxk, AppConstants.ApprovalStatus.CANCELLED);

        assertThat(warranty("S1")).isEqualTo("2026-10-01|2027-10-01");
    }

    /** Phiếu nhập {@code PNK-<id>} đã duyệt: 1 dòng hàng {@code goods} ở kho 5, không serial (như PNK vật tư thật). */
    private void receiveForNhvk(long id, long goods, String qty) {
        header(id, "PNK-" + id, "DaDuyet", null);
        receive(id, goods, 5, qty, null);
    }

    private DocHeader nhvk(long id, String voucherNo) {
        em.createNativeQuery("INSERT INTO DOC_HEADER (DOC_HEADER_ID, DOC_NO, STATUS, APPROVAL_STATUS, VOUCHER_NO)"
                        + " VALUES (:id, :no, 1, 'DuThao', :v)")
                .setParameter("id", id).setParameter("no", "NHVK-" + id).setParameter("v", voucherNo).executeUpdate();
        DocHeader doc = doc(id, "NHVK", null, "NHVK-" + id);
        doc.setVoucherNo(voucherNo);
        return doc;
    }

    private void serialRow(long doc, int row, String serial, String start, String end) {
        serial(doc, row, serial);
        if (start != null) {
            serialAttr(doc, row, "WARRANTY_START_DATE", start);
        }
        if (end != null) {
            serialAttr(doc, row, "WARRANTY_END_DATE", end);
        }
    }

    private String warranty(String serial) {
        return text("SELECT COALESCE(TO_CHAR(WARRANTY_START_DATE, 'YYYY-MM-DD'), 'null') || '|'"
                + " || COALESCE(TO_CHAR(WARRANTY_END_DATE, 'YYYY-MM-DD'), 'null') FROM STOCK_INVENTORY_DETAIL WHERE SERIAL_NO='"
                + serial + "'");
    }

    private void serialAttr(long doc, int row, String key, String value) {
        em.createNativeQuery("INSERT INTO DOC_GRID_ATTR VALUES (:d, 'SERIAL', :r, :k, :v)")
                .setParameter("d", doc).setParameter("r", row).setParameter("k", key).setParameter("v", value)
                .executeUpdate();
    }

    private void serial(long doc, int row, String serial) {
        em.createNativeQuery("INSERT INTO DOC_GRID_ATTR VALUES (:d, 'SERIAL', :r, 'SERIAL_NO', :v)")
                .setParameter("d", doc).setParameter("r", row).setParameter("v", serial).executeUpdate();
    }

    private DocHeader receive(long id, long goods, long warehouse, String qty, String serial) {
        DocHeader pnk = doc(id, "PNK", null, "PNK-" + id);
        line(id, 1, goods, warehouse, qty, serial);
        status(pnk, AppConstants.ApprovalStatus.APPROVED);
        return pnk;
    }

    private void status(DocHeader doc, String status) {
        doc.setApprovalStatus(status);
        service.sync(doc);
    }

    private void type(String code, String effect, String postOn) {
        DocType type = new DocType();
        ReflectionTestUtils.setField(type, "stockEffect", effect);
        ReflectionTestUtils.setField(type, "stockPostOn", postOn);
        when(docTypes.findByCodeIgnoreCase(code)).thenReturn(Optional.of(type));
    }

    private static DocHeader doc(long id, String type, String method, String docNo) {
        DocHeader doc = new DocHeader();
        doc.setDocHeaderId(id);
        doc.setDocTypeCode(type);
        doc.setMethod(method);
        doc.setDocNo(docNo);
        return doc;
    }

    private void line(long doc, int row, long goods, long warehouse, String qty, String serial) {
        grid(doc, row, "GOODS_ID", String.valueOf(goods));
        grid(doc, row, "WAREHOUSE_ID", String.valueOf(warehouse));
        grid(doc, row, "ACTUAL_QTY", qty);
        if (serial != null) {
            grid(doc, row, "SERIAL_NO", serial);
        }
    }

    private void grid(long doc, int row, String key, String value) {
        em.createNativeQuery("INSERT INTO DOC_GRID_ATTR VALUES (:d, 'GOODS', :r, :k, :v)")
                .setParameter("d", doc).setParameter("r", row).setParameter("k", key).setParameter("v", value)
                .executeUpdate();
    }

    private void attr(long doc, String key, String value) {
        em.createNativeQuery("INSERT INTO DOC_ATTR VALUES (:d, :k, :v)")
                .setParameter("d", doc).setParameter("k", key).setParameter("v", value).executeUpdate();
    }

    private List<BigDecimal> qty(long goods, long warehouse) {
        Object[] row = (Object[]) em.createNativeQuery("SELECT TOTAL_QTY, HOLD_QTY FROM STOCK_INVENTORY"
                        + " WHERE GOODS_ID = :g AND WAREHOUSE_ID = :w").setParameter("g", goods).setParameter("w", warehouse)
                .getSingleResult();
        return List.of(dec(row[0].toString()), dec(row[1].toString()));
    }

    private long count(String sql) {
        return ((Number) em.createNativeQuery(sql).getSingleResult()).longValue();
    }

    private BigDecimal one(String sql) {
        return new BigDecimal(em.createNativeQuery(sql).getSingleResult().toString());
    }

    private String text(String sql) {
        return String.valueOf(em.createNativeQuery(sql).getSingleResult());
    }

    /** So sánh BigDecimal không phụ thuộc scale (100 = 100.000). */
    private static BigDecimal dec(String value) {
        return new BigDecimal(value).stripTrailingZeros();
    }

    private void sql(String statement) {
        em.createNativeQuery(statement).executeUpdate();
    }
}
