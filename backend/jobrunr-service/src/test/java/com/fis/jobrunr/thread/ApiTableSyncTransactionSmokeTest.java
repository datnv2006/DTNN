package com.fis.jobrunr.thread;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Kiểm trên context THẬT của service: tiến trình tạo được bằng Spring (đủ bean của fis-integration), và lý do
 * nó tự dựng DataSourceTransactionManager thay vì dùng transaction manager của service.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:jobrunr_tx;MODE=Oracle;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "jobrunr.background-job-server.enabled=false",
        "backend.security.require-authentication=false"
})
class ApiTableSyncTransactionSmokeTest {

    @Autowired
    private ApplicationContext context;
    @Autowired
    private PlatformTransactionManager serviceTransactionManager;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void threadIsCreatedBySpring_withAllIntegrationBeans() {
        assertThat(context.getBean(ApiTableSyncThread.class)).isNotNull();
    }

    /** Nếu test này đổi màu (JPA manager hỗ trợ savepoint) thì có thể bỏ DataSourceTransactionManager riêng. */
    @Test
    void serviceTransactionManager_hasNoSavepoint_whichIsWhyTheThreadUsesItsOwn() {
        TransactionTemplate tx = new TransactionTemplate(serviceTransactionManager);

        assertThatThrownBy(() -> tx.executeWithoutResult(TransactionStatusProbe::createSavepoint))
                .isInstanceOf(TransactionException.class);
    }

    @Test
    void dataSourceTransactionManagerOnSameDataSource_supportsSavepointRollback() {
        jdbc.execute("CREATE TABLE TX_PROBE (ID NUMBER PRIMARY KEY)");
        TransactionTemplate tx = new TransactionTemplate(new DataSourceTransactionManager(jdbc.getDataSource()));

        tx.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO TX_PROBE VALUES (1)");
            Object savepoint = status.createSavepoint();
            jdbc.update("INSERT INTO TX_PROBE VALUES (2)");
            status.rollbackToSavepoint(savepoint);
        });

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM TX_PROBE", Long.class)).isEqualTo(1);
    }

    private static final class TransactionStatusProbe {
        static void createSavepoint(org.springframework.transaction.TransactionStatus status) {
            status.createSavepoint();
        }
    }
}
