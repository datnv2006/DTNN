package com.fis.inventory.repository;

import com.fis.inventory.entity.DocAttr;
import com.fis.inventory.entity.DocHeader;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chạy đúng JPQL production của {@link DocAttrRepository#findLatestDocIdsByLot} trên H2 chế độ Oracle: chỉ chứng từ đúng loại
 * và đúng Lô, bỏ bản xoá mềm và Từ chối / Đã hủy, mới nhất trước.
 */
class DocAttrLatestReceiptByLotTest {

    private static final List<String> EXCLUDED = List.of("TuChoi", "DaHuy");
    private static SessionFactory factory;
    private static String jpql;
    private EntityManager em;

    @BeforeAll
    static void database() throws NoSuchMethodException {
        Configuration config = new Configuration();
        config.setProperty("hibernate.connection.driver_class", "org.h2.Driver");
        config.setProperty("hibernate.connection.url",
                "jdbc:h2:mem:doc_attr_latest_receipt;MODE=Oracle;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE");
        config.setProperty("hibernate.connection.username", "sa");
        config.setProperty("hibernate.hbm2ddl.auto", "create-drop");
        config.addAnnotatedClass(DocHeader.class).addAnnotatedClass(DocAttr.class);
        factory = config.buildSessionFactory();
        Method method = DocAttrRepository.class.getMethod("findLatestDocIdsByLot", java.util.Collection.class, String.class,
                java.util.Collection.class, org.springframework.data.domain.Pageable.class);
        jpql = method.getAnnotation(Query.class).value();
    }

    @AfterAll
    static void closeDatabase() {
        if (factory != null) {
            factory.close();
        }
    }

    @BeforeEach
    void open() {
        em = factory.createEntityManager();
        em.getTransaction().begin();
        em.createNativeQuery("DELETE FROM DOC_ATTR").executeUpdate();
        em.createNativeQuery("DELETE FROM DOC_HEADER").executeUpdate();
    }

    @AfterEach
    void close() {
        em.getTransaction().rollback();
        em.close();
    }

    private long header(String docTypeCode, Integer status, String approvalStatus, String lotId) {
        DocHeader header = DocHeader.builder().direction("IMPORT").docNo("N" + System.nanoTime()).docTypeCode(docTypeCode)
                .status(status).approvalStatus(approvalStatus).build();
        em.persist(header);
        em.persist(DocAttr.builder().docHeaderId(header.getDocHeaderId()).fieldKey("LOT_ID").value(lotId).build());
        return header.getDocHeaderId();
    }

    private List<Long> latest(String docTypeCode, String lotId, int limit) {
        return em.createQuery(jpql, Long.class).setParameter("docTypeCodes", List.of(docTypeCode)).setParameter("lotId", lotId)
                .setParameter("excludedStatuses", EXCLUDED).setMaxResults(limit).getResultList();
    }

    @Test
    @DisplayName("Chỉ đúng loại chứng từ và đúng Lô, mới nhất (id lớn) trước, bỏ bản xoá mềm và Từ chối / Đã hủy")
    void filtersAndOrders() {
        long oldApproved = header("BBNDK_CL", 1, "DaDuyet", "219");
        long draft = header("BBNDK_CL", 1, "DuThao", "219");
        long noApprovalYet = header("BBNDK_CL", null, null, "219");
        header("BBNDK_CL", 1, "TuChoi", "219");
        header("BBNDK_CL", 1, "DaHuy", "219");
        header("BBNDK_CL", 0, "DaDuyet", "219");
        header("BBNDK_CL", 1, "DaDuyet", "225");
        header("BBLM", 1, "DaDuyet", "219");
        em.flush();

        assertThat(latest("BBNDK_CL", "219", 10)).containsExactly(noApprovalYet, draft, oldApproved);
        assertThat(latest("BBNDK_CL", "219", 2)).containsExactly(noApprovalYet, draft);
        assertThat(latest("BBNDK_CL", "999", 10)).isEmpty();
        assertThat(latest("BBLM", "219", 10)).hasSize(1);
    }

    @Test
    @DisplayName("Lô so khớp đúng chuỗi lưu, không khớp một phần")
    void lotMustMatchExactly() {
        header("BBNDK_CL", 1, "DaDuyet", "2190");
        header("BBNDK_CL", 1, "DaDuyet", "21");
        em.flush();

        assertThat(latest("BBNDK_CL", "219", 10)).isEmpty();
    }
}
