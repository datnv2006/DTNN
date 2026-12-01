package com.fis.inventory.service.impl;

import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.exception.BadRequestException;
import com.fis.core.exception.NotFoundException;
import com.fis.datapermission.hibernate.DataPermissionStatementInspector;
import com.fis.datapermission.model.RuleDefinition;
import com.fis.datapermission.model.RuleNode;
import com.fis.datapermission.spi.DataPermissionResolver;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.request.StockMovementFilterRequest;
import com.fis.inventory.repository.StockMovementLookupRepository;
import jakarta.persistence.EntityManager;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Executes production native SQL and service against an isolated Oracle-mode database. */
class StockMovementLookupTest {
    private static SessionFactory factory;
    private static DataPermissionResolver resolver;
    private EntityManager em;
    private StockMovementLookupRepository repository;
    private StockMovementLookupServiceImpl service;
    private WarehouseTreeHelper tree;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void database() {
        resolver = mock(DataPermissionResolver.class);
        ObjectProvider<DataPermissionResolver> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(resolver);
        when(resolver.scopedEntities()).thenReturn(Set.of());
        Configuration config = new Configuration();
        config.setProperty("hibernate.connection.driver_class", "org.h2.Driver");
        config.setProperty("hibernate.connection.url", "jdbc:h2:mem:movement_lookup;MODE=Oracle;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE");
        config.setProperty("hibernate.connection.username", "sa");
        config.getProperties().put("hibernate.session_factory.statement_inspector", new DataPermissionStatementInspector(provider));
        factory = config.buildSessionFactory();
    }
    @AfterAll static void closeDatabase() { if (factory != null) factory.close(); }
    @AfterEach void close() { if (em != null) { em.getTransaction().rollback(); em.close(); } }

    @BeforeEach
    void seed() {
        when(resolver.scopedEntities()).thenReturn(Set.of());
        em = factory.createEntityManager(); em.getTransaction().begin();
        sql("DROP ALL OBJECTS");
        sql("CREATE TABLE GOODS_CATEGORY(GOODS_CATEGORY_ID BIGINT PRIMARY KEY,CATEGORY_NAME VARCHAR(100))");
        sql("CREATE TABLE GOODS(GOODS_ID BIGINT PRIMARY KEY,GOODS_CATEGORY_ID BIGINT,GOODS_CODE VARCHAR(30),GOODS_NAME VARCHAR(255),UOM VARCHAR(30))");
        sql("CREATE TABLE DOC_TYPE(DOC_TYPE_CODE VARCHAR(50) PRIMARY KEY,NAME VARCHAR(255),REQUIRE_APPROVAL INT DEFAULT 1,DOC_GROUP VARCHAR(30))");
        sql("CREATE TABLE DOC_HEADER(DOC_HEADER_ID BIGINT PRIMARY KEY,DOC_TYPE_CODE VARCHAR(50),DOC_NO VARCHAR(50),DIRECTION VARCHAR(20),APPROVAL_STATUS VARCHAR(30),STATUS INT,EXECUTION_STATUS VARCHAR(30),ORDER_NO VARCHAR(50),VOUCHER_NO VARCHAR(50),APPROVED_DATE DATE,CREATED_AT TIMESTAMP,CREATED_BY VARCHAR(100))");
        sql("CREATE TABLE DOC_ATTR(DOC_HEADER_ID BIGINT,FIELD_KEY VARCHAR(60),VALUE VARCHAR(2000))");
        sql("CREATE TABLE DOC_CROSS_REF(DOC_HEADER_ID BIGINT,LINK_DOC_HEADER_ID BIGINT,LINK_TYPE VARCHAR(30),SEQ_NO INT)");
        sql("CREATE TABLE STOCK_MOVEMENT(MOVEMENT_ID BIGINT PRIMARY KEY,WAREHOUSE_ID BIGINT,GOODS_ID BIGINT,MOVEMENT_TYPE VARCHAR(20),TOTAL_QTY DECIMAL(18,3),APPROVED_AT TIMESTAMP,VOUCHER_ID BIGINT,ORDER_ID BIGINT,DECISION_ID BIGINT,MOVEMENT_STATUS VARCHAR(20) DEFAULT 'APPROVED' NOT NULL,MOVEMENT_DATE DATE)");
        sql("INSERT INTO GOODS_CATEGORY VALUES(1,'Lương thực, muối'),(2,'Vật tư, thiết bị')");
        sql("CREATE TABLE AP_DOMAIN(TYPE VARCHAR(50),CODE VARCHAR(50),NAME VARCHAR(255))");
        sql("INSERT INTO AP_DOMAIN VALUES('UNIT','11','Tấn'),('UNIT','2','Cái')");
        sql("INSERT INTO GOODS VALUES(1,1,'0102','Gạo tẻ','11'),(2,2,'0201','Máy phát điện','2')");
        sql("INSERT INTO DOC_TYPE(DOC_TYPE_CODE,NAME,DOC_GROUP) VALUES('QDNH','Quyết định nhập kho','DECISION'),('LNK','Lệnh nhập kho','ORDER'),('PNK','Phiếu nhập kho','STOCK_IO'),('PXK','Phiếu xuất kho','STOCK_IO'),('BBLM','Biên bản lấy mẫu','QUALITY'),('BBBG','Biên bản bàn giao mẫu','QUALITY')");
        header(10,"QDNH","QD-ROOT","IMPORT","DaDuyet",null,null);
        header(20,"QDNH","QD-BRANCH","IMPORT","DaDuyet",null,null);
        header(30,"LNK","LNK-1","IMPORT","DaDuyet",null,null);
        header(31,"LNK","LNK-OTHER","IMPORT","DaDuyet",null,null);
        header(40,"PNK","PNK-1","IMPORT","DaDuyet","LNK-1",null);
        header(41,"PNK","PNK-OTHER","IMPORT","DaDuyet","LNK-OTHER",null);
        header(50,"BBLM","BB-1","IMPORT","DaDuyet","LNK-1","PNK-1");
        header(51,"BBLM","BB-OTHER","IMPORT","DaDuyet","LNK-OTHER","PNK-OTHER");
        header(52,"BBLM","BB-DRAFT","IMPORT","DuThao","LNK-1","PNK-1");
        header(53,"BBBG","BB-2","IMPORT","DaDuyet","LNK-1","PNK-1");
        header(60,"PXK","PXK-1","EXPORT","DaDuyet",null,null);
        header(80,"QDNH","QD-OPEN","IMPORT","DaDuyet",null,null);
        header(81,"PNK","PNK-OPEN","IMPORT","DaDuyet",null,null);
        header(82,"PNK","PNK-HIDDEN","IMPORT","DaDuyet",null,null);
        sql("UPDATE DOC_HEADER SET STATUS=0 WHERE DOC_HEADER_ID=82");
        sql("INSERT INTO DOC_ATTR VALUES(10,'EXEC_FINISHED_AT','2026-10-12T23:59:59'),(50,'DOC_DATE','2026-10-10')");
        ref(20,10,"DECISION"); ref(30,20,"DECISION"); ref(31,20,"DECISION");
        ref(40,30,"ORDER"); ref(40,20,"DECISION"); ref(41,31,"ORDER"); ref(41,20,"DECISION");
        ref(50,40,"VOUCHER"); ref(51,41,"VOUCHER"); ref(51,20,"DECISION"); ref(52,40,"VOUCHER");
        ref(53,50,"SAMPLE"); ref(60,20,"DECISION"); ref(81,80,"DECISION"); ref(82,20,"DECISION");
        movement(1,4,1,"IMPORT",580,40,30,20,"2026-10-12 23:59:59");
        movement(2,5,2,"EXPORT",-50,60,null,20,"2026-10-12 12:00:00");
        movement(3,4,1,"IMPORT",100,81,null,80,"2026-10-12 10:00:00");
        movement(4,4,1,"IMPORT",100,82,null,20,"2026-10-12 10:00:00");
        movement(5,4,1,"IMPORT",20,40,30,20,"2026-10-13 00:00:00");
        tree = mock(WarehouseTreeHelper.class);
        Map<Long, Warehouse> nodes = Map.of(1L,node(1,null,"SITE","Đông Anh"),2L,node(2,1L,"BUILDING","Nhà C1"),
                3L,node(3,2L,"COMPARTMENT","Ngăn 01"),4L,node(4,3L,"LOT","Lô 465"),5L,node(5,3L,"LOT","Lô 466"));
        when(tree.ancestorsOf(any())).thenReturn(nodes); when(tree.allNodes()).thenReturn(nodes);
        when(tree.nodesUnder(2L)).thenReturn(Set.of(2L,3L,4L,5L));
        when(tree.nodesUnder(4L)).thenReturn(Set.of(4L));
        when(tree.nodesUnder(999L)).thenReturn(Set.of());
        repository = new StockMovementLookupRepository(em);
        service = new StockMovementLookupServiceImpl(repository,tree,new StockMovementExcelHelper(),
                new StockMovementDocumentOrder(TestCatalogs.apDomain()),TestCatalogs.execConfig());
    }
    @Test void finishedDecisionThatNeedsNoApprovalStillCompletesItsChain() {
        // QĐ nhập hàng KHÔNG ký (REQUIRE_APPROVAL=0) nên ở Dự thảo; bấm Kết thúc nhập hàng thì chuỗi phải hiện.
        sql("UPDATE DOC_TYPE SET REQUIRE_APPROVAL=0 WHERE DOC_TYPE_CODE='QDNH'");
        sql("UPDATE DOC_HEADER SET APPROVAL_STATUS='DuThao', EXECUTION_STATUS='HoanThanh' WHERE DOC_HEADER_ID=80");
        assertThat(service.search(request(new StockMovementFilterRequest(),1,10)).getContent())
                .extracting(r -> r.id()).contains(3L);
        assertThat(service.documents(3L)).extracting(r -> r.id()).contains(80L);
        // Đã hủy thì không tính, dù không qua duyệt.
        sql("UPDATE DOC_HEADER SET APPROVAL_STATUS='DaHuy' WHERE DOC_HEADER_ID=80");
        assertThat(service.search(request(new StockMovementFilterRequest(),1,10)).getContent())
                .extracting(r -> r.id()).doesNotContain(3L);
    }
    @Test void movementDateIsTheBusinessDateOnTheVoucherNotTheApprovalTime() {
        // Phiếu ghi ngày nhập 10/10, duyệt 12/10: màn hiện, lọc và tìm theo 10/10.
        sql("UPDATE STOCK_MOVEMENT SET MOVEMENT_DATE=DATE '2026-10-10' WHERE MOVEMENT_ID=1");
        var filter = new StockMovementFilterRequest(); filter.setFromDate(LocalDate.of(2026,10,10)); filter.setToDate(filter.getFromDate());
        var page = service.search(request(filter,1,10));
        assertThat(page.getContent()).extracting(r -> r.id()).containsExactly(1L);
        assertThat(page.getContent().get(0).movementDate()).isEqualTo(LocalDate.of(2026,10,10));
        var byKeyword = new StockMovementFilterRequest(); byKeyword.setKeyword("10/10/2026");
        assertThat(service.search(request(byKeyword,1,10)).getContent()).extracting(r -> r.id()).containsExactly(1L);
    }
    @Test void heldOrCancelledMovementsAreNotStockHistory() {
        // MOVEMENT_STATUS (14/10): HOLD chưa trừ kho, CANCEL chứng từ đã hủy/từ chối — không phải biến động thật.
        sql("UPDATE STOCK_MOVEMENT SET MOVEMENT_STATUS='HOLD' WHERE MOVEMENT_ID=2");
        sql("UPDATE STOCK_MOVEMENT SET MOVEMENT_STATUS='CANCEL' WHERE MOVEMENT_ID=5");
        var page = service.search(request(new StockMovementFilterRequest(),1,10));
        assertThat(page.getContent()).extracting(r -> r.id()).containsExactly(1L);
    }
    @Test void onlyApprovedActiveCompletedMovementsWithUnsignedQuantityAndWarehousePath() {
        var page = service.search(request(new StockMovementFilterRequest(),1,10));
        assertThat(page.getContent()).extracting(r -> r.id()).containsExactly(5L,1L,2L);
        assertThat(page.getContent().get(2).quantity()).isEqualByComparingTo("50");
        assertThat(page.getContent().get(1).siteName()).isEqualTo("Đông Anh");
        assertThat(page.getContent().get(1).lotName()).isEqualTo("Lô 465");
    }
    @Test void dateRangeIncludesLastSecondButNotNextDayAndPagingIsOneBased() {
        var filter = new StockMovementFilterRequest(); filter.setFromDate(LocalDate.of(2026,10,12)); filter.setToDate(filter.getFromDate());
        var page = service.search(request(filter,2,1));
        assertThat(page.getContent()).extracting(r -> r.id()).containsExactly(2L);
        assertThat(page.getTotalElements()).isEqualTo(2); assertThat(page.getPageNumber()).isEqualTo(1);
    }
    @Test void treeGoodsCategoryDirectionAndQuickSearchFiltersCompose() {
        var filter = new StockMovementFilterRequest(); filter.setWarehouseId(2L); filter.setGoodsCategoryId(1L);
        filter.setGoodsId(1L); filter.setMovementType("IMPORT"); filter.setKeyword("Nhà C1");
        assertThat(service.search(request(filter,1,10)).getTotalElements()).isEqualTo(2);
        filter.setWarehouseId(999L); assertThat(service.search(request(filter,1,10)).getTotalElements()).isZero();
        filter.setWarehouseId(null); filter.setKeyword("%_'");
        assertThat(service.search(request(filter,1,10)).getTotalElements()).isZero();
    }
    @Test void dossierIncludesSourcesAndDescendantsButNotOtherVoucherOrDraftOrDirection() {
        var docs = service.documents(1L);
        assertThat(docs).extracting(r -> r.id()).containsExactly(10L,20L,30L,50L,53L,40L);
        assertThat(docs).filteredOn(r -> r.id().equals(50L)).extracting(r -> r.docDate()).containsExactly("2026-10-10");
        assertThat(docs).filteredOn(r -> r.id().equals(40L)).extracting(r -> r.docNo()).containsExactly("PNK-1");
        assertThatThrownBy(() -> service.documents(3L)).isInstanceOf(NotFoundException.class);
    }
    @Test void quickSearchIncludesDisplayedQuantityDateAndVietnameseDirection() {
        var filter = new StockMovementFilterRequest(); filter.setKeyword("12/10/2026");
        assertThat(service.search(request(filter,1,10)).getTotalElements()).isEqualTo(2);
        filter.setKeyword("580");
        assertThat(service.search(request(filter,1,10)).getContent()).extracting(r -> r.id()).containsExactly(1L);
        filter.setKeyword("Xuất");
        assertThat(service.search(request(filter,1,10)).getContent()).extracting(r -> r.id()).containsExactly(2L);
    }

    @Test void uomIsUnitCodeAndUomNameComesFromUnitDomainAndIsSearchable() {
        var rows = service.search(request(new StockMovementFilterRequest(),1,50)).getContent();
        assertThat(rows).isNotEmpty().allSatisfy(r -> {
            if (r.goodsId() == 1L) { assertThat(r.uom()).isEqualTo("11"); assertThat(r.uomName()).isEqualTo("Tấn"); }
            if (r.goodsId() == 2L) { assertThat(r.uom()).isEqualTo("2"); assertThat(r.uomName()).isEqualTo("Cái"); }
        });
        var filter = new StockMovementFilterRequest(); filter.setKeyword("Tấn");
        var found = service.search(request(filter,1,50)).getContent();
        assertThat(found).isNotEmpty().allMatch(r -> r.goodsId() == 1L);
    }

    @Test void dossierCanStabilizeOnTheLastAllowedLookup() {
        mockDossierExpansion(31);
        assertThat(service.documents(1L)).hasSize(31);
    }

    @Test void dossierThatStillExpandsAtTheDepthLimitFailsInsteadOfReturningPartialData() {
        mockDossierExpansion(32);
        assertThatThrownBy(() -> service.documents(1L))
                .isInstanceOf(BadRequestException.class).hasMessage("Bộ chứng từ có chuỗi liên kết quá sâu.");
    }

    @Test void dossierDatesPreferApprovalDateThenCreationDateAndAllowMissingDates() {
        sql("UPDATE DOC_HEADER SET APPROVED_DATE=DATE '2026-10-11' WHERE DOC_HEADER_ID=40");
        assertThat(service.documents(1L)).filteredOn(r -> r.id().equals(40L))
                .extracting(r -> r.docDate()).containsExactly("2026-10-11");
        sql("UPDATE DOC_HEADER SET APPROVED_DATE=NULL WHERE DOC_HEADER_ID=40");
        assertThat(service.documents(1L)).filteredOn(r -> r.id().equals(40L))
                .extracting(r -> r.docDate()).containsExactly("2026-10-12");
        sql("UPDATE DOC_HEADER SET CREATED_AT=NULL WHERE DOC_HEADER_ID=40");
        assertThat(service.documents(1L)).filteredOn(r -> r.id().equals(40L))
                .extracting(r -> r.docDate()).containsExactly((String) null);
    }

    private void mockDossierExpansion(int distinctDocuments) {
        var source = spy(repository);
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        doAnswer(invocation -> {
            long id = 100L + Math.min(calls.getAndIncrement(), distinctDocuments - 1);
            return List.<Object[]>of(new Object[] {id, "BBLM", "Biên bản", "BB-" + id, "2026-10-12", null, null, "tester"});
        }).when(source).documents(anySet(), anySet(), anyLong(), anyString(), anyString(), anyString(), anyLong(), org.mockito.ArgumentMatchers.anyCollection());
        service = new StockMovementLookupServiceImpl(source, tree, new StockMovementExcelHelper(),
                new StockMovementDocumentOrder(TestCatalogs.apDomain()), TestCatalogs.execConfig());
    }
    @Test void selectedMovementMustStillMatchTheAppliedFilterAndDataScope() {
        var filter = new StockMovementFilterRequest(); filter.setMovementId(1L);
        assertThat(service.search(request(filter,1,1)).getContent()).extracting(r -> r.id()).containsExactly(1L);
        filter.setGoodsId(2L);
        assertThat(service.search(request(filter,1,1)).getTotalElements()).isZero();
        filter.setGoodsId(null);
        when(resolver.scopedEntities()).thenReturn(Set.of("STOCK_MOVEMENT"));
        when(resolver.resolveForCurrentUser("STOCK_MOVEMENT")).thenReturn(List.of(RuleDefinition.builder().combinator("and")
                .rules(List.of(RuleNode.builder().field("WAREHOUSE_ID").operator("=").value(5).build())).build()));
        assertThat(service.search(request(filter,1,1)).getTotalElements()).isZero();
    }
    @Test void dataScopeAlsoRestrictsCountDossierIdAndExcel() throws Exception {
        when(resolver.scopedEntities()).thenReturn(Set.of("STOCK_MOVEMENT"));
        when(resolver.resolveForCurrentUser("STOCK_MOVEMENT")).thenReturn(List.of(RuleDefinition.builder().combinator("and")
                .rules(List.of(RuleNode.builder().field("WAREHOUSE_ID").operator("=").value(4).build())).build()));
        assertThat(service.search(request(new StockMovementFilterRequest(),1,10)).getTotalElements()).isEqualTo(2);
        assertThatThrownBy(() -> service.documents(2L)).isInstanceOf(NotFoundException.class);
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(service.export(request(new StockMovementFilterRequest(),1,1))))) {
            assertThat(book.getSheetAt(0).getLastRowNum()).isEqualTo(2);
            assertThat(book.getSheetAt(0).getRow(1).getCell(7).getCellType()).isEqualTo(org.apache.poi.ss.usermodel.CellType.NUMERIC);
        }
    }
    @Test void exportUsesAllFilteredRowsAndDocumentsExportRealNumbers() throws Exception {
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(service.export(request(new StockMovementFilterRequest(),1,1))))) {
            assertThat(book.getSheetAt(0).getLastRowNum()).isEqualTo(3);
        }
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(service.exportDocuments(1L)))) {
            assertThat(book.getSheetAt(0).getLastRowNum()).isEqualTo(6);
            assertThat(book.getSheetAt(0).getRow(1).getCell(2).getStringCellValue()).isEqualTo("QD-ROOT");
            assertThat(book.getSheetAt(0).getRow(1).getCell(3).getStringCellValue()).isEqualTo("12/10/2026");
            assertThat(book.getSheetAt(0).getRow(6).getCell(2).getStringCellValue()).isEqualTo("PNK-1");
        }
    }
    @Test void rejectsInvalidDatesDirectionAndPagination() {
        var filter = new StockMovementFilterRequest(); filter.setFromDate(LocalDate.of(2026,10,13)); filter.setToDate(LocalDate.of(2026,10,12));
        var invalidInput1 = request(filter,1,10);
        assertThatThrownBy(() -> service.search(invalidInput1)).isInstanceOf(BadRequestException.class);
        filter.setFromDate(null); filter.setMovementType("DROP");
        var invalidInput2 = request(filter,1,10);
        assertThatThrownBy(() -> service.search(invalidInput2)).isInstanceOf(BadRequestException.class);
        var invalidInput3 = request(new StockMovementFilterRequest(),0,10);
        assertThatThrownBy(() -> service.search(invalidInput3)).isInstanceOf(BadRequestException.class);
    }
    @Test void largeExportsResolveWarehouseNamesInOracleSizedBatches() throws Exception {
        sql("INSERT INTO STOCK_MOVEMENT(MOVEMENT_ID,WAREHOUSE_ID,GOODS_ID,MOVEMENT_TYPE,TOTAL_QTY,APPROVED_AT,VOUCHER_ID,ORDER_ID,DECISION_ID) SELECT X+100,X+1000,1,'IMPORT',1,TIMESTAMP '2026-10-12 12:00:00',40,30,20 FROM SYSTEM_RANGE(1,1001)");
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(service.export(request(new StockMovementFilterRequest(),1,10))))) {
            assertThat(book.getSheetAt(0).getLastRowNum()).isEqualTo(1004);
        }
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<Long>> batches = ArgumentCaptor.forClass(Collection.class);
        verify(tree,times(2)).ancestorsOf(batches.capture());
        assertThat(batches.getAllValues()).allSatisfy(batch -> {
            assertThat(batch).hasSizeLessThanOrEqualTo(900);
            assertThat(batch).doesNotHaveDuplicates();
        });
    }
    private void sql(String query) { em.createNativeQuery(query).executeUpdate(); }
    private void header(long id,String type,String no,String dir,String status,String order,String voucher) {
        em.createNativeQuery("INSERT INTO DOC_HEADER(DOC_HEADER_ID,DOC_TYPE_CODE,DOC_NO,DIRECTION,APPROVAL_STATUS,STATUS,ORDER_NO,VOUCHER_NO,APPROVED_DATE,CREATED_AT,CREATED_BY) VALUES(:id,:type,:no,:dir,:status,1,:ord,:voucher,DATE '2026-10-12',TIMESTAMP '2026-10-12 10:00:00','tester')")
                .setParameter("id",id).setParameter("type",type).setParameter("no",no).setParameter("dir",dir).setParameter("status",status)
                .setParameter("ord",order).setParameter("voucher",voucher).executeUpdate();
    }
    private void ref(long from,long to,String type) {
        em.createNativeQuery("INSERT INTO DOC_CROSS_REF VALUES(:f,:t,:type,1)").setParameter("f",from).setParameter("t",to).setParameter("type",type).executeUpdate();
    }
    private void movement(long id,long wh,long goods,String type,int qty,long voucher,Integer order,Integer decision,String at) {
        em.createNativeQuery("INSERT INTO STOCK_MOVEMENT(MOVEMENT_ID,WAREHOUSE_ID,GOODS_ID,MOVEMENT_TYPE,TOTAL_QTY,APPROVED_AT,VOUCHER_ID,ORDER_ID,DECISION_ID) VALUES(:id,:wh,:g,:type,:qty,:at,:v,:o,:d)")
                .setParameter("id",id).setParameter("wh",wh).setParameter("g",goods).setParameter("type",type).setParameter("qty",qty)
                .setParameter("at",java.sql.Timestamp.valueOf(at)).setParameter("v",voucher).setParameter("o",order).setParameter("d",decision).executeUpdate();
    }
    private Warehouse node(long id,Long parent,String level,String name) {
        Warehouse node = new Warehouse(); node.setId(id); node.setParentId(parent); node.setWhLevel(level); node.setName(name); return node;
    }
    private SearchRequest<StockMovementFilterRequest> request(StockMovementFilterRequest filter,int page,int size) {
        var request = new SearchRequest<StockMovementFilterRequest>(); request.setFilter(filter);
        var paging = new Pagination(); paging.setPage(page); paging.setSize(size); request.setPagination(paging); return request;
    }
}
