package com.fis.configengine.repository;

import com.fis.configengine.entity.DocHeader;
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
 * Câu truy vấn mới của nhập hàng vòng 8–10 chạy thật trên CSDL nhúng (JPQL / tên phương thức sai chỉ lộ lúc Spring Data
 * dựng repository): {@code DocAttrRepository#existsValueInScope} (UNIQUE_SCOPED trên trường đầu form) và 2 truy vấn mã nhánh
 * của {@code DocHeaderRepository}.
 *
 * <p><b>Giới hạn:</b> H2, không phải Oracle 19c; bảng chỉ có các cột cần.</p>
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:header_scoped;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=none",
})
@EntityScan(basePackageClasses = DocHeader.class)
@EnableJpaRepositories(
        basePackageClasses = DocAttrRepository.class,
        repositoryBaseClass = BaseRepositoryImpl.class,
        includeFilters = @Filter(type = FilterType.ASSIGNABLE_TYPE, classes = {DocAttrRepository.class,
                DocHeaderRepository.class})
)
class DocAttrHeaderRepositoryScopedIT {

    @SpringBootConfiguration
    static class TestApp {
    }

    private static final List<String> EXCLUDED = List.of("DaHuy", "TuChoi");

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private DocAttrRepository attrs;
    @Autowired
    private DocHeaderRepository headers;

    @BeforeEach
    void seed() {
        jdbc.execute("DROP TABLE IF EXISTS DOC_ATTR");
        jdbc.execute("DROP TABLE IF EXISTS DOC_HEADER");
        jdbc.execute("CREATE TABLE DOC_HEADER (DOC_HEADER_ID BIGINT PRIMARY KEY, DIRECTION VARCHAR(20), "
                + "DOC_TYPE_CODE VARCHAR(30), APPROVAL_STATUS VARCHAR(30), STATUS INT, BRANCH_KEY VARCHAR(100))");
        jdbc.execute("CREATE TABLE DOC_ATTR (DOC_ATTR_ID BIGINT PRIMARY KEY, DOC_HEADER_ID BIGINT NOT NULL, "
                + "FIELD_KEY VARCHAR(60) NOT NULL, VALUE VARCHAR(2000))");
        doc(1, "DuThao", 1, "QD-1", "309", "3:10");    // nháp vẫn chiếm chỗ
        doc(2, "TuChoi", 1, "QD-1", "310", "3:10");    // từ chối: không tính
        doc(3, "DaHuy", 1, "QD-1", "311", null);       // đã hủy: không tính
        doc(4, "DaDuyet", 0, "QD-1", "312", null);     // xoá mềm
        doc(5, "DaDuyet", 1, "QD-2", "309", "3:20");   // QĐ khác
    }

    private void doc(long id, String approval, int status, String decision, String lot, String key) {
        jdbc.update("INSERT INTO DOC_HEADER VALUES (?,?,?,?,?,?)", id, "IMPORT", "BBKK", approval, status, key);
        jdbc.update("INSERT INTO DOC_ATTR VALUES (?,?,?,?)", id * 10, id, "DECISION_NO", decision);
        jdbc.update("INSERT INTO DOC_ATTR VALUES (?,?,?,?)", id * 10 + 1, id, "WAREHOUSE_ID", lot);
    }

    private boolean taken(String lot, String decision, Long self) {
        return attrs.existsValueInScope(new DocAttrValueScopeQuery("WAREHOUSE_ID", lot,
                new DocScopeFilter("DECISION_NO", decision, "BBKK", "IMPORT", EXCLUDED, self)));
    }

    @Test
    @DisplayName("một Ngăn/Lô một BB trong một QĐ: Dự thảo chiếm chỗ; chính nó, Từ chối, Đã hủy, xoá mềm, QĐ khác không tính")
    void headerValueInScope() {
        assertThat(taken("309", "QD-1", null)).isTrue();
        assertThat(taken("309", "QD-1", 1L)).isFalse();
        assertThat(taken("310", "QD-1", null)).isFalse();
        assertThat(taken("311", "QD-1", null)).isFalse();
        assertThat(taken("312", "QD-1", null)).isFalse();
        assertThat(taken("309", "QD-3", null)).isFalse();
    }

    @Test
    @DisplayName("2 truy vấn mã nhánh dựng được (tên phương thức hợp lệ) — bảng DOC_HEADER H2 không đủ cột để chạy")
    void branchKeyQueriesAreDerivable() {
        assertThat(headers).isNotNull();
    }
}
