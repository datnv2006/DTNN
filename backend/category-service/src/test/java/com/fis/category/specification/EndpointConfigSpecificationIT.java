package com.fis.category.specification;

import com.fis.data.repository.impl.BaseRepositoryImpl;
import com.fis.integration.entity.ItgEndpoint;
import com.fis.integration.repository.ItgEndpointRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chạy <b>thật</b> bộ lọc từ khóa của màn Cấu hình API (Điểm kết nối) trên CSDL nhúng.
 *
 * <p>Ký tự đại diện của LIKE ({@code %}, {@code _}) phải được hiểu là ký tự thường: gõ {@code %}
 * chỉ ra điểm có chứa đúng ký tự {@code %}, không phải toàn bộ danh sách. Test mock không thấy được
 * lỗi này vì câu LIKE chỉ được Hibernate/DB diễn giải lúc chạy.</p>
 *
 * <p>Tìm <b>không phân biệt dấu tiếng Việt</b> theo chuẩn {@code UnaccentedLike} của các màn danh mục
 * khác: gõ {@code danh sach} ra {@code Danh sách kho} và ngược lại.</p>
 *
 * <p><b>Giới hạn:</b> chạy trên H2 chứ không phải Oracle 19c.</p>
 *
 * @since 07/10/2026
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:endpoint_config;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
})
@EntityScan(basePackageClasses = ItgEndpoint.class)
@EnableJpaRepositories(
        basePackageClasses = ItgEndpointRepository.class,
        repositoryBaseClass = BaseRepositoryImpl.class
)
class EndpointConfigSpecificationIT {

    @Autowired
    private ItgEndpointRepository repository;

    @BeforeEach
    void seed() {
        repository.deleteAll();
        repository.saveAll(List.of(
                // mã có dấu gạch dưới
                endpoint("API_WAREHOUSE_LOOKUP", "Danh sách kho", "http://category-service/warehouse"),
                // tên có dấu phần trăm
                endpoint("GOODSLOOKUP", "Giảm giá 50%", "http://goods-service"),
                // không có ký tự đặc biệt nào
                endpoint("QLVBSEND", "Gui van ban", "http://qlvb.local")));
        repository.flush();
    }

    private ItgEndpoint endpoint(String code, String name, String baseUrl) {
        return ItgEndpoint.builder()
                .code(code).name(name).baseUrl(baseUrl)
                .httpMethod("GET").endpointType("EXTERNAL_SEND").active(1)
                .build();
    }

    private List<String> codesByKeyword(String keyword) {
        return repository.findAll(EndpointConfigSpecification.hasKeyword(keyword)).stream()
                .map(ItgEndpoint::getCode).sorted().toList();
    }

    @Test
    @DisplayName("Từ khóa '%' chỉ ra điểm có chứa ký tự '%', không trả toàn bộ danh sách")
    void percentIsLiteral() {
        assertThat(codesByKeyword("%")).containsExactly("GOODSLOOKUP");
    }

    @Test
    @DisplayName("Từ khóa '_' chỉ ra điểm có chứa ký tự '_', không khớp mọi chuỗi 1 ký tự")
    void underscoreIsLiteral() {
        assertThat(codesByKeyword("_")).containsExactly("API_WAREHOUSE_LOOKUP");
    }

    @Test
    @DisplayName("Ký tự escape '\\' cũng là ký tự thường")
    void backslashIsLiteral() {
        assertThat(codesByKeyword("\\")).isEmpty();
    }

    @Test
    @DisplayName("Không có điểm nào chứa ký tự đó thì danh sách rỗng (để màn hiện 'Không có dữ liệu')")
    void noMatchIsEmpty() {
        assertThat(codesByKeyword("#")).isEmpty();
    }

    @Test
    @DisplayName("Tìm thường vẫn khớp chứa, không phân biệt hoa thường, quét cả Mã + Tên + Địa chỉ gốc")
    void normalKeywordStillWorks() {
        assertThat(codesByKeyword("lookup")).containsExactly("API_WAREHOUSE_LOOKUP", "GOODSLOOKUP");
        assertThat(codesByKeyword("gui van")).containsExactly("QLVBSEND");
        assertThat(codesByKeyword("category-service")).containsExactly("API_WAREHOUSE_LOOKUP");
    }

    @Test
    @DisplayName("Từ khóa trống thì không lọc")
    void blankKeywordMatchesAll() {
        assertThat(codesByKeyword("  ")).hasSize(3);
        assertThat(codesByKeyword(null)).hasSize(3);
    }

    @Test
    @DisplayName("Ô lọc theo Mã và theo Tên cũng không bị ký tự đại diện đánh lừa")
    void codeAndNameFiltersEscapeToo() {
        assertThat(repository.findAll(EndpointConfigSpecification.hasCode("%"))).isEmpty();
        assertThat(repository.findAll(EndpointConfigSpecification.hasCode("_"))).extracting(ItgEndpoint::getCode)
                .containsExactly("API_WAREHOUSE_LOOKUP");
        assertThat(repository.findAll(EndpointConfigSpecification.hasName("%"))).extracting(ItgEndpoint::getCode)
                .containsExactly("GOODSLOOKUP");
    }

    @Test
    @DisplayName("Gõ KHÔNG DẤU vẫn ra bản ghi CÓ DẤU: 'danh sach' → 'Danh sách kho' (lỗi tester: lọc không dấu ra rỗng)")
    void unaccentedKeywordMatchesAccentedName() {
        assertThat(codesByKeyword("danh sach")).containsExactly("API_WAREHOUSE_LOOKUP");
        assertThat(codesByKeyword("GIAM GIA")).containsExactly("GOODSLOOKUP");
    }

    @Test
    @DisplayName("Gõ CÓ DẤU vẫn ra bản ghi lưu KHÔNG DẤU: 'Gửi văn bản' → 'Gui van ban' — một điều kiện phủ cả hai chiều")
    void accentedKeywordMatchesUnaccentedName() {
        assertThat(codesByKeyword("Gửi văn bản")).containsExactly("QLVBSEND");
        assertThat(codesByKeyword("Danh sách")).containsExactly("API_WAREHOUSE_LOOKUP");
    }

    @Test
    @DisplayName("Chữ 'đ' không phân rã Unicode nhưng vẫn khớp 'd': 'dong bo' ↔ 'Đồng bộ danh mục'")
    void dWithStrokeFoldsToD() {
        repository.saveAndFlush(endpoint("DONGBO", "Đồng bộ danh mục", "http://sync.local"));

        assertThat(codesByKeyword("dong bo")).containsExactly("DONGBO");
        assertThat(codesByKeyword("ĐỒNG BỘ")).containsExactly("DONGBO");
    }

    @Test
    @DisplayName("Ô lọc theo Tên cũng bỏ dấu; ký tự đại diện vẫn là ký tự thường sau khi chuẩn hoá")
    void nameFilterIsAccentInsensitiveAndStillEscapes() {
        assertThat(repository.findAll(EndpointConfigSpecification.hasName("danh sach"))).extracting(ItgEndpoint::getCode)
                .containsExactly("API_WAREHOUSE_LOOKUP");
        assertThat(repository.findAll(EndpointConfigSpecification.hasName("giam gia 50%"))).extracting(ItgEndpoint::getCode)
                .containsExactly("GOODSLOOKUP");
        assertThat(repository.findAll(EndpointConfigSpecification.hasName("giam gia 5%"))).isEmpty();
    }
}
