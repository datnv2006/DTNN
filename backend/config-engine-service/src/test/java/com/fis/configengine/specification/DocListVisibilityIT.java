package com.fis.configengine.specification;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.service.impl.DocListVisibilityService;
import com.fis.core.helper.MessageHelper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:list_visibility;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE,VERSION",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
        "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=create-drop"
})
@EntityScan(basePackageClasses = DocHeader.class)
class DocListVisibilityIT {
    @SpringBootConfiguration
    @AutoConfigurationPackage(basePackageClasses = DocHeader.class)
    static class TestApp { }

    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;
    DocListVisibilityService service;

    @BeforeEach void setup() {
        service = new DocListVisibilityService(jdbc, new ObjectMapper(), mock(MessageHelper.class));
        jdbc.update("INSERT INTO DOC_TYPE (DOC_TYPE_ID,DOC_TYPE_CODE,NAME,REQUIRE_APPROVAL,STOCK_EFFECT,STATUS) VALUES (1,'SOURCE_ONLY','Source',0,'NONE',1)");
        jdbc.update("INSERT INTO DOC_TYPE_FIELD (DOC_TYPE_FIELD_ID,DOC_TYPE_ID,FIELD_KEY,SORT_ORDER,WIDGET,CLEAR_ON_PARENT_CHANGE,STATUS) VALUES (1,1,'DOC_NO',1,'TEXT',0,1)");
        jdbc.update("INSERT INTO DOC_FIELD_RULE (DOC_FIELD_RULE_ID,DOC_TYPE_FIELD_ID,RULE_KIND,RULE_PARAM,MSG_KEY,SEVERITY,STATUS) VALUES (1,1,'ACTION_POLICY',?,'validation.invalid','ERROR',1)",
                "{\"readOnlyRecord\":true,\"listApprovalStatuses\":[\"DaDuyet\"]}");
        header(1,"SOURCE_ONLY","DuThao"); header(2,"SOURCE_ONLY","DaDuyet"); header(3,"OTHER","DuThao");
    }
    void header(long id,String code,String state) {
        jdbc.update("INSERT INTO DOC_HEADER (DOC_HEADER_ID,DOC_TYPE_CODE,DOC_NO,DIRECTION,APPROVAL_STATUS,STATUS) VALUES (?,?,?,'IMPORT',?,1)",
                id,code,"DOC-"+id,state);
    }
    List<Long> ids() {
        var cb=em.getCriteriaBuilder(); var query=cb.createQuery(Long.class); var root=query.from(DocHeader.class);
        query.select(root.get("docHeaderId")).where(service.visibleRecords("IMPORT",null).toPredicate(root,query,cb));
        query.orderBy(cb.asc(root.get("docHeaderId")));
        return em.createQuery(query).getResultList();
    }
    @Test void configuredSourceListExcludesDraftsBeforePaginationWithoutAffectingOtherTypes() {
        assertThat(ids()).containsExactly(2L,3L);
        // Document management does not call this policy: the same draft still exists for drafting.
        assertThat(em.find(DocHeader.class,1L).getApprovalStatus()).isEqualTo("DuThao");
    }
    @Test void disablingThePolicyRestoresOrdinaryListBehavior() {
        jdbc.update("UPDATE DOC_FIELD_RULE SET STATUS=0 WHERE DOC_FIELD_RULE_ID=1");
        assertThat(ids()).containsExactly(1L,2L,3L);
    }
    @Test void anEmptySetWrittenOutsideTheAdminApiFailsClosedForThatType() {
        jdbc.update("UPDATE DOC_FIELD_RULE SET RULE_PARAM=? WHERE DOC_FIELD_RULE_ID=1","{\"listApprovalStatuses\":[]}");
        assertThat(ids()).containsExactly(3L);
    }
    @Test void conditionalPoliciesOnlyApplyToTheConfiguredContext() {
        jdbc.update("UPDATE DOC_FIELD_RULE SET APPLY_WHEN='DIRECTION=''EXPORT''' WHERE DOC_FIELD_RULE_ID=1");
        assertThat(ids()).containsExactly(1L,2L,3L);
    }

    // ---- hideUntilTurn: bản Chờ duyệt chỉ hiện cho người lập / đã ký / đang giữ bước mở ----
    private void turnType() {
        jdbc.update("INSERT INTO DOC_TYPE (DOC_TYPE_ID,DOC_TYPE_CODE,NAME,REQUIRE_APPROVAL,STOCK_EFFECT,STATUS) VALUES (2,'TURN','Turn',1,'NONE',1)");
        jdbc.update("INSERT INTO DOC_TYPE_FIELD (DOC_TYPE_FIELD_ID,DOC_TYPE_ID,FIELD_KEY,SORT_ORDER,WIDGET,CLEAR_ON_PARENT_CHANGE,STATUS) VALUES (2,2,'DOC_NO',1,'TEXT',0,1)");
        jdbc.update("INSERT INTO DOC_FIELD_RULE (DOC_FIELD_RULE_ID,DOC_TYPE_FIELD_ID,RULE_KIND,RULE_PARAM,MSG_KEY,SEVERITY,STATUS) VALUES (2,2,'ACTION_POLICY',?,'validation.invalid','ERROR',1)",
                "{\"hideUntilTurn\":true}");
        turnDoc(20, "ChoDuyet", "lap.vien");      // mình không liên quan
        turnDoc(21, "ChoDuyet", "Nguoi.Lap");     // người lập (khác hoa thường)
        turnDoc(22, "ChoDuyet", "lap.vien");      // đã ký
        turnDoc(23, "ChoDuyet", "lap.vien");      // đang giữ bước mở
        turnDoc(24, "DaDuyet", "lap.vien");       // trạng thái khác: luật cũ
        turnDoc(25, "DuThao", "lap.vien");
        jdbc.update("INSERT INTO DOC_SIGNATURE (SIGNATURE_ID,OWNER_TABLE,OWNER_ID,CREATED_BY) VALUES (1,'DOC_HEADER',22,'NGUOI.LAP')");
        jdbc.update("INSERT INTO DOC_SIGNATURE (SIGNATURE_ID,OWNER_TABLE,OWNER_ID,CREATED_BY) VALUES (2,'REPORT_INSTANCE',20,'nguoi.lap')");
    }
    void turnDoc(long id, String state, String createdBy) {
        jdbc.update("INSERT INTO DOC_HEADER (DOC_HEADER_ID,DOC_TYPE_CODE,DOC_NO,DIRECTION,APPROVAL_STATUS,STATUS,CREATED_BY) VALUES (?,'TURN',?,'IMPORT',?,1,?)",
                id, "DOC-" + id, state, createdBy);
    }
    List<Long> turnIds(String user, java.util.function.Supplier<java.util.Set<Long>> open) {
        var cb = em.getCriteriaBuilder(); var query = cb.createQuery(Long.class); var root = query.from(DocHeader.class);
        query.select(root.get("docHeaderId")).where(cb.equal(root.get("docTypeCode"), "TURN"),
                service.visibleRecords("IMPORT", null, null, open, user).toPredicate(root, query, cb));
        query.orderBy(cb.asc(root.get("docHeaderId")));
        return em.createQuery(query).getResultList();
    }
    @Test void pendingIsHiddenUntilTheUserIsCreatorSignerOrHoldsAnOpenStep() {
        turnType();
        assertThat(turnIds("nguoi.lap", () -> java.util.Set.of(23L))).containsExactly(21L, 22L, 23L, 24L, 25L);
        // Người không liên quan: không thấy bản Chờ duyệt, vẫn thấy trạng thái khác.
        assertThat(turnIds("khac", java.util.Set::of)).containsExactly(24L, 25L);
        // Người giữ bước mở của 20.
        assertThat(turnIds("khac", () -> java.util.Set.of(20L))).containsExactly(20L, 24L, 25L);
    }
    @Test void openTaskLookupFailureOrBlankUserFailsClosedForPending() {
        turnType();
        assertThat(turnIds("khac", () -> { throw new IllegalStateException("bpm"); })).containsExactly(24L, 25L);
        assertThat(turnIds(" ", () -> java.util.Set.of(20L))).containsExactly(24L, 25L);
    }
    @Test void typesWithoutTheFlagAreUnaffected() {
        turnType();
        assertThat(ids()).containsExactly(2L, 3L, 24L, 25L);
    }
    @Test void aNonBooleanFlagWrittenOutsideTheAdminApiIsRejected() {
        turnType();
        jdbc.update("UPDATE DOC_FIELD_RULE SET RULE_PARAM=? WHERE DOC_FIELD_RULE_ID=2", "{\"hideUntilTurn\":\"yes\"}");
        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> turnIds("khac", java.util.Set::of));
    }
    @Test void bpmIsOnlyCalledWhenTheFilteredTypeHasTheFlag() {
        turnType();
        int[] calls = {0};
        java.util.function.Supplier<java.util.Set<Long>> open = () -> { calls[0]++; return java.util.Set.of(); };
        service.visibleRecords("IMPORT", null, "SOURCE_ONLY", open, "khac");
        assertThat(calls[0]).isZero();
        service.visibleRecords("IMPORT", null, "OTHER", open, "khac");
        assertThat(calls[0]).isZero();
        service.visibleRecords("IMPORT", null, "TURN", open, "khac");
        assertThat(calls[0]).isEqualTo(1);
        service.visibleRecords("IMPORT", null, " ", open, "khac");
        assertThat(calls[0]).isEqualTo(2);
    }
}
