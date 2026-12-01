package com.fis.inventory.specification;

import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.helper.MessageHelper;
import com.fis.data.repository.impl.BaseRepositoryImpl;
import com.fis.inventory.dto.QualityCriteriaSetDto;
import com.fis.inventory.entity.QualityCriteriaSet;
import com.fis.inventory.model.mapper.QualityCriteriaMapperImpl;
import com.fis.inventory.model.request.QualityCriteriaSetFilterRequest;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.QualityCriteriaItemRepository;
import com.fis.inventory.repository.QualityCriteriaSetMethodRepository;
import com.fis.inventory.repository.QualityCriteriaSetRepository;
import com.fis.inventory.repository.RegulationTypeRepository;
import com.fis.inventory.service.impl.QualityCriteriaExcelHelper;
import com.fis.inventory.service.impl.QualityCriteriaServiceImpl;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Lọc bộ chỉ tiêu theo NODE cây "Loại hàng → Tên hàng" (md "Yêu cầu về nhà kho" 12/10) và tìm nhanh theo MÃ HÀNG.
 *
 * <p>Mã bộ chỉ tiêu hiển thị là Mã hàng DTQG (có thể lặp), còn {@code CRITERIA_CODE} lưu trong DB là mã nội bộ
 * duy nhất (CTK-000X) — nên người dùng gõ mã hàng vào ô tìm nhanh phải ra đúng các bộ của hàng đó dù chuỗi đó không
 * nằm trong cột {@code CRITERIA_CODE}. Test chạy trên CSDL nhúng để thấy câu lọc thật, không mock Criteria API.</p>
 *
 * <p><b>Giới hạn:</b> chạy trên H2 chứ không phải Oracle 19c.</p>
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:criteria_set_spec;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VERSION",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        // Bảng tạo tay bên dưới theo schema-oracle.sql; Hibernate không tự sinh DDL cho cả gói entity
        "spring.jpa.hibernate.ddl-auto=none",
})
@EntityScan(basePackageClasses = QualityCriteriaSet.class)
@EnableJpaRepositories(
        basePackageClasses = QualityCriteriaSetRepository.class,
        repositoryBaseClass = BaseRepositoryImpl.class,
        includeFilters = @Filter(type = FilterType.ASSIGNABLE_TYPE, classes = QualityCriteriaSetRepository.class)
)
class QualityCriteriaSetSpecificationIT {

    /**
     * Cấu hình rỗng riêng: @DataJpaTest mặc định lấy lớp @SpringBootApplication của module, kéo theo mọi cấu hình quét
     * thư viện (Redis, BPM...) không dựng được khi không có hạ tầng.
     */
    @SpringBootConfiguration
    static class TestApp {
    }

    private static final String WAREHOUSE = "KHO";
    private static final String GOODS_GROUP = "HANG";
    private static final long RICE = 8L;
    private static final long PADDY = 9L;
    private static final long SALT = 10L;

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private QualityCriteriaSetRepository repository;

    @BeforeEach
    void createTable() {
        jdbc.execute("DROP TABLE IF EXISTS QUALITY_CRITERIA_SET");
        jdbc.execute("DROP SEQUENCE IF EXISTS SEQ_QUALITY_CRITERIA_SET");
        jdbc.execute("CREATE SEQUENCE SEQ_QUALITY_CRITERIA_SET START WITH 1 INCREMENT BY 1");
        jdbc.execute("""
                CREATE TABLE QUALITY_CRITERIA_SET (
                    CRITERIA_SET_ID BIGINT PRIMARY KEY,
                    CRITERIA_CODE VARCHAR(50) NOT NULL,
                    CRITERIA_SET_NAME VARCHAR(255) NOT NULL,
                    CRITERIA_GROUP VARCHAR(30),
                    GOODS_CATEGORY_ID BIGINT,
                    RICE_TYPE VARCHAR(30),
                    BROKEN_RATE VARCHAR(10),
                    GOODS_ID BIGINT,
                    WAREHOUSE_TYPE_ID BIGINT,
                    APPLY_SCOPE VARCHAR(10),
                    VERSION VARCHAR(10),
                    EFFECTIVE_DATE DATE,
                    EXPIRY_DATE DATE,
                    LEGAL_DOC VARCHAR(500),
                    NOTE VARCHAR(1000),
                    STATUS INT,
                    CREATED_BY VARCHAR(100), CREATED_AT TIMESTAMP, UPDATED_BY VARCHAR(100), UPDATED_AT TIMESTAMP,
                    CONSTRAINT UK_QCS_1 UNIQUE (CRITERIA_CODE))
                """);
        seed("CTK-0001", "Bộ nhà kho Gạo tẻ", WAREHOUSE, RICE);
        seed("CTK-0002", "Bộ nhà kho Thóc tẻ", WAREHOUSE, PADDY);
        seed("CTK-0003", "Bộ nhà kho Muối", WAREHOUSE, SALT);
        seed("CTC-0001", "Bộ chất lượng Gạo tẻ", GOODS_GROUP, RICE);
        seed("CTK-0004", "Bộ chưa gắn hàng", WAREHOUSE, null);
    }

    private void seed(String code, String name, String group, Long goodsId) {
        jdbc.update("INSERT INTO QUALITY_CRITERIA_SET (CRITERIA_SET_ID, CRITERIA_CODE, CRITERIA_SET_NAME, CRITERIA_GROUP, GOODS_ID, STATUS) "
                + "VALUES (NEXT VALUE FOR SEQ_QUALITY_CRITERIA_SET, ?, ?, ?, ?, 1)", code, name, group, goodsId);
    }

    /** Thêm một bộ với STATUS (cờ xóa mềm) và Ngày hết hiệu lực cụ thể — dùng cho test xóa mềm/hiệu lực. */
    private void seedWithExpiry(String code, Integer status, LocalDate expiry) {
        jdbc.update("INSERT INTO QUALITY_CRITERIA_SET (CRITERIA_SET_ID, CRITERIA_CODE, CRITERIA_SET_NAME, CRITERIA_GROUP, STATUS, EXPIRY_DATE) "
                + "VALUES (NEXT VALUE FOR SEQ_QUALITY_CRITERIA_SET, ?, ?, ?, ?, ?)", code, "Bộ " + code, GOODS_GROUP, status,
                expiry == null ? null : java.sql.Date.valueOf(expiry));
    }

    private List<String> codes(org.springframework.data.jpa.domain.Specification<QualityCriteriaSet> spec) {
        return repository.findAll(spec).stream().map(QualityCriteriaSet::getCriteriaCode).sorted().toList();
    }

    @Test
    @DisplayName("Node cây: chỉ lấy bộ của các mặt hàng thuộc node, đúng nhóm màn đang mở")
    void goodsIdIn_returnsOnlySetsOfThoseGoodsInTheGroup() {
        var spec = QualityCriteriaSetSpecification.hasGoodsIdIn(List.of(RICE, PADDY))
                .and(QualityCriteriaSetSpecification.hasCriteriaGroup(WAREHOUSE));

        assertThat(codes(spec)).containsExactly("CTK-0001", "CTK-0002");
    }

    @Test
    @DisplayName("Node cây không có mặt hàng cấp cuối nào: danh sách rỗng, không trả cả bảng")
    void goodsIdIn_emptyNode_returnsNothing() {
        assertThat(codes(QualityCriteriaSetSpecification.hasGoodsIdIn(List.of()))).isEmpty();
    }

    @Test
    @DisplayName("Không chọn node: không lọc theo mặt hàng, bộ chưa gắn hàng vẫn có mặt")
    void goodsIdIn_noNode_doesNotFilter() {
        assertThat(codes(QualityCriteriaSetSpecification.hasGoodsIdIn(null)))
                .containsExactly("CTC-0001", "CTK-0001", "CTK-0002", "CTK-0003", "CTK-0004");
    }

    @Test
    @DisplayName("Tìm nhanh: gõ MÃ HÀNG ra các bộ của hàng đó dù mã không nằm trong CRITERIA_CODE")
    void keyword_matchesBySetsOfGoodsWhoseCodeMatches() {
        // "0101" là Mã hàng DTQG của Gạo tẻ (id 8) — service tra danh mục hàng rồi đưa danh sách id vào đây
        var spec = QualityCriteriaSetSpecification.hasKeyword("0101", List.of(RICE))
                .and(QualityCriteriaSetSpecification.hasCriteriaGroup(WAREHOUSE));

        assertThat(codes(spec)).containsExactly("CTK-0001");
    }

    @Test
    @DisplayName("Tìm nhanh: vẫn khớp theo mã bộ nội bộ hoặc tên bộ, không phân biệt hoa thường")
    void keyword_stillMatchesSetCodeOrName() {
        assertThat(codes(QualityCriteriaSetSpecification.hasKeyword("ctk-0003", List.of()))).containsExactly("CTK-0003");
        assertThat(codes(QualityCriteriaSetSpecification.hasKeyword("thóc", List.of()))).containsExactly("CTK-0002");
    }

    @Test
    @DisplayName("Tìm nhanh: bỏ dấu — gõ không dấu vẫn ra tên có dấu (md 21/10)")
    void keyword_isAccentInsensitive() {
        assertThat(codes(QualityCriteriaSetSpecification.hasKeyword("THOC", List.of()))).containsExactly("CTK-0002");
    }

    @Test
    @DisplayName("Tìm nhanh: từ khoá không khớp mã hàng, mã bộ hay tên thì không trả dòng nào")
    void keyword_noMatch_returnsNothing() {
        assertThat(codes(QualityCriteriaSetSpecification.hasKeyword("khong-co-gi", List.of()))).isEmpty();
    }

    @Test
    @DisplayName("Xóa mềm: bộ STATUS = 0 bị loại khỏi danh sách; STATUS = 1 hoặc rỗng (dữ liệu cũ) vẫn hiện")
    void notDeleted_hidesOnlyStatusZero() {
        seedWithExpiry("DEL-0", 0, null);
        seedWithExpiry("OK-1", 1, null);
        seedWithExpiry("OK-NULL", null, null);

        var spec = QualityCriteriaSetSpecification.notDeleted().and(QualityCriteriaSetSpecification.hasCriteriaGroup(GOODS_GROUP));

        assertThat(codes(spec)).containsExactly("CTC-0001", "OK-1", "OK-NULL");
    }

    @Test
    @DisplayName("Hiệu lực tính theo NGÀY: trống / hôm nay / tương lai = Hiệu lực; hôm qua = Hết hiệu lực — không đọc cột STATUS")
    void hasValidity_isComputedFromExpiryDate() {
        LocalDate today = LocalDate.of(2026, 10, 22);
        seedWithExpiry("NO-EXPIRY", 1, null);
        seedWithExpiry("TODAY", 1, today);
        seedWithExpiry("FUTURE", 1, today.plusDays(5));
        seedWithExpiry("YESTERDAY", 1, today.minusDays(1));
        // STATUS lưu = 0 (cũ: hết hiệu lực) nhưng ngày hết hạn còn xa: lọc hiệu lực chỉ nhìn ngày (xóa mềm do notDeleted lo).
        seedWithExpiry("LEGACY-STATUS0", 0, today.plusDays(30));

        var active = QualityCriteriaSetSpecification.hasValidity(1, today).and(QualityCriteriaSetSpecification.hasCriteriaGroup(GOODS_GROUP));
        var expired = QualityCriteriaSetSpecification.hasValidity(0, today).and(QualityCriteriaSetSpecification.hasCriteriaGroup(GOODS_GROUP));
        var any = QualityCriteriaSetSpecification.hasValidity(null, today).and(QualityCriteriaSetSpecification.hasCriteriaGroup(GOODS_GROUP));

        assertThat(codes(active)).containsExactly("CTC-0001", "FUTURE", "LEGACY-STATUS0", "NO-EXPIRY", "TODAY");
        assertThat(codes(expired)).containsExactly("YESTERDAY");
        assertThat(codes(any)).hasSize(6);
    }

    @Test
    @DisplayName("Bộ đã xóa mềm không lọt vào danh sách 'đang hiệu lực' dù ngày hết hạn còn xa")
    void deletedSetWithFutureExpiry_isNotListedAsActive() {
        LocalDate today = LocalDate.of(2026, 10, 22);
        seedWithExpiry("DELETED-FUTURE", 0, today.plusDays(30));
        seedWithExpiry("LIVE-FUTURE", 1, today.plusDays(30));

        var spec = QualityCriteriaSetSpecification.notDeleted().and(QualityCriteriaSetSpecification.hasValidity(1, today))
                .and(QualityCriteriaSetSpecification.hasCriteriaGroup(GOODS_GROUP));

        assertThat(codes(spec)).containsExactly("CTC-0001", "LIVE-FUTURE");
    }

    /** Service THẬT trên repository H2 (các repository phụ là mock) — kiểm tra phần nối specification trong searchSets. */
    private QualityCriteriaServiceImpl serviceOverH2() {
        return new QualityCriteriaServiceImpl(repository, mock(QualityCriteriaItemRepository.class),
                mock(QualityCriteriaSetMethodRepository.class), mock(GoodsCategoryRepository.class),
                mock(GoodsRepository.class), mock(RegulationTypeRepository.class), new QualityCriteriaExcelHelper(),
                new QualityCriteriaMapperImpl(), mock(MessageHelper.class));
    }

    private List<QualityCriteriaSetDto> search(Integer status) {
        QualityCriteriaSetFilterRequest request = new QualityCriteriaSetFilterRequest();
        request.setCriteriaGroup(GOODS_GROUP);
        request.setStatus(status);
        SearchRequest<QualityCriteriaSetFilterRequest> search = new SearchRequest<>();
        search.setFilter(request);
        Pagination pagination = new Pagination();
        pagination.setPage(1);
        pagination.setSize(50);
        search.setPagination(pagination);
        return serviceOverH2().searchSets(search).getContent();
    }

    @Test
    @DisplayName("searchSets: bộ đã xóa mềm không hiện; bộ STATUS=1 nhưng quá hạn hiện là Hết hiệu lực; lọc Trạng thái theo ngày")
    void searchSets_hidesDeleted_andComputesValidityOnRead() {
        LocalDate today = LocalDate.now();
        seedWithExpiry("LIVE-FUTURE", 1, today.plusDays(30));
        seedWithExpiry("LIVE-EXPIRED-STATUS1", 1, today.minusDays(3));
        seedWithExpiry("DELETED-FUTURE", 0, today.plusDays(30));

        List<QualityCriteriaSetDto> all = search(null);
        assertThat(all).extracting(QualityCriteriaSetDto::getCriteriaCode)
                .containsExactlyInAnyOrder("CTC-0001", "LIVE-FUTURE", "LIVE-EXPIRED-STATUS1");
        assertThat(all).filteredOn(row -> "LIVE-EXPIRED-STATUS1".equals(row.getCriteriaCode()))
                .singleElement().extracting(QualityCriteriaSetDto::getStatus).isEqualTo(0);
        assertThat(all).filteredOn(row -> "LIVE-FUTURE".equals(row.getCriteriaCode()))
                .singleElement().extracting(QualityCriteriaSetDto::getStatus).isEqualTo(1);

        assertThat(search(0)).extracting(QualityCriteriaSetDto::getCriteriaCode)
                .containsExactly("LIVE-EXPIRED-STATUS1");
        assertThat(search(1)).extracting(QualityCriteriaSetDto::getCriteriaCode)
                .containsExactlyInAnyOrder("CTC-0001", "LIVE-FUTURE");
    }

    @Test
    @DisplayName("getActiveSets (dropdown KTCL): chỉ bộ chưa xóa và chưa quá hạn")
    void getActiveSets_excludesDeletedAndExpired() {
        LocalDate today = LocalDate.now();
        seedWithExpiry("LIVE", 1, today.plusDays(1));
        seedWithExpiry("EXPIRED", 1, today.minusDays(1));
        seedWithExpiry("DELETED", 0, today.plusDays(1));

        assertThat(serviceOverH2().getActiveSets(null)).extracting(QualityCriteriaSetDto::getCriteriaCode)
                .containsExactlyInAnyOrder("CTK-0001", "CTK-0002", "CTK-0003", "CTK-0004", "CTC-0001", "LIVE");
    }
}
