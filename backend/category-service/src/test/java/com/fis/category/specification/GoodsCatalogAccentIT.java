package com.fis.category.specification;

import com.fis.category.entity.GoodsAttribute;
import com.fis.category.entity.GoodsCategory;
import com.fis.category.entity.GoodsCategoryMinistry;
import com.fis.category.repository.GoodsAttributeRepository;
import com.fis.category.repository.GoodsCategoryRepository;
import com.fis.data.repository.impl.BaseRepositoryImpl;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chạy <b>thật</b> truy vấn tìm kiếm bỏ dấu của Danh mục loại hàng hoá và Danh mục thuộc tính
 * hàng hoá trên CSDL nhúng.
 *
 * <p>Phần mà test mock <b>không chạm tới được</b>: tên field trong {@code root.get("...")} có đúng
 * không, và Hibernate có dựng nổi {@code TRANSLATE} trên đúng những entity này không. Sai tên field
 * thì <b>biên dịch vẫn qua</b>, chỉ chết lúc chạy.</p>
 *
 * <p><b>Giới hạn:</b> chạy trên H2 chứ không phải Oracle 19c.</p>
 *
 * @since 23/09/2026
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:goods_accent;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
})
@EntityScan(basePackageClasses = { GoodsCategory.class, GoodsAttribute.class, GoodsCategoryMinistry.class })
@EnableJpaRepositories(
        basePackages = "com.fis.category.repository",
        repositoryBaseClass = BaseRepositoryImpl.class
)
class GoodsCatalogAccentIT {

    @Autowired
    private GoodsCategoryRepository categoryRepository;

    @Autowired
    private GoodsAttributeRepository attributeRepository;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void seed() {
        categoryRepository.deleteAll();
        attributeRepository.deleteAll();

        categoryRepository.saveAll(List.of(
                goodsCategory("LT01", "Lương thực"),
                goodsCategory("VT01", "Vật tư - Thiết bị"),
                goodsCategory("DK01", "Đường kính trắng")));

        attributeRepository.saveAll(List.of(
                goodsAttribute("DOAM", "Độ ẩm"),
                goodsAttribute("TLTAP", "Tỷ lệ tạp chất"),
                goodsAttribute("DUONGK", "Đường kính hạt")));

        categoryRepository.flush();
        attributeRepository.flush();
    }

    private static GoodsCategory goodsCategory(String code, String name) {
        GoodsCategory c = new GoodsCategory();
        c.setCategoryCode(code);
        c.setCategoryName(name);
        c.setStatus(1);
        return c;
    }

    private static GoodsAttribute goodsAttribute(String code, String name) {
        GoodsAttribute a = new GoodsAttribute();
        a.setAttributeCode(code);
        a.setAttributeName(name);
        a.setStatus(1);
        return a;
    }

    // ----- Danh mục loại hàng hoá -------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = { "luong thuc", "Lương thực", "LƯƠNG THỰC", "LUONG THUC", "luong" })
    @DisplayName("loại hàng hoá — tìm nhanh: gõ có dấu lẫn không dấu đều ra 'Lương thực'")
    void loaiHang_timNhanh_coDauLanKhongDau(String keyword) {
        assertThat(categoryRepository.findAll(GoodsCategorySpecification.hasKeyword(keyword)))
                .extracting(GoodsCategory::getCategoryName).containsExactly("Lương thực");
    }

    @Test
    @DisplayName("loại hàng hoá — chữ đ: 'duong kinh' ra 'Đường kính trắng'")
    void loaiHang_chuD() {
        assertThat(categoryRepository.findAll(GoodsCategorySpecification.hasKeyword("duong kinh")))
                .extracting(GoodsCategory::getCategoryCode).containsExactly("DK01");
    }

    @Test
    @DisplayName("loại hàng hoá — lọc nâng cao theo Tên cũng bỏ dấu")
    void loaiHang_hasCategoryName_boDau() {
        assertThat(categoryRepository.findAll(GoodsCategorySpecification.hasCategoryName("vat tu")))
                .extracting(GoodsCategory::getCategoryCode).containsExactly("VT01");
    }

    @Test
    @DisplayName("loại hàng hoá — lọc nâng cao theo Mã vẫn chạy")
    void loaiHang_hasCategoryCode() {
        assertThat(categoryRepository.findAll(GoodsCategorySpecification.hasCategoryCode("lt0")))
                .extracting(GoodsCategory::getCategoryCode).containsExactly("LT01");
    }

    @Test
    @DisplayName("loại hàng hoá — lọc theo Bộ/ngành qua subquery vẫn dựng được với TRANSLATE")
    void loaiHang_hasMinistryCode_subquery() {
        Long ltId = categoryRepository.findAll(GoodsCategorySpecification.hasCategoryCode("LT01"))
                .get(0).getId();
        GoodsCategoryMinistry m = new GoodsCategoryMinistry();
        m.setGoodsCategoryId(ltId);
        m.setMinistryCode("BTC");
        entityManager.persist(m);
        entityManager.flush();

        assertThat(categoryRepository.findAll(GoodsCategorySpecification.hasMinistryCode("btc")))
                .extracting(GoodsCategory::getCategoryCode).containsExactly("LT01");
    }

    @Test
    @DisplayName("loại hàng hoá — từ khoá rỗng thì không lọc, ra đủ 3 dòng")
    void loaiHang_rong_raHet() {
        assertThat(categoryRepository.findAll(GoodsCategorySpecification.hasKeyword("  "))).hasSize(3);
    }

    // ----- Danh mục thuộc tính hàng hoá --------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = { "do am", "Độ ẩm", "ĐỘ ẨM", "DO AM" })
    @DisplayName("thuộc tính — tìm nhanh: gõ có dấu lẫn không dấu đều ra 'Độ ẩm'")
    void thuocTinh_timNhanh_coDauLanKhongDau(String keyword) {
        assertThat(attributeRepository.findAll(GoodsAttributeSpecification.hasKeyword(keyword)))
                .extracting(GoodsAttribute::getAttributeName).containsExactly("Độ ẩm");
    }

    @Test
    @DisplayName("thuộc tính — 'ty le tap' ra 'Tỷ lệ tạp chất'")
    void thuocTinh_nhieuDauTrongMotTu() {
        assertThat(attributeRepository.findAll(GoodsAttributeSpecification.hasKeyword("ty le tap")))
                .extracting(GoodsAttribute::getAttributeCode).containsExactly("TLTAP");
    }

    @Test
    @DisplayName("thuộc tính — lọc nâng cao theo Tên cũng bỏ dấu")
    void thuocTinh_hasName_boDau() {
        assertThat(attributeRepository.findAll(GoodsAttributeSpecification.hasName("duong kinh")))
                .extracting(GoodsAttribute::getAttributeCode).containsExactly("DUONGK");
    }

    @Test
    @DisplayName("thuộc tính — lọc nâng cao theo Mã vẫn chạy")
    void thuocTinh_hasCode() {
        assertThat(attributeRepository.findAll(GoodsAttributeSpecification.hasCode("doam")))
                .extracting(GoodsAttribute::getAttributeCode).containsExactly("DOAM");
    }

    @Test
    @DisplayName("thuộc tính — từ khoá không khớp thì ra rỗng, không phải ra hết")
    void thuocTinh_khongKhop() {
        assertThat(attributeRepository.findAll(GoodsAttributeSpecification.hasKeyword("zzzkhongco")))
                .isEmpty();
    }
}
