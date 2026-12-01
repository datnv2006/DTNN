package com.fis.inventory.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fis.core.exception.BadRequestException;
import com.fis.inventory.dto.MinistryOptionDto;
import com.fis.inventory.repository.GoodsCategoryMinistryRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.service.MinistryQualityCheckCatalogService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Chiều của hình thức Bộ/Ngành + phân hệ Sổ bảo quản đọc từ AP_DOMAIN (không còn tiền tố / mã trong code). */
class ConfigDrivenCatalogTest {

    private static ApDomain method(String code) {
        return ApDomain.builder().type("METHOD").code(code).name(code + " name").status(1).build();
    }

    private MinistryCatalogServiceImpl catalog(TestCatalogs.FakeApDomain directions, ApDomain... methods) {
        ApDomainRepository repository = mock(ApDomainRepository.class);
        when(repository.findByTypeActive("METHOD")).thenReturn(List.of(methods));
        return new MinistryCatalogServiceImpl(repository, mock(GoodsCategoryMinistryRepository.class),
                mock(GoodsCategoryRepository.class), mock(GoodsRepository.class),
                mock(MinistryQualityCheckCatalogService.class), TestMessages.vi(), directions);
    }

    @Test
    void methodsAreFilteredByConfiguredDirectionNotByCodePrefix() {
        var directions = new TestCatalogs.FakeApDomain()
                .add("METHOD_DIRECTION", "NHAP_DTHAU", null, "IMPORT")
                .add("METHOD_DIRECTION", "xuat_ban", null, "EXPORT")
                // mã lệch tiền tố: đặt chiều ở danh mục thì theo danh mục
                .add("METHOD_DIRECTION", "LAY_HANG", null, "export");
        var service = catalog(directions, method("NHAP_DTHAU"), method("XUAT_BAN"), method("LAY_HANG"), method("NHAP_MOI"));

        assertThat(service.getMethods("import")).extracting(MinistryOptionDto::getCode).containsExactly("NHAP_DTHAU");
        assertThat(service.getMethods("EXPORT")).extracting(MinistryOptionDto::getCode)
                .containsExactly("XUAT_BAN", "LAY_HANG");
    }

    @Test
    void methodWithoutDirectionRowBelongsToNoDirection() {
        var service = catalog(new TestCatalogs.FakeApDomain(), method("NHAP_DTHAU"));
        assertThat(service.getMethods("IMPORT")).isEmpty();
    }

    @Test
    void invalidDirectionIsRejected() {
        var service = catalog(TestCatalogs.apDomain());
        assertThatThrownBy(() -> service.getMethods("SIDEWAYS")).isInstanceOf(BadRequestException.class);
    }

    @Test
    void seededDirectionsCoverEveryMethodOnDev() {
        var service = catalog(TestCatalogs.apDomain(), method("NHAP_BHANH"), method("NHAP_SCHUA"), method("XUAT_TLY"),
                method("XUAT_NKH"));
        assertThat(service.getMethods("IMPORT")).extracting(MinistryOptionDto::getCode).containsExactly("NHAP_BHANH", "NHAP_SCHUA");
        assertThat(service.getMethods("EXPORT")).extracting(MinistryOptionDto::getCode).containsExactly("XUAT_TLY", "XUAT_NKH");
    }

    @Test
    void preservationSubsystemFollowsTheCatalogAndDefaultsToQualityCheck() {
        PreservationDocConfig config = TestCatalogs.preservationDocConfig();
        assertThat(config.subsystemOf("BBNTBQ")).isEqualTo("Quy trình kiểm tra kho");
        assertThat(config.subsystemOf(" bbbgk ")).isEqualTo("Quy trình kiểm tra kho");
        assertThat(config.subsystemOf("PKTCL")).isEqualTo("Kiểm tra chất lượng");
        assertThat(config.subsystemOf(null)).isEqualTo("Kiểm tra chất lượng");
        PreservationDocConfig empty = new PreservationDocConfig(TestCatalogs.execConfig(), new TestCatalogs.FakeApDomain());
        assertThat(empty.subsystemOf("BBNTBQ")).as("thiếu danh mục ⇒ mặc định, không đoán").isEqualTo("Kiểm tra chất lượng");
    }

    @Test
    void decisionDocTypesNeverEmptyBecauseOracleRejectsEmptyIn() {
        assertThat(TestCatalogs.preservationDocConfig().decisionDocTypes())
                .containsExactly("QDNH", "QDNHK", "QDNH_TTG", "QDNH_BTC", "QDNK");
        var off = new PreservationDocConfig(new TestCatalogs.FakeExecConfig().set("preservation-decision-doc-types", ""),
                new TestCatalogs.FakeApDomain());
        assertThat(off.decisionDocTypes()).containsExactly("-");
    }
}
