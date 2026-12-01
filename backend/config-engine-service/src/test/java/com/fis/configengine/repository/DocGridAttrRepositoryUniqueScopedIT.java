package com.fis.configengine.repository;

import com.fis.configengine.entity.DocGridAttr;
import com.fis.data.repository.impl.BaseRepositoryImpl;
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
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Câu JPQL {@code DocGridAttrRepository#existsValueInScope} (luật {@code UNIQUE_SCOPED}, vd lệnh nhập kho: cùng
 * hợp đồng + cùng hàng) chạy thật trên CSDL nhúng — JPQL sai chỉ lộ ra lúc Spring Data dựng repository.
 *
 * <p><b>Giới hạn:</b> chạy trên H2 chứ không phải Oracle 19c; bảng chỉ có các cột câu truy vấn dùng.</p>
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:unique_scoped;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=none",
})
@EntityScan(basePackageClasses = DocGridAttr.class)
@EnableJpaRepositories(
        basePackageClasses = DocGridAttrRepository.class,
        repositoryBaseClass = BaseRepositoryImpl.class,
        includeFilters = @Filter(type = FilterType.ASSIGNABLE_TYPE, classes = DocGridAttrRepository.class)
)
class DocGridAttrRepositoryUniqueScopedIT {

    /** Cấu hình rỗng riêng cho test, xem {@code ChildRowsReplaceSameKeysIT}. */
    @SpringBootConfiguration
    static class TestApp {
    }

    private static final List<String> EXCLUDED = List.of("DaHuy", "TuChoi");

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private DocGridAttrRepository repository;

    @BeforeEach
    void seed() {
        jdbc.execute("DROP TABLE IF EXISTS DOC_GRID_ATTR");
        jdbc.execute("DROP TABLE IF EXISTS DOC_ATTR");
        jdbc.execute("DROP TABLE IF EXISTS DOC_HEADER");
        jdbc.execute("CREATE TABLE DOC_HEADER (DOC_HEADER_ID BIGINT PRIMARY KEY, DIRECTION VARCHAR(20), "
                + "DOC_TYPE_CODE VARCHAR(30), APPROVAL_STATUS VARCHAR(30), STATUS INT)");
        jdbc.execute("CREATE TABLE DOC_ATTR (DOC_ATTR_ID BIGINT PRIMARY KEY, DOC_HEADER_ID BIGINT NOT NULL, "
                + "FIELD_KEY VARCHAR(60) NOT NULL, VALUE VARCHAR(2000))");
        jdbc.execute("CREATE TABLE DOC_GRID_ATTR (DOC_GRID_ATTR_ID BIGINT PRIMARY KEY, DOC_HEADER_ID BIGINT NOT NULL, "
                + "GRID_KEY VARCHAR(60) NOT NULL, ROW_NO INT NOT NULL, FIELD_KEY VARCHAR(60) NOT NULL, VALUE VARCHAR(2000))");

        doc(1, "IMPORT", "LNK", "DaDuyet", 1, "C1", " 1 ");   // đang hiệu lực, hàng có khoảng trắng thừa
        doc(2, "IMPORT", "LNK", "TuChoi", 1, "C1", "2");      // bị từ chối ⇒ được lập lại
        doc(3, "IMPORT", "LNK", "DaHuy", 1, "C1", "3");       // đã hủy
        doc(4, "IMPORT", "LNK", "DuThao", 0, "C1", "4");      // xoá mềm
        doc(5, "IMPORT", "LNK", "DuThao", 1, "C2", "5");      // hợp đồng khác
        doc(6, "EXPORT", "LNK", "DuThao", 1, "C1", "6");      // chiều khác
        doc(7, "IMPORT", "PNK", "DuThao", 1, "C1", "7");      // loại chứng từ khác
        doc(8, "IMPORT", "LNK", null, 1, "C1", "8");          // chưa có trạng thái duyệt vẫn tính
    }

    private void doc(long id, String direction, String type, String approval, int status, String contract, String goods) {
        jdbc.update("INSERT INTO DOC_HEADER VALUES (?,?,?,?,?)", id, direction, type, approval, status);
        jdbc.update("INSERT INTO DOC_ATTR VALUES (?,?,?,?)", id, id, "CONTRACT_NO", contract);
        jdbc.update("INSERT INTO DOC_GRID_ATTR VALUES (?,?,?,?,?,?)", id, id, "GOODS", 1, "GOODS_ID", goods);
    }

    private boolean exists(String goods, String contract) {
        return repository.existsValueInScope("GOODS", "GOODS_ID", goods, "CONTRACT_NO", contract,
                "LNK", "IMPORT", EXCLUDED);
    }

    @Test
    @DisplayName("cùng hợp đồng + cùng hàng với lệnh đang hiệu lực ⇒ trùng (bỏ qua khoảng trắng thừa ở dữ liệu cũ)")
    void sameContractAndGoodsIsDuplicate() {
        assertThat(exists("1", "C1")).isTrue();
        assertThat(exists("8", "C1")).isTrue();
    }

    @Test
    @DisplayName("cùng hàng nhưng khác hợp đồng, hoặc cùng hợp đồng khác hàng ⇒ không trùng")
    void differentScopeOrGoodsIsNotDuplicate() {
        assertThat(exists("1", "C2")).isFalse();
        assertThat(exists("9", "C1")).isFalse();
        assertThat(exists("5", "C1")).isFalse();
    }

    @Test
    @DisplayName("lệnh Từ chối, Đã hủy, đã xoá mềm không tính là trùng")
    void rejectedCancelledAndDeletedDoNotCount() {
        assertThat(exists("2", "C1")).isFalse();
        assertThat(exists("3", "C1")).isFalse();
        assertThat(exists("4", "C1")).isFalse();
    }

    @Test
    @DisplayName("khác chiều hoặc khác loại chứng từ không tính là trùng")
    void otherDirectionOrDocTypeDoesNotCount() {
        assertThat(exists("6", "C1")).isFalse();
        assertThat(exists("7", "C1")).isFalse();
    }
    @Test
    @DisplayName("SUM_SCOPED: SL các lệnh khác cùng hợp đồng + cùng hàng (trừ Đã hủy, xoá mềm, chính nó)")
    void valuesInScopeForSumScoped() {
        jdbc.update("INSERT INTO DOC_GRID_ATTR VALUES (?,?,?,?,?,?)", 101, 1, "GOODS", 1, "DOC_QTY", "10");
        jdbc.update("INSERT INTO DOC_GRID_ATTR VALUES (?,?,?,?,?,?)", 102, 2, "GOODS", 1, "DOC_QTY", "3");
        jdbc.update("INSERT INTO DOC_GRID_ATTR VALUES (?,?,?,?,?,?)", 103, 3, "GOODS", 1, "DOC_QTY", "99");
        jdbc.update("UPDATE DOC_GRID_ATTR SET VALUE = '1' WHERE DOC_HEADER_ID IN (2, 3) AND FIELD_KEY = 'GOODS_ID'");
        jdbc.update("INSERT INTO DOC_GRID_ATTR VALUES (?,?,?,?,?,?)", 104, 1, "GOODS", 2, "DOC_QTY", "7");
        jdbc.update("INSERT INTO DOC_GRID_ATTR VALUES (?,?,?,?,?,?)", 105, 1, "GOODS", 2, "GOODS_ID", "9");

        assertThat(repository.valuesInScope(new DocGridValuesScopeQuery("GOODS", "DOC_QTY", "GOODS_ID", "1",
                new DocScopeFilter("CONTRACT_NO", "C1", "LNK", "IMPORT", List.of("DaHuy"), null))))
                .containsExactlyInAnyOrder("10", "3");
        assertThat(repository.valuesInScope(new DocGridValuesScopeQuery("GOODS", "DOC_QTY", "GOODS_ID", "1",
                new DocScopeFilter("CONTRACT_NO", "C1", "LNK", "IMPORT", List.of("DaHuy"), 1L))))
                .containsExactly("3");
    }
}
