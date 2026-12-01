package com.fis.audit.config;

import com.fis.audit.entity.AuditConfig;
import com.fis.audit.repository.jpa.AuditConfigRepository;
import com.fis.data.repository.impl.BaseRepositoryImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm tra <b>wiring thật</b> của {@link AuditPersistenceConfig} trên H2 (theo khuôn
 * {@code JpaOrderUtilsTest} của fis-data).
 *
 * <p>Đây là phần unit test với mock KHÔNG chạm tới được, và cũng là chỗ dễ hỏng nhất sau khi tách
 * {@code library/fis-audit}:</p>
 * <ul>
 *   <li>{@code @EntityScan("com.fis.audit.entity")} có nạp được {@link AuditConfig} không</li>
 *   <li>{@code @EnableJpaRepositories("com.fis.audit.repository.jpa")} có dựng được repository không —
 *       package này CỐ Ý tách khỏi {@code repository.mongo}; nếu ai gộp lại, Spring Data sẽ phải
 *       đoán module cho từng interface</li>
 *   <li>Ánh xạ cột + {@code @PrePersist} (mặc định ENABLED/LOG_* = 'Y') có chạy đúng không</li>
 *   <li>Câu {@code @Query} JPQL {@code findAllEnabled} có parse được không (sai tên field thì
 *       compile vẫn qua, chỉ chết lúc khởi động)</li>
 * </ul>
 *
 * <p>Khai lại {@code @EntityScan}/{@code @EnableJpaRepositories} thay vì import
 * {@link AuditPersistenceConfig}: {@code @DataJpaTest} dựng EntityManagerFactory riêng, import
 * config sẽ tạo EMF thứ hai. Giá trị basePackages phải KHỚP với config thật — lệch là test vô nghĩa,
 * nên có {@link #basePackages_khop_voi_AuditPersistenceConfig()} canh giữ.</p>
 *
 * @since 11/08/2026
 */
@DataJpaTest
@EntityScan(basePackages = "com.fis.audit.entity")
@EnableJpaRepositories(
        basePackages = "com.fis.audit.repository.jpa",
        repositoryBaseClass = BaseRepositoryImpl.class
)
class AuditPersistenceConfigTest {

    @Autowired
    private AuditConfigRepository repository;

    @Test
    @DisplayName("Entity AuditConfig map được và repository dựng được từ package repository.jpa")
    void entity_va_repository_wire_duoc() {
        assertThat(repository).isNotNull();

        AuditConfig saved = repository.save(AuditConfig.builder()
                .entityName("Plan")
                .tableName("PLAN")
                .enabled(AuditConfig.YES)
                .logInsert(AuditConfig.YES)
                .logUpdate(AuditConfig.YES)
                .logDelete(AuditConfig.NO)
                .build());

        assertThat(saved.getId()).isNotNull();       // sequence generator hoạt động
        assertThat(saved.getCreatedAt()).isNotNull(); // @PrePersist chạy
    }

    @Test
    @DisplayName("@PrePersist mặc định cả 4 cờ về 'Y' khi không truyền")
    void prePersist_mac_dinh_cac_co_ve_Y() {
        AuditConfig saved = repository.save(AuditConfig.builder()
                .entityName("Goods")
                .tableName("GOODS")
                .build());

        assertThat(saved.getEnabled()).isEqualTo(AuditConfig.YES);
        assertThat(saved.getLogInsert()).isEqualTo(AuditConfig.YES);
        assertThat(saved.getLogUpdate()).isEqualTo(AuditConfig.YES);
        assertThat(saved.getLogDelete()).isEqualTo(AuditConfig.YES);
    }

    @Test
    @DisplayName("findByEntityName — derived query khớp đúng tên field")
    void findByEntityName_chay_duoc() {
        repository.save(AuditConfig.builder().entityName("Warehouse").tableName("WAREHOUSE").build());

        Optional<AuditConfig> found = repository.findByEntityName("Warehouse");

        assertThat(found).isPresent();
        assertThat(found.get().getTableName()).isEqualTo("WAREHOUSE");
        assertThat(repository.findByEntityName("KhongTonTai")).isEmpty();
    }

    @Test
    @DisplayName("findAllEnabled — JPQL parse được và chỉ trả dòng ENABLED='Y'")
    void findAllEnabled_chi_tra_dong_dang_bat() {
        repository.save(AuditConfig.builder().entityName("A").tableName("A").enabled(AuditConfig.YES).build());
        repository.save(AuditConfig.builder().entityName("B").tableName("B").enabled(AuditConfig.NO).build());
        repository.save(AuditConfig.builder().entityName("C").tableName("C").enabled(AuditConfig.YES).build());

        List<AuditConfig> enabled = repository.findAllEnabled();

        assertThat(enabled).extracting(AuditConfig::getEntityName).containsExactlyInAnyOrder("A", "C");
    }

    @Test
    @DisplayName("ENTITY_NAME là unique — đây là ràng buộc mà AuditToggleService dựa vào")
    void entityName_la_unique() {
        repository.saveAndFlush(AuditConfig.builder().entityName("Plan").tableName("PLAN").build());

        assertThat(repository.findByEntityName("Plan")).isPresent();
        // cùng entityName phải không tạo được dòng thứ hai; nếu ràng buộc mất thì
        // Redis SET sẽ có 2 nguồn cấu hình mâu thuẫn cho cùng một entity
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                repository.saveAndFlush(AuditConfig.builder().entityName("Plan").tableName("KHAC").build()))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    /**
     * Canh giữ: {@code basePackages} khai trong test phải khớp {@link AuditPersistenceConfig} thật.
     * Đổi package ở config mà quên đổi ở đây thì test vẫn xanh nhưng không còn kiểm tra đúng thứ.
     */
    @Test
    @DisplayName("basePackages của test khớp với AuditPersistenceConfig thật")
    void basePackages_khop_voi_AuditPersistenceConfig() {
        EntityScan entityScan = AuditPersistenceConfig.class.getAnnotation(EntityScan.class);
        EnableJpaRepositories jpaRepos = AuditPersistenceConfig.class.getAnnotation(EnableJpaRepositories.class);

        assertThat(entityScan).isNotNull();
        assertThat(entityScan.basePackages()).containsExactly("com.fis.audit.entity");
        assertThat(jpaRepos).isNotNull();
        assertThat(jpaRepos.basePackages()).containsExactly("com.fis.audit.repository.jpa");
        assertThat(jpaRepos.repositoryBaseClass()).isEqualTo(BaseRepositoryImpl.class);

        // repository.mongo PHẢI nằm ngoài phạm vi quét của JPA
        assertThat(jpaRepos.basePackages()[0]).isNotEqualTo("com.fis.audit.repository");
    }
}
