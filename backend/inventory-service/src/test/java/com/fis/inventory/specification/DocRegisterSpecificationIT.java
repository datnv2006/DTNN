package com.fis.inventory.specification;

import com.fis.data.repository.impl.BaseRepositoryImpl;
import com.fis.inventory.entity.DocRegister;
import com.fis.inventory.repository.DocRegisterRepository;
import com.fis.inventory.repository.DocTypeRepository;
import com.fis.inventory.repository.DocumentFileRepository;
import com.fis.inventory.repository.DocumentLinkRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lọc màn "Quản lý chứng thư" chạy trên CSDL nhúng để thấy câu SQL thật (không mock Criteria API): tìm nhanh KHÔNG dấu /
 * không phân biệt hoa thường theo Loại chứng từ (qua DOC_TYPE) + Số chứng thư, các điều kiện Lọc nâng cao, khoảng Ngày cấp,
 * nút cây (AND), kiểm trùng số chứng thư bằng dạng chuẩn hóa.
 *
 * <p><b>Giới hạn:</b> chạy trên H2 chứ không phải Oracle 19c; câu native đọc bảng đồng bộ (SYNC_*, AP_DOMAIN) không
 * được chạy ở đây — chúng chỉ SELECT cột đã biết từ DDL.</p>
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:doc_register_spec;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VERSION",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        // Bảng tạo tay bên dưới theo schema-oracle.sql; Hibernate không tự sinh DDL cho cả gói entity
        "spring.jpa.hibernate.ddl-auto=none",
})
@EntityScan(basePackageClasses = DocRegister.class)
@EnableJpaRepositories(
        basePackageClasses = DocRegisterRepository.class,
        repositoryBaseClass = BaseRepositoryImpl.class,
        // Nạp cả các repository vừa được thêm hàm cho màn này: Spring Data phân tích mọi derived query (tên thuộc tính) và
        // Hibernate kiểm cú pháp mọi @Query JPQL LÚC KHỞI TẠO — sai tên thuộc tính/JPQL là test này đỏ, thay vì service không lên.
        includeFilters = @Filter(type = FilterType.ASSIGNABLE_TYPE, classes = {DocRegisterRepository.class,
                DocumentLinkRepository.class, DocumentFileRepository.class, DocTypeRepository.class,
                WarehouseRepository.class, GoodsCategoryRepository.class, GoodsRepository.class})
)
class DocRegisterSpecificationIT {

    /** Cấu hình rỗng riêng: @DataJpaTest mặc định kéo cả cấu hình quét thư viện (Redis, BPM...) không dựng được khi thiếu hạ tầng. */
    @SpringBootConfiguration
    static class TestApp {
    }

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private DocRegisterRepository repository;
    @Autowired
    private DocumentLinkRepository documentLinkRepository;

    @BeforeEach
    void createTablesAndSeed() {
        jdbc.execute("DROP TABLE IF EXISTS DOC_REGISTER");
        jdbc.execute("DROP TABLE IF EXISTS DOC_TYPE");
        jdbc.execute("DROP TABLE IF EXISTS DOCUMENT_LINK");
        jdbc.execute("DROP SEQUENCE IF EXISTS SEQ_DOC_REGISTER");
        jdbc.execute("CREATE SEQUENCE SEQ_DOC_REGISTER START WITH 1 INCREMENT BY 1");
        jdbc.execute("""
                CREATE TABLE DOC_TYPE (
                    DOC_TYPE_ID BIGINT PRIMARY KEY,
                    DOC_TYPE_CODE VARCHAR(50) NOT NULL,
                    NAME VARCHAR(255) NOT NULL,
                    SYMBOL VARCHAR(20),
                    NUMBERING_RULE VARCHAR(255),
                    STATUS INT,
                    TEMPLATE_PATH VARCHAR(500))
                """);
        jdbc.execute("""
                CREATE TABLE DOC_REGISTER (
                    DOC_REGISTER_ID BIGINT PRIMARY KEY,
                    CONTRACT_NO VARCHAR(50), CONTRACT_SIGN_DATE DATE,
                    DOC_TYPE_CODE VARCHAR(50), DOC_TYPE_NAME VARCHAR(255), DOC_NO VARCHAR(50) NOT NULL, DOC_DATE DATE NOT NULL,
                    ORG_UNIT_ID BIGINT, WAREHOUSE_ID BIGINT, WAREHOUSE_NAME VARCHAR(255), GOODS_CATEGORY_ID BIGINT,
                    GOODS_CATEGORY_NAME VARCHAR(255), GOODS_ID BIGINT, GOODS_NAME VARCHAR(500),
                    INSPECTED_QTY DECIMAL(18,3), SUPPLIER_ID BIGINT, SUPPLIER_NAME VARCHAR(500),
                    INSPECTION_ORG_ID BIGINT, INSPECTION_ORG VARCHAR(255), TEST_ORG_ID BIGINT, TEST_ORG VARCHAR(255),
                    INSPECTION_PLACE VARCHAR(600),
                    PHYS_SAMPLE_DATE DATE, PHYS_RESULT_DATE DATE, FOOD_SAFETY_SAMPLE_DATE DATE, FOOD_SAFETY_RESULT_DATE DATE,
                    REPORT_DATE DATE, BID_PACKAGE VARCHAR(180), NOTE VARCHAR(1000), DESCRIPTION VARCHAR(500),
                    STATUS INT, CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP, UPDATED_BY VARCHAR(100), UPDATED_AT TIMESTAMP)
                """);
        jdbc.execute("""
                CREATE TABLE DOCUMENT_LINK (
                    LINK_ID BIGINT PRIMARY KEY, OBJECT_TYPE VARCHAR(50), OBJECT_ID BIGINT, DOCUMENT_ID BIGINT NOT NULL,
                    LINK_ROLE VARCHAR(50), CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP)
                """);
        jdbc.update("INSERT INTO DOC_TYPE (DOC_TYPE_ID, DOC_TYPE_CODE, NAME, STATUS) VALUES (1, 'CTGD', 'Chứng thư giám định', 1)");
        jdbc.update("INSERT INTO DOC_TYPE (DOC_TYPE_ID, DOC_TYPE_CODE, NAME, STATUS) VALUES (2, 'PATTP', 'Phiếu an toàn thực phẩm', 1)");

        // 26C01GND04453-01: chứng thư giám định, Gạo (loại 5, hàng 7), HĐ HD-1, gói thầu 10, ngày cấp 10/06
        seed("26C01GND04453-01", "CTGD", "HD-1", "2026-06-10", 5L, 7L, 100L, 10L, "Vinacontrol", "Gói thầu 10", 1);
        // 26G15TND13472-01: phiếu ATTP của cùng đợt (cùng HĐ + gói thầu), ngày cấp 09/06
        seed("26G15TND13472-01", "PATTP", "HD-1", "2026-06-09", 5L, 7L, 100L, 10L, "Quatest 3", "Gói thầu 10", 1);
        // 26C01GND00460-02: chứng thư của Muối (loại 6, hàng 20), HĐ HD-2, ngày cấp 04/06, đã Hết hiệu lực
        seed("26C01GND00460-02", "CTGD", "HD-2", "2026-06-04", 6L, 20L, 101L, 11L, "Vinacontrol", "Gói thầu 11", 0);
    }

    private void seed(String docNo, String typeCode, String contractNo, String docDate, Long categoryId, Long goodsId,
            Long warehouseId, Long supplierId, String inspectionOrg, String bidPackage, int status) {
        jdbc.update("INSERT INTO DOC_REGISTER (DOC_REGISTER_ID, CONTRACT_NO, DOC_TYPE_CODE, DOC_NO, DOC_DATE, GOODS_CATEGORY_ID, "
                + "GOODS_ID, WAREHOUSE_ID, SUPPLIER_ID, INSPECTION_ORG, BID_PACKAGE, STATUS, ORG_UNIT_ID) "
                + "VALUES (NEXT VALUE FOR SEQ_DOC_REGISTER, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                contractNo, typeCode, docNo, java.sql.Date.valueOf(docDate), categoryId, goodsId, warehouseId, supplierId,
                // Chi cục: hai bản đầu thuộc Chi cục 2, bản Muối thuộc Chi cục 3 (anh Tú A7 — mỗi Chi cục chỉ thấy của mình)
                inspectionOrg, bidPackage, status, "HD-2".equals(contractNo) ? 3L : 2L);
    }

    private List<String> docNos(Specification<DocRegister> spec) {
        return repository.findAll(spec).stream().map(DocRegister::getDocNo).sorted().toList();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Ô tìm nhanh
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Tìm nhanh theo Loại chứng từ: service đã tra MÃ loại có tên khớp (danh mục dùng chung) — spec OR theo các mã đó")
    void keyword_matchesDocTypeName_accentAndCaseInsensitive() {
        assertThat(docNos(DocRegisterSpecification.hasKeyword("chung thu", List.of("CTGD"))))
                .containsExactly("26C01GND00460-02", "26C01GND04453-01");
        assertThat(docNos(DocRegisterSpecification.hasKeyword("CHỨNG THƯ GIÁM ĐỊNH", List.of("CTGD"))))
                .containsExactly("26C01GND00460-02", "26C01GND04453-01");
        assertThat(docNos(DocRegisterSpecification.hasKeyword("an toan thuc pham", List.of("PATTP"))))
                .containsExactly("26G15TND13472-01");
    }

    @Test
    @DisplayName("Tìm nhanh theo Loại chứng từ dạng CHỮ (nhập từ file, không khớp danh mục): khớp gần đúng, bỏ dấu")
    void keyword_matchesSavedDocTypeText() {
        jdbc.update("INSERT INTO DOC_REGISTER (DOC_REGISTER_ID, DOC_TYPE_NAME, DOC_NO, DOC_DATE, STATUS, ORG_UNIT_ID) "
                + "VALUES (NEXT VALUE FOR SEQ_DOC_REGISTER, 'Phiếu kiểm nghiệm lạ', 'NHAP-1', DATE '2026-06-01', 1, 2)");

        assertThat(docNos(DocRegisterSpecification.hasKeyword("kiem nghiem", List.of()))).containsExactly("NHAP-1");
    }

    @Test
    @DisplayName("Anh Tú A7: chỉ chứng thư của Chi cục người đăng nhập; Chi cục null ⇒ không bản ghi nào (không bao giờ 'không lọc')")
    void orgUnit_limitsToOwnChiCuc() {
        assertThat(docNos(DocRegisterSpecification.hasOrgUnit(2L))).containsExactly("26C01GND04453-01", "26G15TND13472-01");
        assertThat(docNos(DocRegisterSpecification.hasOrgUnit(3L))).containsExactly("26C01GND00460-02");
        assertThat(docNos(DocRegisterSpecification.hasOrgUnit(null))).isEmpty();
    }

    @Test
    @DisplayName("Tìm nhanh theo Số chứng thư / Số phiếu: gõ một phần, không phân biệt hoa thường")
    void keyword_matchesDocNo() {
        assertThat(docNos(DocRegisterSpecification.hasKeyword("13472", List.of()))).containsExactly("26G15TND13472-01");
        assertThat(docNos(DocRegisterSpecification.hasKeyword("gnd04453", List.of()))).containsExactly("26C01GND04453-01");
    }

    @Test
    @DisplayName("Tìm nhanh: ký tự đại diện LIKE (%, _) được escape — gõ '%' không khớp mọi dòng")
    void keyword_escapesLikeWildcards() {
        assertThat(docNos(DocRegisterSpecification.hasKeyword("%", List.of()))).isEmpty();
        assertThat(docNos(DocRegisterSpecification.hasKeyword("_", List.of()))).isEmpty();
        assertThat(docNos(DocRegisterSpecification.hasKeyword("không có số này", List.of()))).isEmpty();
    }

    @Test
    @DisplayName("Điều kiện rỗng không lọc gì")
    void blankConditions_areNoOps() {
        Specification<DocRegister> all = DocRegisterSpecification.hasKeyword("  ", List.of())
                .and(DocRegisterSpecification.hasWarehouse(null))
                .and(DocRegisterSpecification.hasSupplier(null))
                .and(DocRegisterSpecification.hasInspectionOrg(" "))
                .and(DocRegisterSpecification.hasGoodsCategory(null))
                .and(DocRegisterSpecification.hasGoods(null))
                .and(DocRegisterSpecification.hasContractNo(null))
                .and(DocRegisterSpecification.hasBidPackage(""))
                .and(DocRegisterSpecification.docDateFrom(null))
                .and(DocRegisterSpecification.docDateTo(null));

        assertThat(docNos(all)).hasSize(3);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Lọc nâng cao + nút cây
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Lọc nâng cao: Điểm kho, NCC, Tổ chức giám định, Số HĐ, Gói thầu")
    void advancedFilters_equality() {
        assertThat(docNos(DocRegisterSpecification.hasWarehouse(101L))).containsExactly("26C01GND00460-02");
        assertThat(docNos(DocRegisterSpecification.hasSupplier(10L)))
                .containsExactly("26C01GND04453-01", "26G15TND13472-01");
        assertThat(docNos(DocRegisterSpecification.hasInspectionOrg("Quatest 3"))).containsExactly("26G15TND13472-01");
        assertThat(docNos(DocRegisterSpecification.hasContractNo("HD-2"))).containsExactly("26C01GND00460-02");
        assertThat(docNos(DocRegisterSpecification.hasBidPackage("Gói thầu 10")))
                .containsExactly("26C01GND04453-01", "26G15TND13472-01");
    }

    @Test
    @DisplayName("Ngày cấp từ–đến: gồm cả hai đầu mút; chỉ một đầu cũng được")
    void docDateRange_isInclusive() {
        Specification<DocRegister> range = DocRegisterSpecification.docDateFrom(LocalDate.of(2026, 6, 9))
                .and(DocRegisterSpecification.docDateTo(LocalDate.of(2026, 6, 10)));
        assertThat(docNos(range)).containsExactly("26C01GND04453-01", "26G15TND13472-01");

        assertThat(docNos(DocRegisterSpecification.docDateFrom(LocalDate.of(2026, 6, 10))))
                .containsExactly("26C01GND04453-01");
        assertThat(docNos(DocRegisterSpecification.docDateTo(LocalDate.of(2026, 6, 4))))
                .containsExactly("26C01GND00460-02");
    }

    @Test
    @DisplayName("Nút cây kết hợp AND với tìm nhanh và Lọc nâng cao: loại khác nhau cho kết quả rỗng")
    void treeSelection_isAndedWithOtherFilters() {
        Specification<DocRegister> foodAndCertificate = DocRegisterSpecification.hasGoodsCategory(5L)
                .and(DocRegisterSpecification.hasGoods(7L))
                .and(DocRegisterSpecification.hasKeyword("chung thu", List.of("CTGD")));
        assertThat(docNos(foodAndCertificate)).containsExactly("26C01GND04453-01");

        // Nút cây chọn Loại 5 nhưng Lọc nâng cao chọn Loại 6 ⇒ không dòng nào thỏa cả hai
        Specification<DocRegister> conflicting = DocRegisterSpecification.hasGoodsCategory(6L)
                .and(DocRegisterSpecification.hasGoodsCategory(5L));
        assertThat(docNos(conflicting)).isEmpty();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Kiểm trùng số chứng thư + dữ liệu cho cây
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Trùng Số chứng thư: so khớp dạng chuẩn hóa, KỂ CẢ bản ghi Hết hiệu lực; sửa thì bỏ qua chính bản ghi đó")
    void duplicateCheck_normalizedAndIncludesExpired() {
        assertThat(repository.existsByDocNoNormalized("26C01GND04453-01")).isTrue();
        assertThat(repository.existsByDocNoNormalized("26C01GND00460-02")).isTrue();     // đã Hết hiệu lực vẫn tính
        assertThat(repository.existsByDocNoNormalized("26C01GND99999-01")).isFalse();

        // dữ liệu cũ lưu thừa khoảng trắng / chữ thường vẫn bị phát hiện
        jdbc.update("INSERT INTO DOC_REGISTER (DOC_REGISTER_ID, DOC_NO, DOC_DATE, STATUS) "
                + "VALUES (NEXT VALUE FOR SEQ_DOC_REGISTER, ?, DATE '2026-06-01', 1)", "  abc-1  ");
        assertThat(repository.existsByDocNoNormalized("ABC-1")).isTrue();

        Long ownId = jdbc.queryForObject("SELECT DOC_REGISTER_ID FROM DOC_REGISTER WHERE DOC_NO = '26C01GND04453-01'", Long.class);
        assertThat(repository.existsByDocNoNormalizedAndIdNot("26C01GND04453-01", ownId)).isFalse();
        assertThat(repository.existsByDocNoNormalizedAndIdNot("26G15TND13472-01", ownId)).isTrue();
    }

    @Test
    @DisplayName("Số liệu cây + Gói thầu: chỉ của MỘT Chi cục (anh Tú A7); đếm gồm cả bản ghi Hết hiệu lực; Gói thầu distinct")
    void treeCountsAndBidPackages() {
        List<Object[]> counts = repository.countGroupByCategoryAndGoods(2L);
        assertThat(counts).hasSize(1);
        long food = counts.stream().filter(r -> ((Number) r[0]).longValue() == 5L).mapToLong(r -> ((Number) r[2]).longValue()).sum();
        assertThat(food).isEqualTo(2L);
        List<Object[]> other = repository.countGroupByCategoryAndGoods(3L);
        assertThat(other).singleElement().satisfies(r -> assertThat(((Number) r[0]).longValue()).isEqualTo(6L));

        assertThat(repository.findDistinctBidPackages(2L)).containsExactly("Gói thầu 10");
        assertThat(repository.findDistinctBidPackages(3L)).containsExactly("Gói thầu 11");
    }

    @Test
    @DisplayName("Đếm tệp đính kèm theo chứng thư: chỉ tính đúng OBJECT_TYPE + LINK_ROLE, gộp cả trang bằng 1 truy vấn")
    void attachmentCountsPerRegister() {
        link(1, "DOC_REGISTER", 1L, 900L, "ATTACHMENT");
        link(2, "DOC_REGISTER", 1L, 901L, "ATTACHMENT");
        link(3, "DOC_REGISTER", 2L, 902L, "ATTACHMENT");
        link(4, "DOC_REGISTER", 2L, 903L, "OTHER_ROLE");        // vai trò khác — không tính
        link(5, "STOCK_ORDER", 1L, 904L, "ATTACHMENT");         // đối tượng khác cùng id — không tính
        link(6, "DOC_REGISTER", 3L, 905L, "ATTACHMENT");        // chứng thư không nằm trong lô tra — không trả

        List<Object[]> counts = documentLinkRepository.countByObjectIds("DOC_REGISTER", "ATTACHMENT", List.of(1L, 2L));

        assertThat(counts).hasSize(2);
        assertThat(counts).extracting(r -> ((Number) r[0]).longValue(), r -> ((Number) r[1]).longValue())
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple(1L, 2L), org.assertj.core.groups.Tuple.tuple(2L, 1L));
        assertThat(documentLinkRepository.findByDocumentIdIn(List.of(900L, 904L, 999L)))
                .extracting("objectType").containsExactlyInAnyOrder("DOC_REGISTER", "STOCK_ORDER");
    }

    private void link(long linkId, String objectType, Long objectId, Long documentId, String role) {
        jdbc.update("INSERT INTO DOCUMENT_LINK (LINK_ID, OBJECT_TYPE, OBJECT_ID, DOCUMENT_ID, LINK_ROLE) VALUES (?, ?, ?, ?, ?)",
                linkId, objectType, objectId, documentId, role);
    }
}
