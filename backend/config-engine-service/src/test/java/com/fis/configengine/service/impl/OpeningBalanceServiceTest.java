package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.model.request.OpeningBalanceLine;
import com.fis.configengine.model.request.OpeningBalanceSaveRequest;
import com.fis.configengine.model.response.OpeningBalanceDto;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.repository.OpeningBalanceRepository;
import com.fis.configengine.repository.StockPostingRepository;
import com.fis.configengine.service.OpeningBalanceExcel;
import com.fis.core.helper.MessageHelper;
import jakarta.persistence.EntityManager;
import jakarta.validation.ValidationException;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Số dư khởi tạo — chạy đúng SQL production trên H2 chế độ Oracle. Cây kho: Điểm kho 1 → Nhà kho 2 → Ngăn 3 (chia lô:
 * Lô 4, 5) + Ngăn 6 (không chia lô). Hàng 10 lương thực, 20 vật tư (loại VT-X phải nhập m²).
 */
class OpeningBalanceServiceTest {

    private static SessionFactory factory;
    private EntityManager em;
    private OpeningBalanceServiceImpl service;
    private StockPostingServiceImpl posting;
    private OpeningBalanceAreaSource areaSource;

    @BeforeAll
    static void database() {
        Configuration config = new Configuration();
        config.setProperty("hibernate.connection.driver_class", "org.h2.Driver");
        config.setProperty("hibernate.connection.url",
                "jdbc:h2:mem:opening_balance;MODE=Oracle;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE");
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
                "SEQ_STOCK_MOVEMENT_DETAIL", "SEQ_AP_DOMAIN")) {
            sql("CREATE SEQUENCE " + seq + " START WITH 1000");
        }
        sql("CREATE TABLE AP_DOMAIN(ID BIGINT PRIMARY KEY, TYPE VARCHAR(100), CODE VARCHAR(100), NAME VARCHAR(500),"
                + " VALUE VARCHAR(500), STATUS INT, CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP, UPDATED_BY VARCHAR(100),"
                + " UPDATED_AT TIMESTAMP)");
        sql("INSERT INTO AP_DOMAIN (ID, TYPE, CODE, NAME, VALUE, STATUS) VALUES"
                + " (1, 'OPENING_BALANCE_PARAM', 'AREA_CATEGORY_CODES', 'Loại hàng nhập m2', 'VT-X', 1),"
                + " (2, 'UNIT', '11', 'Tấn', NULL, 1)");
        sql("CREATE TABLE WAREHOUSE(WAREHOUSE_ID BIGINT PRIMARY KEY, PARENT_ID BIGINT, CODE VARCHAR(30), NAME VARCHAR(255),"
                + " WH_LEVEL VARCHAR(20), USABLE_CAPACITY_AREA DECIMAL(18,2), SORT_ORDER INT, STATUS INT)");
        sql("INSERT INTO WAREHOUSE VALUES (1, NULL, 'DK1', 'Điểm kho 1', 'SITE', NULL, 1, 1),"
                + " (2, 1, 'NK1', 'Nhà kho 1', 'BUILDING', 150, 1, 1), (3, 2, 'NG1', 'Ngăn 1', 'COMPARTMENT', NULL, 1, 1),"
                + " (4, 3, 'LO1', 'Lô 1', 'LOT', 100, 1, 1), (5, 3, 'LO2', 'Lô 2', 'LOT', NULL, 2, 1),"
                + " (6, 2, 'NG2', 'Ngăn 2', 'COMPARTMENT', NULL, 2, 1)");
        sql("CREATE TABLE GOODS_CATEGORY(GOODS_CATEGORY_ID BIGINT PRIMARY KEY, CATEGORY_CODE VARCHAR(50))");
        sql("INSERT INTO GOODS_CATEGORY VALUES (1, 'LT'), (2, 'VT-X')");
        sql("CREATE TABLE GOODS(GOODS_ID BIGINT PRIMARY KEY, GOODS_CODE VARCHAR(50), GOODS_NAME VARCHAR(255), UOM VARCHAR(30),"
                + " GOODS_CATEGORY_ID BIGINT, STATUS INT, MANAGE_SERIAL INT)");
        sql("INSERT INTO GOODS VALUES (10, 'G10', 'Gạo', '11', 1, 1, 0), (20, 'G20', 'Nhà bạt', '2', 2, 1, 0),"
                + " (30, 'G30', 'Thóc', '11', 1, 1, 0)");
        sql("CREATE TABLE DOC_GRID_ATTR(DOC_HEADER_ID BIGINT, GRID_KEY VARCHAR(60), ROW_NO INT, FIELD_KEY VARCHAR(60), VALUE VARCHAR(4000))");
        sql("CREATE TABLE DOC_ATTR(DOC_HEADER_ID BIGINT, FIELD_KEY VARCHAR(60), VALUE VARCHAR(4000))");
        sql("CREATE TABLE DOC_CROSS_REF(DOC_HEADER_ID BIGINT, LINK_DOC_HEADER_ID BIGINT, LINK_TYPE VARCHAR(30))");
        sql("CREATE TABLE DOC_HEADER(DOC_HEADER_ID BIGINT PRIMARY KEY, DOC_NO VARCHAR(50), STATUS INT,"
                + " APPROVAL_STATUS VARCHAR(30), METHOD VARCHAR(30), VOUCHER_NO VARCHAR(50))");
        sql("CREATE TABLE DOC_TYPE(DOC_TYPE_ID BIGINT PRIMARY KEY, DOC_TYPE_CODE VARCHAR(50))");
        sql("CREATE TABLE DOC_TYPE_FIELD(DOC_TYPE_ID BIGINT, GRID_KEY VARCHAR(60), FIELD_KEY VARCHAR(60), STATUS INT)");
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

        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(inv -> inv.getArgument(0));
        OpeningBalanceRepository repository = new OpeningBalanceRepository();
        ReflectionTestUtils.setField(repository, "entityManager", em);
        StockPostingRepository stock = new StockPostingRepository();
        ReflectionTestUtils.setField(stock, "entityManager", em);
        // Nguồn 12a (PNK.WH_REMAINING_CAPACITY) chạy CONNECT BY của Oracle — H2 không có, nên giả lập bằng câu cùng công
        // thức (vị trí + mọi ngăn/lô con, phần đang dùng theo tỷ lệ còn lại / SL gốc) viết bằng WITH RECURSIVE.
        areaSource = mock(OpeningBalanceAreaSource.class);
        OpeningBalanceAreaSource.Source source =
                new OpeningBalanceAreaSource.Source("PNK", "WH_REMAINING_CAPACITY", List.of("WAREHOUSE_ID"));
        when(areaSource.source()).thenReturn(Optional.of(source));
        when(areaSource.remaining(any(), any())).thenAnswer(inv -> remainingLikeReceipt(inv.getArgument(1)));
        service = new OpeningBalanceServiceImpl(repository, new OpeningBalanceValidator(messages),
                new OpeningBalanceLedger(repository, stock, messages), new OpeningBalanceExcel(messages), messages,
                areaSource);

        DocTypeRepository docTypes = mock(DocTypeRepository.class);
        DocType pxk = new DocType();
        ReflectionTestUtils.setField(pxk, "stockEffect", "OUT");
        ReflectionTestUtils.setField(pxk, "stockPostOn", "APPROVED");
        when(docTypes.findByCodeIgnoreCase("PXK")).thenReturn(Optional.of(pxk));
        StockPostingWriter writer = new StockPostingWriter(stock, messages);
        ExportServiceMethods serviceMethods = new ExportServiceMethods(TestApDomain.withServiceMethods());
        posting = new StockPostingServiceImpl(docTypes, stock, writer,
                new StockSerialConfirmation(stock, writer, messages, serviceMethods),
                new StockSerialRegistration(stock, messages), serviceMethods, messages);
    }

    @Test
    void optionsGoodsCarryUnitCodeAndNameFromUnitDomain() {
        var goods = service.options().goods();

        var rice = goods.stream().filter(g -> "G10".equals(g.code())).findFirst().orElseThrow();
        assertThat(rice.uom()).isEqualTo("11");
        assertThat(rice.uomName()).isEqualTo("Tấn");
        // Mã chưa khai trong nhóm UNIT: không có tên (Excel/FE tự rơi về mã)
        var tent = goods.stream().filter(g -> "G20".equals(g.code())).findFirst().orElseThrow();
        assertThat(tent.uom()).isEqualTo("2");
        assertThat(tent.uomName()).isNull();
    }

    @Test
    void saveWritesLotsIntoStockWithCommonOpeningDate() {
        OpeningBalanceDto dto = save("2026-01-01", line(null, 4, 10, "12000", "100", null),
                line(null, 4, 10, "13000", "50", null), line(null, 6, 20, "500000", "3", "40"));

        assertThat(dto.getOpeningDate()).isEqualTo("2026-01-01");
        assertThat(dto.isLocked()).isFalse();
        assertThat(dto.getLines()).hasSize(3).allMatch(l -> Boolean.FALSE.equals(l.getConsumed()));
        assertThat(one("SELECT TOTAL_QTY FROM STOCK_INVENTORY WHERE WAREHOUSE_ID=4 AND GOODS_ID=10")).isEqualByComparingTo("150");
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE OPENING_QTY = QTY"
                + " AND OPENING_DATE = DATE '2026-01-01' AND IMPORT_VOUCHER_NO IS NULL")).isEqualTo(3);
        assertThat(one("SELECT USED_AREA FROM STOCK_INVENTORY_DETAIL WHERE UNIT_PRICE=500000")).isEqualByComparingTo("40");
        // Không ghi biến động: số dư là "chứng từ đầu tiên của sổ", đọc qua OPENING_QTY
        assertThat(count("SELECT COUNT(*) FROM STOCK_MOVEMENT")).isZero();
        assertThat(count("SELECT COUNT(*) FROM AP_DOMAIN WHERE CODE='OPENING_DATE' AND VALUE='2026-01-01'")).isEqualTo(1);
    }

    @Test
    void editBeforeLockAdjustsTotalsMovesAndDeletes() {
        List<OpeningBalanceLine> saved = save("2026-01-01", line(null, 4, 10, "12000", "100", null),
                line(null, 6, 30, "9000", "20", null)).getLines();
        OpeningBalanceLine first = saved.get(0);
        first.setQty(new BigDecimal("80"));
        OpeningBalanceLine moved = saved.get(1);
        moved.setWarehouseId(5L);

        OpeningBalanceDto dto = save("2026-02-01", first, moved);

        assertThat(one("SELECT TOTAL_QTY FROM STOCK_INVENTORY WHERE WAREHOUSE_ID=4 AND GOODS_ID=10")).isEqualByComparingTo("80");
        assertThat(one("SELECT TOTAL_QTY FROM STOCK_INVENTORY WHERE WAREHOUSE_ID=6 AND GOODS_ID=30")).isEqualByComparingTo("0");
        assertThat(one("SELECT TOTAL_QTY FROM STOCK_INVENTORY WHERE WAREHOUSE_ID=5 AND GOODS_ID=30")).isEqualByComparingTo("20");
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE OPENING_DATE = DATE '2026-02-01'")).isEqualTo(2);

        save("2026-02-01", dto.getLines().get(0));   // bỏ dòng thứ hai = xóa
        assertThat(one("SELECT TOTAL_QTY FROM STOCK_INVENTORY WHERE WAREHOUSE_ID=5 AND GOODS_ID=30")).isEqualByComparingTo("0");
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL")).isEqualTo(1);
    }

    @Test
    void rejectsRuleViolations() {
        assertErrors(() -> save("2026-01-01", line(null, 3, 10, "1", "1", null)), "openingBalance.validation.lotRequired");
        assertErrors(() -> save("2026-01-01", line(null, 2, 10, "1", "1", null)), "openingBalance.validation.location");
        assertErrors(() -> save("2026-01-01", line(null, 4, 10, "1", "1", null), line(null, 4, 10, "1", "2", null)),
                "openingBalance.validation.duplicate");
        assertErrors(() -> save("2026-01-01", line(null, 4, 10, "1", "1", null), line(null, 4, 30, "1", "2", null)),
                "openingBalance.validation.oneGoods");
        assertErrors(() -> save("2026-01-01", line(null, 4, 10, "1", "-1", null)), "openingBalance.validation.qty");
        assertErrors(() -> save("2026-01-01", line(null, 6, 20, "1", "1", null)), "openingBalance.validation.usedArea");
        assertErrors(() -> save(null, line(null, 4, 10, "1", "1", null)), "openingBalance.openingDate.required");
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL")).isZero();
    }

    @Test
    void blocksUsedAreaOverRemainingAreaOfTheSelectedLocationLikeReceipt() {
        // Lô 1 đang có 60 m² từ phiếu nhập ⇒ còn 40 m²
        stockLot(4, 20, "5", "60");
        assertErrors(() -> save("2026-01-01", line(null, 4, 20, "1", "1", "41")), "openingBalance.validation.area");
        save("2026-01-01", line(null, 4, 20, "1", "1", "40"));
        // Nguồn nay đếm cả 40 m² số dư vừa lưu (còn 0) — lưu lại chính dòng đó không bị tính hai lần
        List<OpeningBalanceLine> lines = new ArrayList<>(service.get().getLines());
        save("2026-01-01", lines.toArray(OpeningBalanceLine[]::new));
        lines.get(0).setUsedArea(new BigDecimal("41"));
        assertErrors(() -> save("2026-01-01", lines.toArray(OpeningBalanceLine[]::new)), "openingBalance.validation.area");
        // Như ô 12a: chỉ vị trí đã chọn — Nhà kho 1 (150 m²) không bị cộng dồn: 60 + 40 + Ngăn 2 60 = 160 vẫn lưu được
        lines.get(0).setUsedArea(new BigDecimal("40"));
        lines.add(line(null, 6, 20, "2", "1", "60"));
        save("2026-01-01", lines.toArray(OpeningBalanceLine[]::new));
        assertThat(count("SELECT COUNT(*) FROM STOCK_INVENTORY_DETAIL WHERE OPENING_QTY IS NOT NULL")).isEqualTo(2);
    }

    @Test
    void areaInUseIsReleasedInProportionToWhatWasIssuedLikeReceipt() {
        // Lô 1: phiếu nhập 10 đơn vị chiếm 80 m², đã xuất 5 ⇒ đang dùng 40 ⇒ còn 60 (cùng công thức nguồn 12a)
        stockLot(4, 20, "5", "80");
        sql("INSERT INTO STOCK_MOVEMENT (MOVEMENT_ID, MOVEMENT_TYPE) VALUES (900, 'IMPORT')");
        sql("INSERT INTO STOCK_MOVEMENT_DETAIL (MOVEMENT_DETAIL_ID, MOVEMENT_ID, STOCK_INVENTORY_DETAIL_ID, QTY)"
                + " VALUES (900, 900, 900, 10)");
        assertErrors(() -> save("2026-01-01", line(null, 4, 20, "1", "1", "61")), "openingBalance.validation.area");
        save("2026-01-01", line(null, 4, 20, "1", "1", "60"));
    }

    @Test
    void noAreaCheckWithoutConfiguredSource() {
        when(areaSource.source()).thenReturn(Optional.empty());
        stockLot(4, 20, "5", "60");
        save("2026-01-01", line(null, 4, 20, "1", "1", "500"));
        assertThat(one("SELECT USED_AREA FROM STOCK_INVENTORY_DETAIL WHERE OPENING_QTY IS NOT NULL")).isEqualByComparingTo("500");
    }

    @Test
    void lockIsOneWay() {
        assertErrors(() -> service.lock(), "openingBalance.openingDate.required");
        List<OpeningBalanceLine> lines = save("2026-01-01", line(null, 4, 10, "1", "5", null)).getLines();

        OpeningBalanceDto locked = service.lock();

        assertThat(locked.isLocked()).isTrue();
        assertErrors(() -> service.lock(), "openingBalance.locked");
        assertErrors(() -> save("2026-01-01", lines.toArray(OpeningBalanceLine[]::new)), "openingBalance.locked");
        assertErrors(() -> service.importFile(file(row("DK1", "NK1", "NG1", "LO1", "G10", "1", "1", ""))),
                "openingBalance.locked");
    }

    @Test
    void exportConsumesOpeningLotAndThenBlocksEditing() {
        List<OpeningBalanceLine> lines = save("2026-01-01", line(null, 4, 10, "12000", "100", null)).getLines();
        DocHeader pxk = new DocHeader();
        pxk.setDocHeaderId(50L);
        pxk.setDocTypeCode("PXK");
        pxk.setDocNo("PXK-1");
        grid(50, 1, "GOODS_ID", "10");
        grid(50, 1, "WAREHOUSE_ID", "4");
        grid(50, 1, "ACTUAL_QTY", "30");
        pxk.setApprovalStatus(AppConstants.ApprovalStatus.APPROVED);

        posting.sync(pxk);

        assertThat(one("SELECT TOTAL_QTY FROM STOCK_INVENTORY WHERE WAREHOUSE_ID=4 AND GOODS_ID=10")).isEqualByComparingTo("70");
        assertThat(one("SELECT QTY FROM STOCK_INVENTORY_DETAIL WHERE OPENING_QTY IS NOT NULL")).isEqualByComparingTo("70");
        OpeningBalanceLine consumed = service.get().getLines().get(0);
        assertThat(consumed.getConsumed()).isTrue();
        consumed.setQty(new BigDecimal("90"));
        assertErrors(() -> save("2026-01-01", consumed), "openingBalance.line.consumed");
        assertErrors(() -> save("2026-01-01"), "openingBalance.line.consumedDelete");
        // Không đổi gì thì vẫn lưu được (mốc không đổi)
        save("2026-01-01", lines.get(0));
    }

    @Test
    void importResolvesCodesAndChecksLikeManualEntry() {
        List<OpeningBalanceLine> lines = service.importFile(file(row("DK1", "NK1", "NG1", "LO1", "G10", "12000", "100", ""),
                row("", "", "NG2", "", "G20", "5", "2", "30")));
        assertThat(lines).hasSize(2);
        assertThat(lines.get(0).getWarehouseId()).isEqualTo(4L);
        assertThat(lines.get(0).getRowNo()).isEqualTo(2);
        assertThat(lines.get(1).getWarehouseId()).isEqualTo(6L);
        assertThat(lines.get(1).getUsedArea()).isEqualByComparingTo("30");

        assertErrors(() -> service.importFile(file(row("DK1", "NK1", "NG2", "LO1", "G10", "1", "1", ""))),
                "openingBalance.import.hierarchy");
        assertErrors(() -> service.importFile(file(row("", "", "XX", "", "G10", "1", "1", ""))),
                "openingBalance.import.code");
        assertErrors(() -> service.importFile(file(row("", "", "", "LO1", "G20", "1", "1", "101"))),
                "openingBalance.validation.area");
        assertThat(service.template()).isNotEmpty();
    }

    // ── Hỗ trợ ────────────────────────────────────────────────────────────────

    private OpeningBalanceDto save(String date, OpeningBalanceLine... lines) {
        OpeningBalanceSaveRequest request = new OpeningBalanceSaveRequest();
        request.setOpeningDate(date);
        request.setLines(new ArrayList<>(List.of(lines)));
        return service.save(request);
    }

    private static OpeningBalanceLine line(Long id, long warehouse, long goods, String price, String qty, String area) {
        return OpeningBalanceLine.builder().id(id).warehouseId(warehouse).goodsId(goods).unitPrice(new BigDecimal(price))
                .qty(new BigDecimal(qty)).usedArea(area == null ? null : new BigDecimal(area)).build();
    }

    private void assertErrors(Runnable action, String key) {
        assertThatThrownBy(action::run).isInstanceOf(ValidationException.class).hasMessageContaining(key);
    }

    /** Lô sinh từ phiếu nhập (OPENING_QTY NULL) có tích lượng m². */
    private void stockLot(long warehouse, long goods, String qty, String area) {
        sql("INSERT INTO STOCK_INVENTORY VALUES (900, " + goods + ", " + warehouse + ", " + qty + ", 0, 'x', NULL, NULL, NULL)");
        sql("INSERT INTO STOCK_INVENTORY_DETAIL (STOCK_INVENTORY_DETAIL_ID, STOCK_INVENTORY_ID, QTY, UNIT_PRICE, USED_AREA)"
                + " VALUES (900, 900, " + qty + ", 1, " + area + ")");
    }

    private static String[] row(String... cells) {
        return cells;
    }

    private static MockMultipartFile file(String[]... rows) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("So-du");
            Row header = sheet.createRow(0);
            for (int i = 0; i < OpeningBalanceExcelHeaders.ALL.length; i++) {
                header.createCell(i).setCellValue(OpeningBalanceExcelHeaders.ALL[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < rows[r].length; c++) {
                    row.createCell(c).setCellValue(rows[r][c]);
                }
            }
            wb.write(out);
            return new MockMultipartFile("file", "so-du.xlsx", "application/octet-stream", out.toByteArray());
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Tiêu đề file mẫu — trùng {@code OpeningBalanceExcel.HEADERS}. */
    private static final class OpeningBalanceExcelHeaders {
        static final String[] ALL = {"Mã điểm kho", "Mã nhà kho", "Mã ngăn", "Mã lô", "Mã mặt hàng", "Đơn giá",
                "Số lượng", "Tích lượng kho sử dụng (m²)"};
    }

    private void grid(long doc, int row, String key, String value) {
        em.createNativeQuery("INSERT INTO DOC_GRID_ATTR VALUES (:d, 'GOODS', :r, :k, :v)")
                .setParameter("d", doc).setParameter("r", row).setParameter("k", key).setParameter("v", value)
                .executeUpdate();
    }

    /** Tương đương H2 của nguồn 12a: m² thực tế sử dụng được − Σ USED_AREA × SL còn / SL gốc của vị trí và mọi nút con. */
    private Optional<BigDecimal> remainingLikeReceipt(Long warehouseId) {
        List<?> rows = em.createNativeQuery("""
                WITH RECURSIVE t(ID) AS (SELECT WAREHOUSE_ID FROM WAREHOUSE WHERE WAREHOUSE_ID = :w
                  UNION ALL SELECT c.WAREHOUSE_ID FROM WAREHOUSE c JOIN t ON c.PARENT_ID = t.ID)
                SELECT n.USABLE_CAPACITY_AREA - COALESCE((SELECT SUM(d.USED_AREA * COALESCE(d.QTY / NULLIF(COALESCE(
                    d.OPENING_QTY, (SELECT SUM(md.QTY) FROM STOCK_MOVEMENT_DETAIL md JOIN STOCK_MOVEMENT m
                    ON m.MOVEMENT_ID = md.MOVEMENT_ID WHERE md.STOCK_INVENTORY_DETAIL_ID = d.STOCK_INVENTORY_DETAIL_ID
                    AND m.MOVEMENT_TYPE = 'IMPORT' AND md.QTY > 0)), 0), 1))
                  FROM STOCK_INVENTORY_DETAIL d JOIN STOCK_INVENTORY i ON i.STOCK_INVENTORY_ID = d.STOCK_INVENTORY_ID
                  WHERE d.USED_AREA IS NOT NULL AND i.WAREHOUSE_ID IN (SELECT ID FROM t)), 0)
                FROM WAREHOUSE n WHERE n.WAREHOUSE_ID = :w AND n.USABLE_CAPACITY_AREA IS NOT NULL
                """).setParameter("w", warehouseId).getResultList();
        return rows.stream().findFirst().map(v -> new BigDecimal(v.toString()));
    }

    private long count(String sql) {
        return ((Number) em.createNativeQuery(sql).getSingleResult()).longValue();
    }

    private BigDecimal one(String sql) {
        return new BigDecimal(em.createNativeQuery(sql).getSingleResult().toString());
    }

    private void sql(String statement) {
        em.createNativeQuery(statement).executeUpdate();
    }
}
