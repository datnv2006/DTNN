package com.fis.configengine.specification;

import com.fis.configengine.constants.DocumentManagementConstants;
import com.fis.configengine.entity.DocHeader;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Lọc danh sách văn bản (QDNH + QDXH): chạy Hibernate thật trên CSDL nhúng để thấy các câu EXISTS lọc theo {@code DOC_ATTR}
 * sinh ra có chạy được. <b>Giới hạn:</b> chạy trên H2 chứ không phải Oracle 19c.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:van_ban_spec;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE,VERSION",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
})
@EntityScan(basePackageClasses = DocHeader.class)
class DocumentManagementSpecificationIT {

    @SpringBootConfiguration
    @AutoConfigurationPackage(basePackageClasses = DocHeader.class)
    static class TestApp {
    }

    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM DOC_ATTR");
        jdbc.update("DELETE FROM DOC_HEADER");

        // 1: QĐ nhập Đã duyệt, Lương thực, Nhập theo kế hoạch, số 112/QĐ-DTNN (DOC_NO), đơn vị Cục, ban hành 2026-03-10
        header(1, "IMPORT", "QDNH", "112/QĐ-DTNN", "DaDuyet", "Giao chỉ tiêu nhập thóc");
        attr(1, "GOODS_CATEGORY_CODE", "LT");
        jdbc.update("UPDATE DOC_HEADER SET METHOD = ? WHERE DOC_HEADER_ID = 1", "NHAP_DTHAU");
        attr(1, "ISSUING_ORG_NAME", "Cục Dự trữ Nhà nước");
        attr(1, "DOC_DATE", "2026-03-10");
        // 2: QĐ nhập Dự thảo, Muối, ban hành 2026-09-02
        header(2, "IMPORT", "QDNH", "N-2", "DuThao", "Đề nghị điều chỉnh kế hoạch nhập muối");
        attr(2, "GOODS_CATEGORY_CODE", "MUOI");
        attr(2, "ISSUING_ORG_NAME", "Chi cục Hà Nội");
        attr(2, "DOC_DATE", "2026-09-02");
        // 3: QĐ xuất Chờ duyệt, Lương thực; số hiển thị ở attr DECISION_NO (DOC_NO là số nội bộ không hiển thị), ban hành 2026-09-10
        header(3, "EXPORT", "QDXH", "QDXH/INTERNAL/3", "ChoDuyet", "Đề nghị cấp gạo hỗ trợ bão");
        attr(3, "GOODS_CATEGORY_CODE", "LT");
        attr(3, "DECISION_NO", "38/QĐ-CDTNNKV-II");
        attr(3, "DOC_DATE", "2026-09-10");
        // 4: đã xóa mềm — không bao giờ xuất hiện
        header(4, "IMPORT", "QDNH", "N-4", "DuThao", "Văn bản đã xóa");
        jdbc.update("UPDATE DOC_HEADER SET STATUS = 0 WHERE DOC_HEADER_ID = 4");
        // 5: chứng từ KHÔNG thuộc danh sách văn bản
        header(5, "IMPORT", "LNK", "999/LNK", "DaDuyet", "Lệnh nhập kho");
    }

    private Specification<DocHeader> base() {
        return DocHeaderSpecification.isActive()
                .and(DocumentManagementSpecification.inDocTypes(DocumentManagementConstants.DOC_TYPE_CODES));
    }

    @Test
    @DisplayName("chỉ lấy QDNH + QDXH còn hiệu lực — bỏ bản xóa mềm và chứng từ loại khác")
    void onlyDecisionsActive() {
        assertThat(ids(base())).containsExactlyInAnyOrder(1L, 2L, 3L);
    }

    @Test
    @DisplayName("danh sách loại rỗng không khớp dòng nào")
    void emptyTypesMatchNothing() {
        assertThat(ids(DocumentManagementSpecification.inDocTypes(List.of()))).isEmpty();
    }

    @Test
    @DisplayName("lọc theo chiều")
    void direction() {
        assertThat(ids(base().and(DocHeaderSpecification.hasDirection("EXPORT")))).containsExactly(3L);
        assertThat(ids(base().and(DocHeaderSpecification.hasDirection("IMPORT")))).containsExactlyInAnyOrder(1L, 2L);
        assertThat(ids(base().and(DocHeaderSpecification.hasDirection(null)))).hasSize(3);
    }

    @Test
    @DisplayName("tìm nhanh khớp Số văn bản hiển thị (DOC_NO của QDNH, DECISION_NO của QDXH) hoặc Trích yếu, không phân biệt hoa thường")
    void keyword() {
        assertThat(ids(base().and(DocumentManagementSpecification.keyword("112/qđ")))).containsExactly(1L);
        assertThat(ids(base().and(DocumentManagementSpecification.keyword("38/qđ-cdtnn")))).containsExactly(3L);
        assertThat(ids(base().and(DocumentManagementSpecification.keyword("ĐIỀU CHỈNH")))).containsExactly(2L);
        assertThat(ids(base().and(DocumentManagementSpecification.keyword("  ")))).hasSize(3);
    }

    @Test
    @DisplayName("số nội bộ DOC_NO của QDXH không hiển thị nên không khớp khi lọc Số văn bản")
    void documentNoIgnoresInternalExportNumber() {
        assertThat(ids(base().and(DocumentManagementSpecification.documentNoLike("INTERNAL")))).isEmpty();
        assertThat(ids(base().and(DocumentManagementSpecification.documentNoLike("112/")))).containsExactly(1L);
        assertThat(ids(base().and(DocumentManagementSpecification.documentNoLike("cdtnnkv")))).containsExactly(3L);
        assertThat(ids(base().and(DocumentManagementSpecification.documentNoLike("zzz")))).isEmpty();
        assertThat(ids(base().and(DocumentManagementSpecification.documentNoLike(null)))).hasSize(3);
    }

    @Test
    @DisplayName("lọc theo loại hàng (DOC_ATTR) · hình thức (cột METHOD) · đơn vị ban hành (DOC_ATTR)")
    void attrFilters() {
        assertThat(ids(base().and(DocumentManagementSpecification.attrEquals("GOODS_CATEGORY_CODE", "LT"))))
                .containsExactlyInAnyOrder(1L, 3L);
        assertThat(ids(base().and(DocHeaderSpecification.hasMethod("NHAP_DTHAU")))).containsExactly(1L);
        assertThat(ids(base().and(DocHeaderSpecification.hasMethod("NHAP_KHAC")))).isEmpty();
        assertThat(ids(base().and(DocHeaderSpecification.hasMethod(" ")))).hasSize(3);
        assertThat(ids(base().and(DocumentManagementSpecification.attrEquals("ISSUING_ORG_NAME", "Chi cục Hà Nội")))).containsExactly(2L);
        assertThat(ids(base().and(DocumentManagementSpecification.attrEquals("GOODS_CATEGORY_CODE", null)))).hasSize(3);
    }

    @Test
    @DisplayName("lọc khoảng ngày ban hành (DOC_DATE) gồm cả hai đầu; một đầu trống không chặn phía đó")
    void dateRange() {
        assertThat(ids(base().and(DocumentManagementSpecification.attrDateBetween("DOC_DATE", "2026-09-01", "2026-09-30"))))
                .containsExactlyInAnyOrder(2L, 3L);
        assertThat(ids(base().and(DocumentManagementSpecification.attrDateBetween("DOC_DATE", "2026-09-10", "2026-09-10"))))
                .containsExactly(3L);
        assertThat(ids(base().and(DocumentManagementSpecification.attrDateBetween("DOC_DATE", null, "2026-03-10"))))
                .containsExactly(1L);
        assertThat(ids(base().and(DocumentManagementSpecification.attrDateBetween("DOC_DATE", null, null)))).hasSize(3);
    }

    @Test
    @DisplayName("kết hợp nhiều điều kiện là AND")
    void combined() {
        Specification<DocHeader> spec = base()
                .and(DocumentManagementSpecification.attrEquals("GOODS_CATEGORY_CODE", "LT"))
                .and(DocHeaderSpecification.hasApprovalStatus("ChoDuyet"))
                .and(DocumentManagementSpecification.attrDateBetween("DOC_DATE", "2026-09-01", null));
        assertThat(ids(spec)).containsExactly(3L);
    }

    private List<Long> ids(Specification<DocHeader> spec) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<DocHeader> query = cb.createQuery(DocHeader.class);
        Root<DocHeader> root = query.from(DocHeader.class);
        query.select(root).where(spec.toPredicate(root, query, cb));
        return em.createQuery(query).getResultList().stream().map(DocHeader::getDocHeaderId).toList();
    }

    private void header(long id, String direction, String docType, String docNo, String status, String trichYeu) {
        jdbc.update("INSERT INTO DOC_HEADER (DOC_HEADER_ID, DIRECTION, DOC_NO, DOC_TYPE_CODE, APPROVAL_STATUS, "
                + "ABSTRACT, STATUS) VALUES (?, ?, ?, ?, ?, ?, 1)",
                id, direction, docNo, docType, status, trichYeu);
    }

    private void attr(long docHeaderId, String key, String value) {
        jdbc.update("INSERT INTO DOC_ATTR (DOC_ATTR_ID, DOC_HEADER_ID, FIELD_KEY, VALUE) VALUES (?, ?, ?, ?)",
                System.nanoTime(), docHeaderId, key, value);
    }
}
