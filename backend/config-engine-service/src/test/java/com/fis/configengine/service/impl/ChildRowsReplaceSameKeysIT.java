package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocCrossRefDto;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocGridAttr;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.model.mapper.DocCrossRefMapperImpl;
import com.fis.configengine.repository.DocCrossRefRepository;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocGridAttrRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocFieldOptionService;
import com.fis.core.helper.MessageHelper;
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
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Lưu lại chính các khoá đã có (sửa biên bản rồi Lưu) phải GHI ĐÈ, không vỡ ràng buộc unique.
 *
 * <p>Lỗi gốc: {@code replaceGridAttrs} / {@code replaceLinks} xoá dòng cũ bằng {@code deleteBy…} rồi chèn lại dòng
 * cùng khoá trong MỘT giao dịch. Hibernate chạy INSERT trước DELETE lúc flush nên Oracle báo
 * {@code ORA-00001 UK_DOC_GRID_ATTR_1}. Test mock thứ tự gọi không thấy được lỗi này, vì thứ tự câu SQL chỉ lộ ra khi
 * Hibernate flush thật — nên test chạy trên CSDL nhúng với đúng ràng buộc unique của {@code schema-oracle.sql}.</p>
 *
 * <p>Test cố ý không bọc giao dịch ({@code NOT_SUPPORTED}) để giao dịch của service tự commit như lúc chạy thật;
 * dữ liệu mồi và kết quả đọc/ghi qua {@link JdbcTemplate}, không đi qua code đang kiểm.</p>
 *
 * <p><b>Giới hạn:</b> chạy trên H2 chứ không phải Oracle 19c.</p>
 *
 * @since 09/10/2026
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:child_rows_replace;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        // Bảng + UK tạo tay bên dưới theo schema-oracle.sql; Hibernate không tự sinh DDL
        "spring.jpa.hibernate.ddl-auto=none",
})
@EntityScan(basePackageClasses = DocGridAttr.class)
@EnableJpaRepositories(
        basePackageClasses = DocGridAttrRepository.class,
        repositoryBaseClass = BaseRepositoryImpl.class,
        // Chỉ dựng 2 repository cần dùng, không kéo cả gói repository của module
        includeFilters = @Filter(type = FilterType.ASSIGNABLE_TYPE,
                classes = {DocGridAttrRepository.class, DocCrossRefRepository.class})
)
@Import({DocGridAttrServiceImpl.class, DocExtraServiceImpl.class, DocCrossRefMapperImpl.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ChildRowsReplaceSameKeysIT {
    private final TestExecConfig exec = new TestExecConfig();

    /**
     * Cấu hình rỗng riêng cho test: @DataJpaTest mặc định lấy {@code ConfigEngineServiceApplication}, mà lớp đó
     * {@code @Import} các cấu hình quét thư viện (Redis, BPM, ...) nên không dựng được khi không có hạ tầng.
     */
    @SpringBootConfiguration
    static class TestApp {
    }

    private static final long DOC_ID = 1L;

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private DocGridAttrServiceImpl gridAttrService;
    @Autowired
    private DocExtraServiceImpl extraService;
    @Autowired
    private DocCrossRefRepository crossRefRepository;
    @Autowired
    private PlatformTransactionManager txManager;

    @BeforeEach
    void createTables() {
        jdbc.execute("DROP TABLE IF EXISTS DOC_GRID_ATTR");
        jdbc.execute("DROP SEQUENCE IF EXISTS SEQ_DOC_GRID_ATTR");
        jdbc.execute("CREATE SEQUENCE SEQ_DOC_GRID_ATTR START WITH 1 INCREMENT BY 1");
        jdbc.execute("""
                CREATE TABLE DOC_GRID_ATTR (
                    DOC_GRID_ATTR_ID BIGINT PRIMARY KEY,
                    DOC_HEADER_ID BIGINT NOT NULL,
                    GRID_KEY VARCHAR(60) NOT NULL,
                    ROW_NO INT NOT NULL,
                    FIELD_KEY VARCHAR(60) NOT NULL,
                    VALUE VARCHAR(2000),
                    CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP, UPDATED_BY VARCHAR(100), UPDATED_AT TIMESTAMP,
                    CONSTRAINT UK_DOC_GRID_ATTR_1 UNIQUE (DOC_HEADER_ID, GRID_KEY, ROW_NO, FIELD_KEY))
                """);

        jdbc.execute("DROP TABLE IF EXISTS DOC_CROSS_REF");
        jdbc.execute("DROP SEQUENCE IF EXISTS SEQ_DOC_CROSS_REF");
        jdbc.execute("CREATE SEQUENCE SEQ_DOC_CROSS_REF START WITH 1 INCREMENT BY 1");
        jdbc.execute("""
                CREATE TABLE DOC_CROSS_REF (
                    CROSS_REF_ID BIGINT PRIMARY KEY,
                    DOC_HEADER_ID BIGINT NOT NULL,
                    LINK_DOC_HEADER_ID BIGINT,
                    LINK_DOC_NO VARCHAR(50),
                    LINK_DOC_DATE DATE,
                    LINK_TYPE VARCHAR(30),
                    SEQ_NO INT,
                    NOTE VARCHAR(500),
                    CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP, UPDATED_BY VARCHAR(100), UPDATED_AT TIMESTAMP,
                    CONSTRAINT UK_DOC_CROSS_REF_1 UNIQUE (DOC_HEADER_ID, LINK_TYPE, SEQ_NO))
                """);
    }

    private void seedGridCell(String gridKey, int rowNo, String fieldKey, String value) {
        jdbc.update("INSERT INTO DOC_GRID_ATTR (DOC_GRID_ATTR_ID, DOC_HEADER_ID, GRID_KEY, ROW_NO, FIELD_KEY, VALUE) "
                        + "VALUES (NEXT VALUE FOR SEQ_DOC_GRID_ATTR, ?, ?, ?, ?, ?)",
                DOC_ID, gridKey, rowNo, fieldKey, value);
    }

    /** Mỗi ô lưới 1 chuỗi {@code "dòng|khoá=giá trị"}, đã sắp thứ tự — đọc thẳng bảng, không qua service. */
    private List<String> gridCells(String gridKey) {
        return jdbc.queryForList("SELECT ROW_NO || '|' || FIELD_KEY || '=' || VALUE FROM DOC_GRID_ATTR "
                + "WHERE DOC_HEADER_ID = ? AND GRID_KEY = ? ORDER BY ROW_NO, FIELD_KEY", String.class, DOC_ID, gridKey);
    }

    @Test
    @DisplayName("Lưới: lưu lại dòng cùng (dòng, khoá) thì ghi đè giá trị, không báo trùng UK_DOC_GRID_ATTR_1")
    void gridResaveSameKeysOverwrites() {
        seedGridCell("GOODS", 1, "GOODS_ID", "A");
        seedGridCell("GOODS", 1, "QTY", "5");

        gridAttrService.replaceGridAttrs(DOC_ID, Map.of("GOODS", List.of(Map.of("GOODS_ID", "A", "QTY", "7"))));

        assertThat(gridCells("GOODS")).containsExactly("1|GOODS_ID=A", "1|QTY=7");
    }

    @Test
    @DisplayName("Lưới: lưu lại với ít dòng hơn thì dòng thừa bị xoá, dòng còn lại ghi đè")
    void gridResaveWithFewerRowsDropsTheExtraRows() {
        seedGridCell("GOODS", 1, "QTY", "5");
        seedGridCell("GOODS", 2, "QTY", "6");

        gridAttrService.replaceGridAttrs(DOC_ID, Map.of("GOODS", List.of(Map.of("QTY", "9"))));

        assertThat(gridCells("GOODS")).containsExactly("1|QTY=9");
    }

    @Test
    @DisplayName("Lưới: gửi danh sách rỗng thì xoá sạch dòng của đúng lưới đó, lưới khác giữ nguyên")
    void gridEmptyListClearsOnlyThatGrid() {
        seedGridCell("GOODS", 1, "QTY", "5");
        seedGridCell("MEMBERS", 1, "MEMBER_NAME", "An");

        gridAttrService.replaceGridAttrs(DOC_ID, Map.of("GOODS", List.of()));

        assertThat(gridCells("GOODS")).isEmpty();
        assertThat(gridCells("MEMBERS")).containsExactly("1|MEMBER_NAME=An");
    }

    @Test
    @DisplayName("Liên kết chứng từ: lưu lại cùng (vai, thứ tự) thì ghi đè, không báo trùng UK_DOC_CROSS_REF_1")
    void crossRefResaveSameKeysOverwrites() {
        seedCrossRef("QD", 1, "QD-01");

        extraService.replaceLinks(DOC_ID, List.of(
                DocCrossRefDto.builder().linkType("QD").seqNo(1).linkDocNo("QD-02").build()));

        assertThat(crossRefs()).containsExactly("QD|1|QD-02");
    }

    /**
     * Chỉ phần tra cấu hình (khoá trường, loại chứng từ, trường của loại) là giả; xoá + chèn liên kết chạy trên
     * {@link DocCrossRefRepository} thật và giao dịch thật.
     */
    @Test
    @DisplayName("Trường liên kết: ghi lại cùng (vai, thứ tự) thì ghi đè, không báo trùng UK_DOC_CROSS_REF_1")
    void fieldLinkSyncSameKeysOverwrites() {
        seedCrossRef("QD", 1, "QD-01");
        DocFieldKeyRepository keyRepo = mock(DocFieldKeyRepository.class);
        when(keyRepo.findByFieldKeyIn(any())).thenReturn(
                List.of(DocFieldKey.builder().fieldKey("QD_NO").linkType("QD").build()));
        DocTypeRepository typeRepo = mock(DocTypeRepository.class);
        when(typeRepo.findByCodeIgnoreCase("PNK")).thenReturn(
                Optional.of(DocType.builder().docTypeId(7L).code("PNK").build()));
        DocTypeFieldRepository fieldRepo = mock(DocTypeFieldRepository.class);
        when(fieldRepo.findByDocTypeId(7L)).thenReturn(
                List.of(DocTypeField.builder().fieldKey("QD_NO").status(1).build()));
        DocFieldLinkSync sync = new DocFieldLinkSync(keyRepo, exec, typeRepo, fieldRepo, crossRefRepository,
                mock(DocHeaderRepository.class), mock(DocFieldOptionService.class), mock(MessageHelper.class));

        new TransactionTemplate(txManager).executeWithoutResult(
                status -> sync.syncLinks("PNK", DOC_ID, "IMPORT", Map.of("QD_NO", "QD-02")));

        assertThat(crossRefs()).containsExactly("QD|1|QD-02");
    }

    private void seedCrossRef(String linkType, int seqNo, String linkDocNo) {
        jdbc.update("INSERT INTO DOC_CROSS_REF (CROSS_REF_ID, DOC_HEADER_ID, LINK_DOC_NO, LINK_TYPE, SEQ_NO) "
                + "VALUES (NEXT VALUE FOR SEQ_DOC_CROSS_REF, ?, ?, ?, ?)", DOC_ID, linkDocNo, linkType, seqNo);
    }

    /** Mỗi liên kết 1 chuỗi {@code "vai|thứ tự|số hiệu"} — đọc thẳng bảng, không qua service. */
    private List<String> crossRefs() {
        return jdbc.queryForList("SELECT LINK_TYPE || '|' || SEQ_NO || '|' || LINK_DOC_NO FROM DOC_CROSS_REF "
                + "WHERE DOC_HEADER_ID = ? ORDER BY LINK_TYPE, SEQ_NO", String.class, DOC_ID);
    }
}
