package com.business.common.specification;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fis.data.repository.impl.BaseRepositoryImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chạy <b>thật</b> câu truy vấn tìm nhanh bỏ dấu trên CSDL nhúng.
 *
 * <p>Phần mà {@code ApDomainSpecificationKeywordTest} (mock Criteria) <b>không chạm tới được</b>:
 * Hibernate có dựng nổi {@code cb.function("TRANSLATE", ...)} thành SQL hay không. Tên hàm này
 * không nằm trong bộ hàm Hibernate đăng ký sẵn — nếu Hibernate từ chối, lỗi chỉ lộ ra lúc
 * <b>chạy</b>, không phải lúc biên dịch, và unit test mock sẽ vẫn xanh.</p>
 *
 * <p><b>Giới hạn:</b> chạy trên H2 chứ không phải Oracle. Test này chứng minh Hibernate dựng được
 * câu lệnh và ngữ nghĩa {@code TRANSLATE} là đúng; nó <b>không</b> thay được một lượt chạy thử trên
 * Oracle 19c thật.</p>
 *
 * @since 23/09/2026
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        // NON_KEYWORDS=VALUE: cột AP_DOMAIN.VALUE hợp lệ trên Oracle nhưng VALUE là TỪ KHOÁ DÀNH
        // RIÊNG của H2 — không gỡ thì H2 không select nổi entity, lỗi bung ra trước khi chạm tới
        // TRANSLATE và dễ bị đọc nhầm thành "TRANSLATE không dùng được".
        "spring.datasource.url=jdbc:h2:mem:apdomain_accent;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
})
@EntityScan(basePackages = "com.business.common.entity")
@EnableJpaRepositories(
        basePackages = "com.business.common.repository",
        repositoryBaseClass = BaseRepositoryImpl.class
)
class ApDomainSpecificationAccentIT {

    @Autowired
    private ApDomainRepository repository;

    @BeforeEach
    void seed() {
        repository.deleteAll();
        repository.saveAll(List.of(
                apDomain("GOODS_CLASS", "LT", "Lương thực", "Gạo, thóc"),
                apDomain("GOODS_CLASS", "VTTB", "Vật tư - Thiết bị", "Máy móc"),
                apDomain("CATSTATUS", "DKT", "Đường kính trắng", "Đợt 1")));
        repository.flush();
    }

    private static ApDomain apDomain(String type, String code, String name, String value) {
        return ApDomain.builder().type(type).code(code).name(name).value(value).status(1).build();
    }

    @ParameterizedTest
    @ValueSource(strings = { "luong thuc", "Lương thực", "LƯƠNG THỰC", "LUONG THUC", "luong", "Lương" })
    @DisplayName("gõ có dấu lẫn không dấu, hoa lẫn thường, đều ra 'Lương thực'")
    void timNhanh_coDauLanKhongDau(String keyword) {
        List<ApDomain> ketQua = repository.findAll(ApDomainSpecification.hasKeyword(keyword));

        assertThat(ketQua).extracting(ApDomain::getName).containsExactly("Lương thực");
    }

    @Test
    @DisplayName("chữ đ bỏ dấu thành d — 'duong kinh' ra 'Đường kính trắng'")
    void timNhanh_chuD() {
        assertThat(repository.findAll(ApDomainSpecification.hasKeyword("duong kinh")))
                .extracting(ApDomain::getName).containsExactly("Đường kính trắng");
    }

    @Test
    @DisplayName("tìm nhanh quét cả cột VALUE, không chỉ mã và tên")
    void timNhanh_quetCaCotValue() {
        assertThat(repository.findAll(ApDomainSpecification.hasKeyword("may moc")))
                .extracting(ApDomain::getCode).containsExactly("VTTB");
    }

    @Test
    @DisplayName("tìm nhanh quét cả cột TYPE")
    void timNhanh_quetCaCotType() {
        assertThat(repository.findAll(ApDomainSpecification.hasKeyword("catstatus")))
                .extracting(ApDomain::getCode).containsExactly("DKT");
    }

    @Test
    @DisplayName("lọc nâng cao theo Tên cũng bỏ dấu")
    void locNangCao_hasName_boDau() {
        assertThat(repository.findAll(ApDomainSpecification.hasName("vat tu")))
                .extracting(ApDomain::getCode).containsExactly("VTTB");
    }

    @Test
    @DisplayName("từ khoá không khớp gì thì ra rỗng, không phải ra hết")
    void timNhanh_khongKhop() {
        assertThat(repository.findAll(ApDomainSpecification.hasKeyword("zzzkhongcogi"))).isEmpty();
    }

    @Test
    @DisplayName("từ khoá rỗng thì không lọc — ra đủ 3 dòng")
    void timNhanh_rong_raHet() {
        assertThat(repository.findAll(ApDomainSpecification.hasKeyword("  "))).hasSize(3);
    }

    @Test
    @DisplayName("cột NULL không làm mất dòng khác — TRANSLATE(NULL) = NULL, vế OR còn lại vẫn khớp")
    void timNhanh_cotNull() {
        repository.save(apDomain("GOODS_CLASS", "NULLV", "Hàng không rõ", null));
        repository.flush();

        assertThat(repository.findAll(ApDomainSpecification.hasKeyword("hang khong ro")))
                .extracting(ApDomain::getCode).containsExactly("NULLV");
    }

    @Test
    @DisplayName("tìm nhanh ký tự '%' chỉ ra bản ghi chứa '%' thực sự, không trả về toàn bộ dữ liệu")
    void timNhanh_kyTuPhanTram() {
        // Hiện tại seed có 3 dòng không chứa '%' -> tìm '%' phải ra rỗng
        assertThat(repository.findAll(ApDomainSpecification.hasKeyword("%"))).isEmpty();

        // Thêm bản ghi chứa '%'
        repository.save(apDomain("TEST_PCT", "PCT", "Độ ẩm 14%", "Hao hụt 2%"));
        repository.flush();

        // Tìm '%' chỉ ra bản ghi vừa thêm
        assertThat(repository.findAll(ApDomainSpecification.hasKeyword("%")))
                .extracting(ApDomain::getCode).containsExactly("PCT");
    }

    @Test
    @DisplayName("tìm nhanh ký tự '_' chỉ ra bản ghi chứa '_' thực sự, không coi là wildcard 1 ký tự")
    void timNhanh_kyTuGachDuoi() {
        // Seed có 2 dòng type='GOODS_CLASS' chứa '_'; dòng CATSTATUS (DKT) không chứa '_' ở bất kỳ cột nào
        List<ApDomain> truocKhiThem = repository.findAll(ApDomainSpecification.hasKeyword("_"));
        assertThat(truocKhiThem).extracting(ApDomain::getCode).containsExactlyInAnyOrder("LT", "VTTB");
        assertThat(truocKhiThem).extracting(ApDomain::getCode).doesNotContain("DKT");

        // Thêm bản ghi chứa '_' ở code
        repository.save(apDomain("TEST_TYPE", "UND_CODE", "Chỉ tiêu 1", "Giá trị 2"));
        repository.flush();

        // Tìm '_' chỉ ra đúng các bản ghi thực sự chứa '_' (LT, VTTB, UND_CODE), không có DKT
        List<ApDomain> sauKhiThem = repository.findAll(ApDomainSpecification.hasKeyword("_"));
        assertThat(sauKhiThem).extracting(ApDomain::getCode).containsExactlyInAnyOrder("LT", "VTTB", "UND_CODE");
        assertThat(sauKhiThem).extracting(ApDomain::getCode).doesNotContain("DKT");
    }

    @Test
    @DisplayName("tìm nhanh AND được với lọc nâng cao, nhóm OR phải nằm trong ngoặc")
    void timNhanh_ghepVoiLocNangCao() {
        Specification<ApDomain> spec = ApDomainSpecification.hasType("goods_class")
                .and(ApDomainSpecification.hasKeyword("luong"));

        assertThat(repository.findAll(spec)).extracting(ApDomain::getCode).containsExactly("LT");
    }
}
