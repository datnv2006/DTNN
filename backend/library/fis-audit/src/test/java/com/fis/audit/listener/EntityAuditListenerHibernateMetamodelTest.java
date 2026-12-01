package com.fis.audit.listener;

import com.fis.audit.entity.AuditConfig;
import com.fis.data.repository.impl.BaseRepositoryImpl;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.metamodel.mapping.AttributeMapping;
import org.hibernate.metamodel.mapping.SelectableMapping;
import org.hibernate.persister.entity.AbstractEntityPersister;
import org.hibernate.persister.entity.EntityPersister;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Canh giữ các giả định về metamodel Hibernate THẬT mà {@link EntityAuditListener} dựa vào để lấy
 * tên bảng/cột DB. Unit test mock không bắt được: nâng Hibernate mà các lớp này đổi kiểu thì listener
 * lặng lẽ lùi về tên thuộc tính Java — đúng cái lỗi đã sửa 29/09/2026.
 *
 * @since 29/09/2026
 */
@DataJpaTest
@EntityScan(basePackages = "com.fis.audit.entity")
@EnableJpaRepositories(basePackages = "com.fis.audit.repository.jpa", repositoryBaseClass = BaseRepositoryImpl.class)
class EntityAuditListenerHibernateMetamodelTest {

    @Autowired
    private EntityManagerFactory emf;

    @Test
    void persister_that_la_AbstractEntityPersister_va_cho_ten_bang_vat_ly() {
        EntityPersister persister = persisterOf(AuditConfig.class);

        assertThat(persister).isInstanceOf(AbstractEntityPersister.class);
        assertThat(((AbstractEntityPersister) persister).getTableName()).isEqualToIgnoringCase("AUDIT_CONFIG");
    }

    @Test
    void thuoc_tinh_basic_la_SelectableMapping_mang_ten_cot_Column() {
        AttributeMapping mapping = persisterOf(AuditConfig.class).findAttributeMapping("entityName");

        assertThat(mapping).isInstanceOf(SelectableMapping.class);
        SelectableMapping sm = (SelectableMapping) mapping;
        assertThat(sm.isFormula()).isFalse();
        assertThat(sm.getSelectionExpression()).isEqualToIgnoringCase("ENTITY_NAME");
    }

    private EntityPersister persisterOf(Class<?> entity) {
        return emf.unwrap(SessionFactoryImplementor.class).getMappingMetamodel().getEntityDescriptor(entity);
    }
}
