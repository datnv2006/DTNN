package com.fis.configengine.repository;

import com.fis.configengine.entity.DocHeader;
import com.fis.data.repository.impl.BaseRepositoryImpl;
import org.junit.jupiter.api.BeforeEach;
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


import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code DocHeaderRepository#findActiveCarriersByContractNoInAttr}: Số hợp đồng ở cột đầu phiếu HOẶC ở DOC_ATTR (khoá
 * STORAGE=ATTR, vd Lệnh/Phiếu nhập kho lập qua màn), chỉ chứng từ còn hiệu lực có PROCESS_KEY, mới nhất trước.
 * <p><b>Giới hạn:</b> H2, không phải Oracle 19c.</p>
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:carrier_by_contract;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE,VERSION",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
        "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=create-drop"
})
@EntityScan(basePackageClasses = DocHeader.class)
@EnableJpaRepositories(basePackageClasses = DocHeaderRepository.class, repositoryBaseClass = BaseRepositoryImpl.class,
        includeFilters = @Filter(type = FilterType.ASSIGNABLE_TYPE, classes = DocHeaderRepository.class))
class DocHeaderCarrierByContractIT {

    @SpringBootConfiguration
    static class TestApp { }

    @Autowired JdbcTemplate jdbc;
    @Autowired DocHeaderRepository repository;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM DOC_ATTR");
        jdbc.update("DELETE FROM DOC_HEADER");
        jdbc.update("DELETE FROM DOC_FIELD_RULE");
        jdbc.update("DELETE FROM DOC_TYPE_FIELD");
        jdbc.update("DELETE FROM DOC_TYPE");
        // QLCL là loại có luật QUALITY_POLICY
        jdbc.update("INSERT INTO DOC_TYPE (DOC_TYPE_ID,DOC_TYPE_CODE,NAME,REQUIRE_APPROVAL,STOCK_EFFECT,STATUS) VALUES (1,'QLCL','q',0,'NONE',1)");
        jdbc.update("INSERT INTO DOC_TYPE (DOC_TYPE_ID,DOC_TYPE_CODE,NAME,REQUIRE_APPROVAL,STOCK_EFFECT,STATUS) VALUES (2,'LNK','l',0,'NONE',1)");
        jdbc.update("INSERT INTO DOC_TYPE_FIELD (DOC_TYPE_FIELD_ID,DOC_TYPE_ID,FIELD_KEY,SORT_ORDER,WIDGET,CLEAR_ON_PARENT_CHANGE,STATUS) VALUES (1,1,'DOC_NO',1,'TEXT',0,1)");
        jdbc.update("INSERT INTO DOC_FIELD_RULE (DOC_FIELD_RULE_ID,DOC_TYPE_FIELD_ID,RULE_KIND,RULE_PARAM,MSG_KEY,SEVERITY,STATUS) VALUES (1,1,'QUALITY_POLICY','{}','m','ERROR',1)");
        header(1, "P", 1, "HD-1", "LNK", "IMPORT");     // cột đầu phiếu
        header(2, "P", 1, null, "LNK", "IMPORT");       // qua DOC_ATTR
        header(3, "P", 0, null, "LNK", "IMPORT");       // xoá mềm, có attr
        header(4, null, 1, null, "LNK", "IMPORT");      // không mang luồng, có attr
        header(5, "P", 1, null, "LNK", "IMPORT");       // hợp đồng khác
        header(6, "X", 1, null, "LNK", "EXPORT");       // khác chiều
        header(7, "H", 1, null, "QLCL", "IMPORT");      // loại QLCL (có QUALITY_POLICY)
        attr(2, "CONTRACT_NO", "HD-1");
        attr(3, "CONTRACT_NO", "HD-1");
        attr(4, "CONTRACT_NO", "HD-1");
        attr(5, "CONTRACT_NO", "HD-2");
        attr(5, "OTHER_KEY", "HD-1");   // khoá khác không được tính
        attr(6, "CONTRACT_NO", "HD-1");
        attr(7, "CONTRACT_NO", "HD-1");
    }

    @Test
    void cotTraRieng_vaDocAttrChiLayCungChieuKhongQlcl() {
        assertThat(repository.findByContractNoAndProcessKeyIsNotNullOrderByDocHeaderIdDesc("HD-1"))
                .extracting(DocHeader::getDocHeaderId).containsExactly(1L);
        assertThat(repository.findActiveCarriersByContractNoInAttr("HD-1", "IMPORT"))
                .extracting(DocHeader::getDocHeaderId).containsExactly(2L);
        assertThat(repository.findActiveCarriersByContractNoInAttr("HD-1", "EXPORT"))
                .extracting(DocHeader::getDocHeaderId).containsExactly(6L);
    }

    @Test
    void khongKhop_rong() {
        assertThat(repository.findActiveCarriersByContractNoInAttr("KHONG-CO", "IMPORT")).isEmpty();
    }

    private void header(long id, String processKey, int status, String contractNo, String type, String direction) {
        jdbc.update("INSERT INTO DOC_HEADER (DOC_HEADER_ID,DOC_TYPE_CODE,DOC_NO,DIRECTION,APPROVAL_STATUS,STATUS,PROCESS_KEY,CONTRACT_NO)"
                + " VALUES (?,?,?,?,'DaDuyet',?,?,?)", id, type, "DOC-" + id, direction, status, processKey, contractNo);
    }

    private void attr(long header, String key, String value) {
        jdbc.update("INSERT INTO DOC_ATTR (DOC_ATTR_ID,DOC_HEADER_ID,FIELD_KEY,VALUE) VALUES (?,?,?,?)",
                header * 10 + key.length(), header, key, value);
    }
}
