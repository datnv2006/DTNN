package com.fis.category.specification;

import com.fis.category.dto.WarehousePermissionDto.*;
import com.fis.category.entity.Warehouse;
import com.fis.category.entity.WarehousePermission;
import com.fis.category.repository.WarehousePermissionRepository;
import com.fis.category.repository.WarehousePermissionUserReader;
import com.fis.category.repository.WarehouseRepository;
import com.fis.category.service.WarehousePermissionService;
import com.fis.data.repository.impl.BaseRepositoryImpl;
import com.business.common.entity.SyncUser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import java.util.List;
import static org.assertj.core.api.Assertions.*;

/** CSDL nhúng chạy thật các đường save/flush, khóa pessimistic, đọc lại và gỡ quyền. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:warehouse_permission_it;MODE=Oracle;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@EntityScan(basePackageClasses = {WarehousePermission.class, SyncUser.class})
@EnableJpaRepositories(basePackageClasses = WarehousePermissionRepository.class, repositoryBaseClass = BaseRepositoryImpl.class)
@Import({WarehousePermissionService.class, WarehousePermissionUserReader.class})
class WarehousePermissionPersistenceIT {
    @Autowired WarehousePermissionService service;
    @Autowired WarehouseRepository warehouses;
    @Autowired WarehousePermissionRepository permissions;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;
    Long rootId, childId;

    @BeforeEach void setup() {
        jdbc.execute("CREATE TABLE IF NOT EXISTS SYNC_ORG_UNIT (ORG_UNIT_ID NUMBER, NAME VARCHAR2(255))");
        jdbc.execute("CREATE TABLE IF NOT EXISTS SYNC_POSITION (POSITION_ID NUMBER, NAME VARCHAR2(255))");
        jdbc.execute("CREATE TABLE IF NOT EXISTS SYNC_USER (USER_ID NUMBER, KEYCLOAK_ID VARCHAR2(64), EMPLOYEE_CODE VARCHAR2(30), USERNAME VARCHAR2(100), FULL_NAME VARCHAR2(255), ORG_UNIT_ID NUMBER, POSITION_ID NUMBER, STATUS NUMBER)");
        jdbc.update("DELETE FROM SYNC_USER");
        jdbc.update("INSERT INTO SYNC_USER (USER_ID,KEYCLOAK_ID,EMPLOYEE_CODE,USERNAME,FULL_NAME,STATUS) VALUES (1,'uuid-an','CB001','an','Nguyễn Văn An',1)");
        var root = warehouses.saveAndFlush(Warehouse.builder().code("CUC").name("Cục").whLevel("DEPT").status(1).build());
        rootId = root.getId();
        childId = warehouses.saveAndFlush(Warehouse.builder().code("CC").name("Chi cục").whLevel("BRANCH").parentId(rootId).status(1).build()).getId();
    }
    @Test void survivesEntityManagerReloadAndRevocationIsImmediate() {
        Assignment created = service.add(rootId, new Add(List.of("uuid-an"))).direct().getFirst();
        assertThat(created.canView()).isTrue();
        assertThat(created.canEdit()).isFalse();
        assertThat(service.tree().getFirst().assignedCount()).isEqualTo(1);
        em.clear();
        assertThat(service.panel(rootId).direct()).extracting(Assignment::id).containsExactly(created.id());
        assertThat(service.resolve(childId, "uuid-an").canView()).isTrue();
        service.update(created.id(), new Update(false, true, 1));
        em.clear();
        assertThat(service.resolve(childId, "uuid-an").canEdit()).isTrue();
        service.update(created.id(), new Update(true, true, 0));
        em.clear();
        assertThat(service.resolve(childId, "uuid-an").canView()).isFalse();
        service.remove(created.id());
        em.clear();
        assertThat(permissions.count()).isZero();
        assertThat(service.tree().getFirst().assignedCount()).isZero();
        assertThat(service.panel(rootId).direct()).isEmpty();
    }
    @Test void directAndAncestorGrantsCoexistAndRemovingDirectDoesNotRevokeAncestor() {
        Assignment parent = service.add(rootId, new Add(List.of("uuid-an"))).direct().getFirst();
        Assignment direct = service.add(childId, new Add(List.of("uuid-an"))).direct().getFirst();
        service.update(parent.id(), new Update(true, true, 1));
        service.remove(direct.id());
        em.clear();
        var panel = service.panel(childId);
        assertThat(panel.direct()).isEmpty();
        assertThat(panel.effective()).singleElement().satisfies(e -> {
            assertThat(e.canEdit()).isTrue();
            assertThat(e.sources()).singleElement().satisfies(s -> assertThat(s.inherited()).isTrue());
        });
    }
}
