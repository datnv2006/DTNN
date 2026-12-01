package com.fis.category.service.impl;

import com.fis.category.entity.DocType;
import com.fis.category.repository.DocTypeRepository;
import com.fis.data.repository.impl.BaseRepositoryImpl;
import org.hibernate.Session;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.*;

/** Hai transaction thật trên H2: các đường lưu theo ID và nhân bản theo mã dùng cùng khoá bản ghi. */
class DocTypeConfigLockTest {
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void secondWriterWaitsAndReadsTheCommittedConfiguration(boolean byId) throws Exception {
        try (var factory = new Configuration().addAnnotatedClass(DocType.class)
                .setProperty("hibernate.connection.driver_class", "org.h2.Driver")
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:config_lock_" + byId + ";MODE=Oracle;LOCK_TIMEOUT=5000")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .setProperty("hibernate.show_sql", "false").buildSessionFactory();
             var workers = Executors.newFixedThreadPool(2)) {
            Long id;
            try (var session = factory.openSession()) {
                var tx = session.beginTransaction();
                var target = DocType.builder().code("TARGET").name("Đích").status(1).build();
                session.persist(target);
                tx.commit();
                id = target.getDocTypeId();
            }
            var firstLocked = new CountDownLatch(1);
            var releaseFirst = new CountDownLatch(1);
            var secondAttempt = new CountDownLatch(1);
            var first = workers.submit(() -> {
                try (var session = factory.openSession()) {
                    var tx = session.beginTransaction();
                    var target = repository(session).findByCodeForConfigUpdate("TARGET").orElseThrow();
                    target.setTemplatePath("source-template.docx");
                    session.flush();
                    firstLocked.countDown();
                    if (!releaseFirst.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("writer timeout");
                    tx.commit();
                    return true;
                }
            });
            assertThat(firstLocked.await(5, TimeUnit.SECONDS)).isTrue();
            var second = workers.submit(() -> {
                try (var session = factory.openSession()) {
                    var tx = session.beginTransaction();
                    var repo = repository(session);
                    secondAttempt.countDown();
                    var target = (byId ? repo.findByIdForConfigUpdate(id) : repo.findByCodeForConfigUpdate("TARGET"))
                            .orElseThrow();
                    String path = target.getTemplatePath();
                    tx.rollback();
                    return path;
                }
            });
            try {
                assertThat(secondAttempt.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> second.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            } finally {
                releaseFirst.countDown();
            }
            assertThat(first.get(5, TimeUnit.SECONDS)).isTrue();
            assertThat(second.get(5, TimeUnit.SECONDS)).isEqualTo("source-template.docx");
        }
    }

    private DocTypeRepository repository(Session session) {
        var factory = new JpaRepositoryFactory(session);
        factory.setRepositoryBaseClass(BaseRepositoryImpl.class);
        return factory.getRepository(DocTypeRepository.class);
    }
}
