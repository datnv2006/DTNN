package com.fis.inventory.specification;

import com.fis.data.repository.impl.BaseRepositoryImpl;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.repository.PreservationBookRepository;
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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Ô lọc "Số lượng" của màn Sổ theo dõi bảo quản (So-bao-quan.md dòng 22: MỘT ô chữ, "khớp chứa") chạy trên CSDL nhúng để
 * thấy câu SQL thật, không mock Criteria API.
 *
 * <p><b>Giới hạn:</b> chạy trên H2 chứ KHÔNG phải Oracle 19c. Bảng tạo tay theo cột của entity {@link PreservationBook}.
 * H2 giữ nguyên số chữ số thập phân của cột {@code DECIMAL(18,3)} khi ép sang chữ ("12.500") còn Oracle bỏ số 0 thừa
 * ("12.5") — cột QTY ở bảng test vì vậy để dạng chữ, giữ đúng cách Oracle in số lượng (Hibernate vẫn đọc ra BigDecimal).</p>
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:preservation_book_spec;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VERSION",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        // Bảng tạo tay bên dưới; Hibernate không tự sinh DDL cho cả gói entity
        "spring.jpa.hibernate.ddl-auto=none",
})
@EntityScan(basePackageClasses = PreservationBook.class)
@EnableJpaRepositories(
        basePackageClasses = PreservationBookRepository.class,
        repositoryBaseClass = BaseRepositoryImpl.class,
        includeFilters = @Filter(type = FilterType.ASSIGNABLE_TYPE, classes = PreservationBookRepository.class)
)
class PreservationBookSpecificationIT {

    /** Cấu hình rỗng riêng: @DataJpaTest mặc định kéo cả cấu hình quét thư viện (Redis, BPM...) không dựng được khi thiếu hạ tầng. */
    @SpringBootConfiguration
    static class TestApp {
    }

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PreservationBookRepository repository;

    @BeforeEach
    void createTableAndSeed() {
        jdbc.execute("DROP TABLE IF EXISTS PRESERVATION_BOOK");
        jdbc.execute("DROP SEQUENCE IF EXISTS SEQ_PRESERVATION_BOOK");
        jdbc.execute("CREATE SEQUENCE SEQ_PRESERVATION_BOOK START WITH 1 INCREMENT BY 1");
        jdbc.execute("""
                CREATE TABLE PRESERVATION_BOOK (
                    BOOK_ID BIGINT PRIMARY KEY,
                    DECISION_NO VARCHAR(50), CONTRACT_NO VARCHAR(50), BOOK_NO VARCHAR(50) NOT NULL,
                    WAREHOUSE_ID BIGINT, STOCK_INVENTORY_ID BIGINT, GOODS_ID BIGINT, GOODS_CATEGORY_ID BIGINT,
                    KEEPER_USER_ID BIGINT, KEEPER VARCHAR(150), INSPECTOR_USER_ID BIGINT, INSPECTOR VARCHAR(150),
                    QTY VARCHAR(30), UOM VARCHAR(30), IMPORT_FROM_DATE DATE, IMPORT_TO_DATE DATE,
                    QUALITY_SPEC VARCHAR(500), PRESERVATION_METHOD VARCHAR(255),
                    APPROVAL_STATUS VARCHAR(30), SIGN_SUBMIT_MODE VARCHAR(20), EXT_APPROVAL_NO VARCHAR(50),
                    EXT_APPROVAL_DATE DATE, NOTE CLOB, LOG_STATUS VARCHAR(20), CURRENT_FILE_KEY VARCHAR(500),
                    CLOSED_AT TIMESTAMP, REOPENED_AT TIMESTAMP,
                    CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP, UPDATED_BY VARCHAR(100), UPDATED_AT TIMESTAMP,
                    CONSTRAINT UK_PRESERVATION_BOOK_1 UNIQUE (BOOK_NO))
                """);
        // Số sổ ghi luôn số lượng để đọc kết quả cho dễ; "SO-NULL" là sổ lập dở chưa có số lượng.
        seed("SO-50000", "50000", "DaDuyet");
        seed("SO-1500", "1500", "DaDuyet");
        seed("SO-500.5", "500.5", "DuThao");
        seed("SO-400", "400", "DaDuyet");
        seed("SO-5", "5", "DaDuyet");
        seed("SO-12.5", "12.5", "DaDuyet");
        seed("SO-112.5", "112.5", "DuThao");
        seed("SO-125", "125", "DaDuyet");
        seed("SO-NULL", null, "DaDuyet");
    }

    private void seed(String bookNo, String qty, String approvalStatus) {
        jdbc.update("INSERT INTO PRESERVATION_BOOK (BOOK_ID, BOOK_NO, QTY, APPROVAL_STATUS, LOG_STATUS) "
                        + "VALUES (NEXT VALUE FOR SEQ_PRESERVATION_BOOK, ?, ?, ?, 'da-mo')",
                bookNo, qty, approvalStatus);
    }

    private List<String> bookNos(Specification<PreservationBook> spec) {
        return repository.findAll(spec).stream().map(PreservationBook::getBookNo).toList();
    }

    @Test
    @DisplayName("Số lượng khớp CHỨA: '500' ra 50000, 1500 và 500.5; không ra 400 và 5")
    void qtyContains_matchesDigitsAnywhereInTheQuantity() {
        assertThat(bookNos(PreservationBookSpecification.qtyContains("500")))
                .containsExactlyInAnyOrder("SO-50000", "SO-1500", "SO-500.5");
    }

    @Test
    @DisplayName("Dấu thập phân là chữ '.': '12.5' ra 12.5 và 112.5, không ra 125")
    void qtyContains_decimalPointIsLiteral() {
        assertThat(bookNos(PreservationBookSpecification.qtyContains("12.5")))
                .containsExactlyInAnyOrder("SO-12.5", "SO-112.5");
    }

    @Test
    @DisplayName("Không khớp: từ khóa không nằm trong số lượng nào thì rỗng; sổ chưa có số lượng (NULL) không bao giờ khớp")
    void qtyContains_noMatch_andNullQuantityNeverMatches() {
        assertThat(bookNos(PreservationBookSpecification.qtyContains("777"))).isEmpty();
        // Mọi số lượng có chữ số 5 (không có 400 và NULL)
        assertThat(bookNos(PreservationBookSpecification.qtyContains("5")))
                .containsExactlyInAnyOrder("SO-50000", "SO-1500", "SO-500.5", "SO-5", "SO-12.5", "SO-112.5", "SO-125");
    }

    @Test
    @DisplayName("Từ khóa null / rỗng / toàn khoảng trắng: KHÔNG lọc gì — kể cả sổ chưa có số lượng")
    void qtyContains_blankKeywordIsNoFilter() {
        for (String blank : new String[] {null, "", "   "}) {
            assertThat(bookNos(PreservationBookSpecification.qtyContains(blank)))
                    .as("từ khóa '%s'", blank)
                    .containsExactlyInAnyOrder("SO-50000", "SO-1500", "SO-500.5", "SO-400", "SO-5", "SO-12.5",
                            "SO-112.5", "SO-125", "SO-NULL");
        }
    }

    @Test
    @DisplayName("Từ khóa được cắt khoảng trắng hai đầu: ' 500 ' ra giống '500'")
    void qtyContains_trimsKeyword() {
        assertThat(bookNos(PreservationBookSpecification.qtyContains(" 500 ")))
                .containsExactlyInAnyOrder("SO-50000", "SO-1500", "SO-500.5");
    }

    @Test
    @DisplayName("Ký tự đại diện LIKE (% và _) và dấu thoát (\\) người dùng gõ là chữ thường, không phải ký tự đại diện")
    void qtyContains_treatsLikeWildcardsAsLiterals() {
        // Số lượng không bao giờ chứa % _ \ nên mọi từ khóa dưới đây phải ra rỗng; nếu coi là ký tự đại diện thì ra gần hết bảng
        for (String keyword : new String[] {"%", "_", "50%", "5_0", "5\\0"}) {
            assertThat(bookNos(PreservationBookSpecification.qtyContains(keyword)))
                    .as("từ khóa '%s'", keyword)
                    .isEmpty();
        }
    }

    @Test
    @DisplayName("Không phụ thuộc NLS của phiên Oracle: cột in dấu phẩy ('12,5') vẫn khớp từ khóa '12.5'")
    void qtyContains_independentOfDecimalCommaRendering() {
        // H2 không có NLS_NUMERIC_CHARACTERS. Mô phỏng Oracle in số thập phân bằng dấu phẩy: đổi cột QTY sang chữ và ghi sẵn "12,5",
        // khi đó CAST(QTY AS VARCHAR) trả đúng "12,5". Dùng count vì Hibernate không đọc nổi "12,5" thành BigDecimal.
        jdbc.update("UPDATE PRESERVATION_BOOK SET QTY = '12,5' WHERE BOOK_NO = 'SO-12.5'");
        jdbc.update("UPDATE PRESERVATION_BOOK SET QTY = '112,5' WHERE BOOK_NO = 'SO-112.5'");
        jdbc.update("UPDATE PRESERVATION_BOOK SET QTY = '125' WHERE BOOK_NO = 'SO-125'");

        assertThat(repository.count(PreservationBookSpecification.qtyContains("12.5"))).isEqualTo(2);
    }

    @Test
    @DisplayName("Kết hợp AND với điều kiện khác (Trạng thái duyệt): chỉ sổ thỏa cả hai; từ khóa rỗng không nuốt điều kiện kia")
    void qtyContains_combinesWithOtherFilters() {
        Specification<PreservationBook> approvedWith500 = PreservationBookSpecification.qtyContains("500")
                .and(PreservationBookSpecification.hasApprovalStatus("DaDuyet"));
        Specification<PreservationBook> draftsOnly = PreservationBookSpecification.qtyContains(null)
                .and(PreservationBookSpecification.hasApprovalStatus("DuThao"));

        assertThat(bookNos(approvedWith500)).containsExactlyInAnyOrder("SO-50000", "SO-1500");
        assertThat(bookNos(draftsOnly)).containsExactlyInAnyOrder("SO-500.5", "SO-112.5");
    }
}
