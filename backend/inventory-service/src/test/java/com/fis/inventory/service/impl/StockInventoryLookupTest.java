package com.fis.inventory.service.impl;

import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.exception.BadRequestException;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.StockInventoryDto;
import com.fis.inventory.dto.StockInventorySerialDto;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.request.StockInventoryFilterRequest;
import com.fis.inventory.repository.StockInventoryLookupRepository;
import jakarta.persistence.EntityManager;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Chạy đúng native SQL production + service trên H2 chế độ Oracle (tra-cuu-hang-ton-kho.md §7–§9). */
class StockInventoryLookupTest {

    private static SessionFactory factory;
    private EntityManager em;
    private StockInventoryLookupServiceImpl service;

    @BeforeAll
    static void database() {
        Configuration config = new Configuration();
        config.setProperty("hibernate.connection.driver_class", "org.h2.Driver");
        config.setProperty("hibernate.connection.url",
                "jdbc:h2:mem:stock_inventory_lookup;MODE=Oracle;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE");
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
        sql("CREATE TABLE GOODS_CATEGORY(GOODS_CATEGORY_ID BIGINT PRIMARY KEY,CATEGORY_NAME VARCHAR(100))");
        sql("CREATE TABLE GOODS(GOODS_ID BIGINT PRIMARY KEY,GOODS_CATEGORY_ID BIGINT,GOODS_CODE VARCHAR(30),"
                + "GOODS_NAME VARCHAR(255),UOM VARCHAR(30),MANAGE_SERIAL INT)");
        sql("CREATE TABLE STOCK_INVENTORY(STOCK_INVENTORY_ID BIGINT PRIMARY KEY,GOODS_ID BIGINT,WAREHOUSE_ID BIGINT,"
                + "TOTAL_QTY DECIMAL(18,3),HOLD_QTY DECIMAL(18,3),CREATED_AT TIMESTAMP)");
        sql("CREATE TABLE STOCK_INVENTORY_DETAIL(STOCK_INVENTORY_DETAIL_ID BIGINT PRIMARY KEY,STOCK_INVENTORY_ID BIGINT,"
                + "SERIAL_NO VARCHAR(100),QTY DECIMAL(18,3),WARRANTY_START_DATE DATE,WARRANTY_END_DATE DATE,"
                + "GOODS_CONDITION VARCHAR(20))");
        sql("CREATE TABLE STOCK_MOVEMENT(MOVEMENT_ID BIGINT PRIMARY KEY,STOCK_INVENTORY_ID BIGINT,MOVEMENT_TYPE VARCHAR(20),"
                + "TOTAL_QTY DECIMAL(18,3),METHOD VARCHAR(30),MOVEMENT_STATUS VARCHAR(20))");
        sql("CREATE TABLE STOCK_MOVEMENT_DETAIL(MOVEMENT_DETAIL_ID BIGINT PRIMARY KEY,MOVEMENT_ID BIGINT,"
                + "STOCK_INVENTORY_DETAIL_ID BIGINT,QTY DECIMAL(18,3))");
        sql("CREATE TABLE AP_DOMAIN(ID BIGINT PRIMARY KEY,TYPE VARCHAR(100),CODE VARCHAR(100),NAME VARCHAR(255))");
        sql("INSERT INTO GOODS_CATEGORY VALUES(1,'Lương thực'),(2,'Vật tư, thiết bị cứu hộ, cứu nạn')");
        sql("INSERT INTO GOODS VALUES(10,1,'010101','Thóc tẻ - Hạt ngắn','Tấn',0),"
                + "(20,2,'020101','Nhà bạt cứu sinh loại 16,5 m2','1',1)");
        // 3 dòng: thóc ở Lô 1, nhà bạt ở Lô 1 (100 tồn, 30 giữ), nhà bạt ở Lô 2 thuộc điểm kho khác.
        sql("INSERT INTO STOCK_INVENTORY VALUES(1,10,5,580,0,TIMESTAMP '2026-10-01 08:00:00'),"
                + "(2,20,5,100,30,TIMESTAMP '2026-10-02 08:00:00'),(3,20,9,0,0,TIMESTAMP '2026-10-03 08:00:00')");
        sql("INSERT INTO STOCK_INVENTORY_DETAIL VALUES"
                + "(101,2,'NB-003',1,DATE '2026-01-01',DATE '2028-01-01','NORMAL'),"
                + "(102,2,'NB-001',1,DATE '2026-01-01',DATE '2028-01-01',NULL),"
                + "(103,2,'NB-002',1,NULL,NULL,'NORMAL'),"
                + "(104,2,'NB-OUT',1,NULL,NULL,'OUT_FOR_SERVICE'),"
                + "(105,2,NULL,5,NULL,NULL,'NORMAL'),"
                + "(106,2,'NB-004',1,NULL,NULL,'NORMAL')");
        // NB-001 đang giữ cho xuất bảo hành; NB-002 thuộc dòng đã duyệt; NB-004 thuộc chứng từ đã hủy.
        sql("INSERT INTO STOCK_MOVEMENT VALUES(201,2,'EXPORT',-1,'XUAT_BHANH','HOLD'),"
                + "(202,2,'EXPORT',-1,'XUAT_SCHUA','APPROVED'),(203,2,'EXPORT',-1,'XUAT_SCHUA','CANCEL'),"
                + "(204,2,'EXPORT',-1,'XUAT_LA','HOLD')");
        sql("INSERT INTO STOCK_MOVEMENT_DETAIL VALUES(301,201,102,1),(302,202,103,1),(303,203,106,1),(304,204,101,1)");
        sql("INSERT INTO AP_DOMAIN VALUES(1,'METHOD','XUAT_BHANH','Xuất bảo hành'),(2,'METHOD','XUAT_SCHUA','Xuất sửa chữa'),"
                + "(3,'UNIT','1','Bộ')");

        Map<Long, Warehouse> nodes = Map.of(
                1L, node(1, null, "BRANCH", "CC1", "Chi cục DTNN khu vực I"),
                2L, node(2, 1L, "SITE", "DK1.KV1", "Kho Đông Anh"),
                3L, node(3, 2L, "BUILDING", "I6", "Kho I6"),
                4L, node(4, 3L, "COMPARTMENT", "I6/1", "Ngăn kho I6/1"),
                5L, node(5, 4L, "LOT", "L1", "Lô số 1"),
                8L, node(8, 1L, "SITE", "DK2.KV1", "Kho Sóc Sơn"),
                9L, node(9, 8L, "LOT", "L2", "Lô số 2"),
                // Cây của 1 Bộ/Ngành: nút gốc WH_LEVEL NULL (D8 23/10) — tồn ở đây không hiện trên màn của Cục
                60L, node(60, null, null, "BQP", "Bộ Quốc phòng"),
                61L, node(61, 60L, null, "BQP-K1", "Kho Bộ Quốc phòng 1"));
        sql("INSERT INTO STOCK_INVENTORY VALUES(4,10,61,999,0,TIMESTAMP '2026-10-04 08:00:00')");
        WarehouseTreeHelper tree = mock(WarehouseTreeHelper.class);
        when(tree.allNodes()).thenReturn(nodes);
        when(tree.ancestorsOf(any())).thenReturn(nodes);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
        when(messages.getMessage(anyString(), any(Object[].class))).thenAnswer(inv -> inv.getArgument(0));
        service = new StockInventoryLookupServiceImpl(new StockInventoryLookupRepository(em), tree,
                new StockInventoryExcelHelper(messages), messages);
    }

    @Test
    void listsNewestFirstWithAvailableEqualsTotalMinusHoldAndFullWarehousePath() {
        var page = service.search(request(new StockInventoryFilterRequest(), 1, 10));
        assertThat(page.getContent()).extracting(StockInventoryDto::id).containsExactly(3L, 2L, 1L);
        StockInventoryDto tent = page.getContent().get(1);
        assertThat(tent.totalQty()).isEqualByComparingTo("100");
        assertThat(tent.holdQty()).isEqualByComparingTo("30");
        assertThat(tent.availableQty()).isEqualByComparingTo("70");
        assertThat(tent.totalQty()).isEqualByComparingTo(tent.availableQty().add(tent.holdQty()));
        assertThat(tent.branchName()).isEqualTo("Chi cục DTNN khu vực I");
        assertThat(tent.siteName()).isEqualTo("DK1.KV1 - Kho Đông Anh");
        assertThat(tent.buildingName()).isEqualTo("Kho I6");
        assertThat(tent.compartmentName()).isEqualTo("Ngăn kho I6/1");
        assertThat(tent.lotName()).isEqualTo("Lô số 1");
        assertThat(tent.manageSerial()).isTrue();
        assertThat(page.getContent().get(2).manageSerial()).isFalse();
        // ĐVT lưu mã UNIT thì hiện tên AP_DOMAIN UNIT; mã chưa khai trong danh mục thì giữ nguyên.
        assertThat(tent.uom()).isEqualTo("Bộ");
        assertThat(page.getContent().get(2).uom()).isEqualTo("Tấn");
    }

    @Test
    void pagingIsOneBasedAndRejectsInvalidSize() {
        var page = service.search(request(new StockInventoryFilterRequest(), 2, 2));
        assertThat(page.getContent()).extracting(StockInventoryDto::id).containsExactly(1L);
        assertThat(page.getPageNumber()).isEqualTo(1);
        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getTotalPages()).isEqualTo(2);
        var oversizedPage = request(new StockInventoryFilterRequest(), 1, 101);
        var zeroPage = request(new StockInventoryFilterRequest(), 0, 10);
        assertThatThrownBy(() -> service.search(oversizedPage)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.search(zeroPage)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void warehouseBranchIncludesEveryDescendantLevel() {
        StockInventoryFilterRequest filter = new StockInventoryFilterRequest();
        filter.setWarehouseId(1L);
        assertThat(service.search(request(filter, 1, 10)).getTotalElements()).isEqualTo(3);
        filter.setWarehouseId(3L);
        assertThat(ids(filter)).containsExactly(2L, 1L);
        filter.setWarehouseId(9L);
        assertThat(ids(filter)).containsExactly(3L);
        filter.setWarehouseId(999L);
        assertThat(service.search(request(filter, 1, 10)).getTotalElements()).isZero();
    }

    @Test
    void emptyGoodsSelectionMeansAllAndSelectionMatchesAnyTickedNode() {
        StockInventoryFilterRequest filter = new StockInventoryFilterRequest();
        filter.setGoodsIds(List.of());
        assertThat(service.search(request(filter, 1, 10)).getTotalElements()).isEqualTo(3);
        filter.setGoodsIds(List.of(10L));
        assertThat(ids(filter)).containsExactly(1L);
        filter.setGoodsIds(List.of(10L, 20L));
        assertThat(ids(filter)).containsExactly(3L, 2L, 1L);
    }

    @Test
    void threeFiltersIntersect() {
        StockInventoryFilterRequest filter = new StockInventoryFilterRequest();
        filter.setWarehouseId(2L);
        filter.setGoodsIds(List.of(20L));
        filter.setKeyword("bạt");
        assertThat(ids(filter)).containsExactly(2L);
        filter.setKeyword("Thóc");
        assertThat(ids(filter)).isEmpty();
    }

    @Test
    void quickSearchCoversDisplayedColumnsAndEscapesWildcards() {
        StockInventoryFilterRequest filter = new StockInventoryFilterRequest();
        filter.setKeyword("lương thực");
        assertThat(ids(filter)).containsExactly(1L);
        filter.setKeyword("Sóc Sơn");
        assertThat(ids(filter)).containsExactly(3L);
        filter.setKeyword("580");
        assertThat(ids(filter)).containsExactly(1L);
        filter.setKeyword("70");
        assertThat(ids(filter)).containsExactly(2L);
        filter.setKeyword("bộ");
        assertThat(ids(filter)).containsExactly(3L, 2L);
        filter.setKeyword("%_'");
        assertThat(ids(filter)).isEmpty();
        filter.setKeyword("x".repeat(256));
        var longKeywordRequest = request(filter, 1, 10);
        assertThatThrownBy(() -> service.search(longKeywordRequest)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void serialsListOnlyUnitsStillInWarehouseAndOnlyHoldMovementsBlockExport() {
        var page = service.serials(2L, 1, 10);
        assertThat(page.getTotalElements()).isEqualTo(4);
        assertThat(page.getContent()).extracting(StockInventorySerialDto::serialNo)
                .containsExactly("NB-001", "NB-002", "NB-003", "NB-004");
        StockInventorySerialDto held = page.getContent().get(0);
        assertThat(held.exportable()).isFalse();
        assertThat(held.holdReason()).isEqualTo("Xuất bảo hành");
        assertThat(held.warrantyStartDate()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(held.warrantyEndDate()).isEqualTo(LocalDate.of(2028, 1, 1));
        // APPROVED (đã trừ kho) và CANCEL (hủy/từ chối) không còn giữ.
        assertThat(page.getContent().get(1).exportable()).isTrue();
        assertThat(page.getContent().get(1).holdReason()).isNull();
        assertThat(page.getContent().get(3).exportable()).isTrue();
        // Hình thức chưa khai tên ở AP_DOMAIN thì lý do là mã.
        assertThat(page.getContent().get(2).holdReason()).isEqualTo("XUAT_LA");
    }

    @Test
    void serialPagingIsIndependentAndEmptyRowStillOpens() {
        var second = service.serials(2L, 2, 3);
        assertThat(second.getContent()).extracting(StockInventorySerialDto::serialNo).containsExactly("NB-004");
        assertThat(second.getPageNumber()).isEqualTo(1);
        var empty = service.serials(3L, 1, 10);
        assertThat(empty.getTotalElements()).isZero();
        assertThat(empty.getContent()).isEmpty();
        assertThatThrownBy(() -> service.serials(999L, 1, 10)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.serials(2L, 1, 0)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void exportWritesAppliedConditionsOnlyInScreenColumnOrder() throws Exception {
        StockInventoryFilterRequest filter = new StockInventoryFilterRequest();
        filter.setGoodsIds(List.of(20L));
        byte[] file = service.export(request(filter, 1, 10));
        try (XSSFWorkbook book = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            Sheet sheet = book.getSheetAt(0);
            assertThat(sheet.getLastRowNum()).isEqualTo(2);
            assertThat(sheet.getRow(0).getCell(9).getStringCellValue())
                    .isEqualTo("stockInventory.export.header.availableQty");
            assertThat(sheet.getRow(2).getCell(2).getStringCellValue()).isEqualTo("Nhà bạt cứu sinh loại 16,5 m2");
            assertThat(sheet.getRow(2).getCell(9).getNumericCellValue()).isEqualTo(70d);
            assertThat(sheet.getRow(2).getCell(11).getStringCellValue()).isEqualTo("Bộ");
        }
    }

    private List<Long> ids(StockInventoryFilterRequest filter) {
        return service.search(request(filter, 1, 10)).getContent().stream().map(StockInventoryDto::id).toList();
    }

    private static SearchRequest<StockInventoryFilterRequest> request(StockInventoryFilterRequest filter, int page, int size) {
        SearchRequest<StockInventoryFilterRequest> request = new SearchRequest<>();
        request.setFilter(filter);
        Pagination pagination = new Pagination();
        pagination.setPage(page);
        pagination.setSize(size);
        request.setPagination(pagination);
        return request;
    }

    private static Warehouse node(long id, Long parent, String level, String code, String name) {
        Warehouse warehouse = new Warehouse();
        warehouse.setId(id);
        warehouse.setParentId(parent);
        warehouse.setWhLevel(level);
        warehouse.setCode(code);
        warehouse.setName(name);
        return warehouse;
    }

    private void sql(String statement) {
        em.createNativeQuery(statement).executeUpdate();
    }
}
