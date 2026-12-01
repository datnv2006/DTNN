package com.fis.inventory.repository;

import com.fis.data.repository.impl.BaseRepositoryImpl;
import com.fis.inventory.entity.QualityMonthlyResult;
import com.fis.inventory.entity.QualityMonthlyResultValue;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Hai bảng của màn Import báo cáo chất lượng theo tháng chạy qua JPA thật: ánh xạ cột của entity, câu {@code @Query} và các
 * truy vấn dẫn xuất mà service dựa vào (kỳ mới nhất, năm có dữ liệu, trùng Ngăn/lô cùng kỳ, thứ tự nhập).
 *
 * <p>Bảng tạo tay theo {@code schema-oracle.sql} (D23, DB design 28/10) — không có FK giữa hai bảng nên service tự xóa giá trị
 * trước khi xóa dòng. <b>Giới hạn:</b> chạy trên H2 chứ không phải Oracle 19c ({@code VALUE} là từ khóa của H2 nên khai
 * {@code NON_KEYWORDS=VALUE}; ở Oracle cột này dùng bình thường như {@code AP_DOMAIN.VALUE}).</p>
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:quality_monthly_repo;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        // Bảng tạo tay bên dưới theo schema-oracle.sql; Hibernate không tự sinh DDL cho cả gói entity
        "spring.jpa.hibernate.ddl-auto=none",
})
@EntityScan(basePackageClasses = QualityMonthlyResult.class)
@EnableJpaRepositories(
        basePackageClasses = QualityMonthlyResultRepository.class,
        repositoryBaseClass = BaseRepositoryImpl.class,
        includeFilters = @Filter(type = FilterType.ASSIGNABLE_TYPE,
                classes = {QualityMonthlyResultRepository.class, QualityMonthlyResultValueRepository.class})
)
class QualityMonthlyResultRepositoryIT {

    /**
     * Cấu hình rỗng riêng: @DataJpaTest mặc định lấy lớp @SpringBootApplication của module, kéo theo mọi cấu hình quét
     * thư viện (Redis, BPM...) không dựng được khi không có hạ tầng.
     */
    @SpringBootConfiguration
    static class TestApp {
    }

    private static final long RICE = 11L;
    private static final long PADDY = 12L;

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private QualityMonthlyResultRepository repository;
    @Autowired
    private QualityMonthlyResultValueRepository valueRepository;

    @BeforeEach
    void createTables() {
        jdbc.execute("DROP TABLE IF EXISTS QUALITY_MONTHLY_RESULT_VALUE");
        jdbc.execute("DROP TABLE IF EXISTS QUALITY_MONTHLY_RESULT");
        jdbc.execute("DROP SEQUENCE IF EXISTS SEQ_QUALITY_MONTHLY_RESULT");
        jdbc.execute("DROP SEQUENCE IF EXISTS SEQ_QUALITY_MONTHLY_RESULT_VALUE");
        jdbc.execute("CREATE SEQUENCE SEQ_QUALITY_MONTHLY_RESULT START WITH 1 INCREMENT BY 1");
        jdbc.execute("CREATE SEQUENCE SEQ_QUALITY_MONTHLY_RESULT_VALUE START WITH 1 INCREMENT BY 1");
        jdbc.execute("""
                CREATE TABLE QUALITY_MONTHLY_RESULT (
                    RESULT_ID BIGINT PRIMARY KEY,
                    TEMPLATE_CODE VARCHAR(20) NOT NULL,
                    GOODS_ID BIGINT NOT NULL,
                    PERIOD_YEAR INT NOT NULL,
                    PERIOD_MONTH INT NOT NULL,
                    WAREHOUSE_ID BIGINT NOT NULL,
                    SEQ_NO INT,
                    CHECK_DATE DATE,
                    NOTE VARCHAR(3000),
                    CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP, UPDATED_BY VARCHAR(100), UPDATED_AT TIMESTAMP,
                    CONSTRAINT UK_QMR_1 UNIQUE (TEMPLATE_CODE, PERIOD_YEAR, PERIOD_MONTH, WAREHOUSE_ID),
                    CONSTRAINT CK_QMR_1 CHECK (PERIOD_MONTH BETWEEN 1 AND 12),
                    CONSTRAINT CK_QMR_2 CHECK (TEMPLATE_CODE IN ('GAO','THOC','MUOI')))
                """);
        jdbc.execute("""
                CREATE TABLE QUALITY_MONTHLY_RESULT_VALUE (
                    VALUE_ID BIGINT PRIMARY KEY,
                    RESULT_ID BIGINT NOT NULL,
                    COL_CODE VARCHAR(50) NOT NULL,
                    VALUE VARCHAR(300),
                    CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP, UPDATED_BY VARCHAR(100), UPDATED_AT TIMESTAMP,
                    CONSTRAINT UK_QMRV_1 UNIQUE (RESULT_ID, COL_CODE))
                """);
    }

    private QualityMonthlyResult save(String template, long goodsId, int year, int month, long warehouseId, int seq) {
        QualityMonthlyResult row = new QualityMonthlyResult();
        row.setTemplateCode(template);
        row.setGoodsId(goodsId);
        row.setPeriodYear(year);
        row.setPeriodMonth(month);
        row.setWarehouseId(warehouseId);
        row.setSeqNo(seq);
        row.setCreatedBy("hanx4");
        row.setCreatedAt(LocalDateTime.of(2026, 10, 30, 8, 15));
        return repository.saveAndFlush(row);
    }

    @Test
    @DisplayName("lưu + đọc lại đủ cột (id từ sequence, ngày kiểm tra, ghi chú, audit)")
    void roundTrip() {
        QualityMonthlyResult row = new QualityMonthlyResult();
        row.setTemplateCode("GAO");
        row.setGoodsId(RICE);
        row.setPeriodYear(2026);
        row.setPeriodMonth(10);
        row.setWarehouseId(4L);
        row.setSeqNo(1);
        row.setCheckDate(LocalDate.of(2026, 10, 7));
        row.setNote("ghi chú tiếng Việt có dấu");
        row.setCreatedBy("hanx4");
        row.setCreatedAt(LocalDateTime.of(2026, 10, 30, 8, 15));

        Long id = repository.saveAndFlush(row).getId();
        repository.findAll();
        QualityMonthlyResult loaded = repository.findById(id).orElseThrow();

        assertThat(id).isNotNull();
        assertThat(loaded.getTemplateCode()).isEqualTo("GAO");
        assertThat(loaded.getGoodsId()).isEqualTo(RICE);
        assertThat(loaded.getPeriodYear()).isEqualTo(2026);
        assertThat(loaded.getPeriodMonth()).isEqualTo(10);
        assertThat(loaded.getWarehouseId()).isEqualTo(4L);
        assertThat(loaded.getSeqNo()).isEqualTo(1);
        assertThat(loaded.getCheckDate()).isEqualTo(LocalDate.of(2026, 10, 7));
        assertThat(loaded.getNote()).isEqualTo("ghi chú tiếng Việt có dấu");
        assertThat(loaded.getCreatedBy()).isEqualTo("hanx4");
        assertThat(loaded.getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 10, 30, 8, 15));
    }

    @Test
    @DisplayName("bảng của một kỳ theo thứ tự nhập (SEQ_NO rồi id), đúng tên hàng + kỳ")
    void periodRowsInImportOrder() {
        save("GAO", RICE, 2026, 10, 7, 2);
        save("GAO", RICE, 2026, 10, 5, 1);
        save("GAO", RICE, 2026, 9, 5, 1);
        save("THOC", PADDY, 2026, 10, 5, 1);

        List<QualityMonthlyResult> rows = repository
                .findByGoodsIdAndPeriodYearAndPeriodMonthOrderBySeqNoAscIdAsc(RICE, 2026, 10);

        assertThat(rows).extracting(QualityMonthlyResult::getWarehouseId).containsExactly(5L, 7L);
    }

    @Test
    @DisplayName("năm có dữ liệu + kỳ mới nhất của tên hàng")
    void yearsAndLatestPeriod() {
        save("GAO", RICE, 2025, 12, 5, 1);
        save("GAO", RICE, 2026, 3, 5, 1);
        save("GAO", RICE, 2026, 9, 6, 1);
        save("THOC", PADDY, 2027, 1, 5, 1);

        assertThat(repository.findDistinctYears(RICE)).containsExactlyInAnyOrder(2025, 2026);
        QualityMonthlyResult latest = repository.findFirstByGoodsIdOrderByPeriodYearDescPeriodMonthDesc(RICE).orElseThrow();
        assertThat(latest.getPeriodYear()).isEqualTo(2026);
        assertThat(latest.getPeriodMonth()).isEqualTo(9);
        assertThat(repository.findFirstByGoodsIdOrderByPeriodYearDescPeriodMonthDesc(999L)).isEmpty();
        assertThat(repository.findByGoodsId(RICE)).hasSize(3);
    }

    @Test
    @DisplayName("trùng Ngăn/lô cùng kỳ BẤT KỂ mẫu — luật rộng hơn khoá UNIQUE của bảng")
    void duplicateWarehouseAcrossTemplates() {
        QualityMonthlyResult first = save("GAO", RICE, 2026, 10, 5, 1);
        save("THOC", PADDY, 2026, 10, 6, 1);
        save("GAO", RICE, 2026, 9, 7, 1);

        assertThat(repository.findWarehouseIdsByPeriod(2026, 10)).containsExactlyInAnyOrder(5L, 6L);
        assertThat(repository.existsByWarehouseIdAndPeriodYearAndPeriodMonthAndIdNot(5L, 2026, 10, first.getId() + 100))
                .isTrue();
        // Chính dòng đang sửa không tính là trùng.
        assertThat(repository.existsByWarehouseIdAndPeriodYearAndPeriodMonthAndIdNot(5L, 2026, 10, first.getId())).isFalse();
        assertThat(repository.existsByWarehouseIdAndPeriodYearAndPeriodMonthAndIdNot(7L, 2026, 10, first.getId())).isFalse();
    }

    @Test
    @DisplayName("thứ tự nhập lớn nhất của (mẫu, kỳ) để nhập tiếp; chưa có thì null")
    void maxSeqNo() {
        save("GAO", RICE, 2026, 10, 5, 1);
        save("GAO", RICE, 2026, 10, 6, 7);
        save("GAO", RICE, 2026, 9, 5, 99);
        save("THOC", PADDY, 2026, 10, 5, 50);

        assertThat(repository.findMaxSeqNo("GAO", 2026, 10)).isEqualTo(7);
        assertThat(repository.findMaxSeqNo("MUOI", 2026, 10)).isNull();
    }

    @Test
    @DisplayName("giá trị cột nhập: lưu theo lô, đọc theo nhiều dòng, xóa theo dòng cha")
    void values() {
        Long first = save("GAO", RICE, 2026, 10, 5, 1).getId();
        Long second = save("GAO", RICE, 2026, 10, 6, 2).getId();
        valueRepository.saveAll(List.of(value(first, "QTY_N2", "140"), value(first, "N2_CONC", "99.8"),
                value(second, "QTY_N2", "10")));
        valueRepository.flush();

        Map<Long, List<String>> byResult = valueRepository.findByResultIdIn(List.of(first, second)).stream()
                .collect(Collectors.groupingBy(QualityMonthlyResultValue::getResultId,
                        Collectors.mapping(QualityMonthlyResultValue::getColCode, Collectors.toList())));
        assertThat(byResult.get(first)).containsExactlyInAnyOrder("QTY_N2", "N2_CONC");
        assertThat(byResult.get(second)).containsExactly("QTY_N2");
        assertThat(valueRepository.findByResultId(first)).extracting(QualityMonthlyResultValue::getValue)
                .containsExactlyInAnyOrder("140", "99.8");

        valueRepository.deleteByResultId(first);
        valueRepository.flush();
        assertThat(valueRepository.findByResultId(first)).isEmpty();
        assertThat(valueRepository.findByResultId(second)).hasSize(1);
    }

    private static QualityMonthlyResultValue value(Long resultId, String code, String text) {
        QualityMonthlyResultValue value = new QualityMonthlyResultValue();
        value.setResultId(resultId);
        value.setColCode(code);
        value.setValue(text);
        value.setCreatedBy("hanx4");
        value.setCreatedAt(LocalDateTime.of(2026, 10, 30, 8, 15));
        return value;
    }
}
