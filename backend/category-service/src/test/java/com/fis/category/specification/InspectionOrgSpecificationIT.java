package com.fis.category.specification;

import com.fis.category.entity.InspectionOrg;
import com.fis.category.entity.InspectionOrgType;
import com.fis.category.repository.InspectionOrgRepository;
import com.fis.category.repository.InspectionOrgTypeRepository;
import com.fis.data.repository.impl.BaseRepositoryImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chạy <b>thật</b> các Specification của Tổ chức đánh giá sự phù hợp trên CSDL nhúng: tên property trong
 * {@code root.get("...")} có đúng không, subquery bảng con, biên khoảng ngày, tìm bỏ dấu.
 *
 * <p><b>Giới hạn:</b> chạy trên H2 chứ không phải Oracle 19c — chỉ kiểm tên field và logic điều kiện,
 * không kiểm cú pháp SQL riêng của Oracle.</p>
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:inspection_org_spec;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
})
// Quét theo package của các entity này; SyncUser (common) vì WfSignerRepository nằm trong package repository quét bên dưới.
@EntityScan(basePackageClasses = { InspectionOrg.class, InspectionOrgType.class,
        com.business.common.entity.SyncUser.class })
@EnableJpaRepositories(
        basePackages = "com.fis.category.repository",
        repositoryBaseClass = BaseRepositoryImpl.class
)
class InspectionOrgSpecificationIT {

    @Autowired
    private InspectionOrgRepository repo;

    @Autowired
    private InspectionOrgTypeRepository typeRepo;

    private InspectionOrg vinacontrol;
    private InspectionOrg quatest;
    private InspectionOrg sgsInactive;

    @BeforeEach
    void seed() {
        typeRepo.deleteAll();
        repo.deleteAll();

        vinacontrol = repo.save(org("0100108456", "Công ty CP Giám định Vinacontrol", "Vinacontrol", "Nguyễn Văn Hùng",
                "Hải Phòng", "Phường Ngô Quyền", LocalDate.of(2022, 1, 15), LocalDate.of(2027, 1, 14), 1,
                LocalDateTime.of(2026, 10, 12, 23, 30)));
        quatest = repo.save(org("0100233488", "Trung tâm Kỹ thuật Tiêu chuẩn Đo lường Chất lượng 1", "QUATEST 1",
                "Lê Quang Minh", "Hà Nội", "Phường Cầu Giấy", LocalDate.of(2021, 6, 10), null, 1,
                LocalDateTime.of(2026, 10, 13, 0, 0)));
        sgsInactive = repo.save(org("0101245678", "Công ty TNHH SGS Việt Nam", "SGS Việt Nam", "Nguyễn Thị Lan",
                "Hà Nội", "Phường Hoàn Kiếm", LocalDate.of(2023, 4, 12), LocalDate.of(2028, 4, 11), 0,
                LocalDateTime.of(2026, 10, 1, 9, 0)));

        typeRepo.saveAll(List.of(
                type(vinacontrol, "GiamDinh", 1), type(vinacontrol, "ThuNghiem", 2),
                type(quatest, "ThuNghiem", 1), type(quatest, "HieuChuan", 2),
                type(sgsInactive, "GiamDinh", 1)));
        repo.flush();
        typeRepo.flush();
    }

    private static InspectionOrg org(String taxCode, String name, String shortName, String representative,
                                     String province, String ward, LocalDate effective, LocalDate expiry,
                                     int status, LocalDateTime updatedAt) {
        InspectionOrg o = new InspectionOrg();
        o.setTaxCode(taxCode);
        o.setName(name);
        o.setShortName(shortName);
        o.setRepresentative(representative);
        o.setRepresentativeIdNo("001087012345");
        o.setProvince(province);
        o.setWard(ward);
        o.setAddress("Địa chỉ");
        o.setPhone("024.3825.1234");
        o.setRegistrationNo("1024/GCN-TĐC");
        o.setRegistrationEffectiveDate(effective);
        o.setRegistrationExpiryDate(expiry);
        o.setFoundedDate(LocalDate.of(1990, 1, 1));
        o.setStatus(status);
        o.setUpdatedAt(updatedAt);
        return o;
    }

    private static InspectionOrgType type(InspectionOrg org, String code, int order) {
        return InspectionOrgType.builder().inspectionOrgId(org.getId()).orgType(code).sortOrder(order).build();
    }

    private List<String> taxCodes(Specification<InspectionOrg> spec) {
        return repo.findAll(spec).stream().map(InspectionOrg::getTaxCode).sorted().toList();
    }

    @Test
    @DisplayName("Tìm nhanh bỏ dấu: khớp Mã số thuế, Tên tổ chức hoặc Tên viết tắt (OR)")
    void keyword_matchesTaxCodeNameOrShortName_accentInsensitive() {
        assertThat(taxCodes(InspectionOrgSpecification.hasKeyword("giam dinh"))).containsExactly("0100108456");
        assertThat(taxCodes(InspectionOrgSpecification.hasKeyword("VINACONTROL"))).containsExactly("0100108456");
        assertThat(taxCodes(InspectionOrgSpecification.hasKeyword("0100233488"))).containsExactly("0100233488");
        assertThat(taxCodes(InspectionOrgSpecification.hasKeyword("quatest"))).containsExactly("0100233488");
        assertThat(taxCodes(InspectionOrgSpecification.hasKeyword("Việt Nam"))).containsExactly("0101245678");
        assertThat(taxCodes(InspectionOrgSpecification.hasKeyword("  "))).hasSize(3);
        assertThat(taxCodes(InspectionOrgSpecification.hasKeyword(null))).hasSize(3);
        assertThat(taxCodes(InspectionOrgSpecification.hasKeyword("khong co"))).isEmpty();
    }

    @Test
    @DisplayName("Lọc text bỏ dấu trên Người đại diện, Số văn bản; Tỉnh/Phường khớp chính xác")
    void textFilters() {
        assertThat(taxCodes(InspectionOrgSpecification.containsText("representative", "nguyen van")))
                .containsExactly("0100108456");
        assertThat(taxCodes(InspectionOrgSpecification.containsText("registrationNo", "gcn-tđc"))).hasSize(3);
        assertThat(taxCodes(InspectionOrgSpecification.equalsText("province", "Hà Nội")))
                .containsExactly("0100233488", "0101245678");
        assertThat(taxCodes(InspectionOrgSpecification.equalsText("province", "Ha Noi"))).isEmpty();
        assertThat(taxCodes(InspectionOrgSpecification.equalsText("ward", "Phường Cầu Giấy")))
                .containsExactly("0100233488");
    }

    @Test
    @DisplayName("Lọc Loại tổ chức: khớp khi tổ chức CHỨA loại đã chọn (subquery bảng con)")
    void orgTypeFilter_usesChildTable() {
        assertThat(taxCodes(InspectionOrgSpecification.hasOrgType("ThuNghiem")))
                .containsExactly("0100108456", "0100233488");
        assertThat(taxCodes(InspectionOrgSpecification.hasOrgType("GiamDinh")))
                .containsExactly("0100108456", "0101245678");
        assertThat(taxCodes(InspectionOrgSpecification.hasOrgType("HieuChuan"))).containsExactly("0100233488");
        assertThat(taxCodes(InspectionOrgSpecification.hasOrgType("KiemDinh"))).isEmpty();
        assertThat(taxCodes(InspectionOrgSpecification.hasOrgType(""))).hasSize(3);
    }

    @Test
    void statusFilter() {
        assertThat(taxCodes(InspectionOrgSpecification.hasStatus(1))).containsExactly("0100108456", "0100233488");
        assertThat(taxCodes(InspectionOrgSpecification.hasStatus(0))).containsExactly("0101245678");
        assertThat(taxCodes(InspectionOrgSpecification.hasStatus(null))).hasSize(3);
    }

    @Test
    @DisplayName("Khoảng ngày hiệu lực: biên đóng, được lọc một phía; bản ghi không có ngày hết hiệu lực bị loại khi lọc")
    void dateRanges() {
        assertThat(taxCodes(InspectionOrgSpecification.dateBetween("registrationEffectiveDate",
                LocalDate.of(2022, 1, 15), LocalDate.of(2023, 4, 12)))).containsExactly("0100108456", "0101245678");
        assertThat(taxCodes(InspectionOrgSpecification.dateBetween("registrationEffectiveDate",
                LocalDate.of(2022, 1, 16), null))).containsExactly("0101245678");
        assertThat(taxCodes(InspectionOrgSpecification.dateBetween("registrationEffectiveDate",
                null, LocalDate.of(2021, 6, 10)))).containsExactly("0100233488");
        assertThat(taxCodes(InspectionOrgSpecification.dateBetween("registrationExpiryDate",
                LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1)))).containsExactly("0100108456", "0101245678");
        assertThat(taxCodes(InspectionOrgSpecification.dateBetween("foundedDate", null, null))).hasSize(3);
    }

    @Test
    @DisplayName("Khoảng Ngày cập nhật: gồm cả ngày cuối (đến hết 23:59), loại 00:00 ngày kế tiếp")
    void updatedBetween_includesWholeLastDay() {
        assertThat(taxCodes(InspectionOrgSpecification.updatedBetween(
                LocalDate.of(2026, 10, 12), LocalDate.of(2026, 10, 12)))).containsExactly("0100108456");
        assertThat(taxCodes(InspectionOrgSpecification.updatedBetween(
                LocalDate.of(2026, 10, 12), LocalDate.of(2026, 10, 13)))).containsExactly("0100108456", "0100233488");
        assertThat(taxCodes(InspectionOrgSpecification.updatedBetween(LocalDate.of(2026, 10, 13), null)))
                .containsExactly("0100233488");
        assertThat(taxCodes(InspectionOrgSpecification.updatedBetween(null, LocalDate.of(2026, 10, 1))))
                .containsExactly("0101245678");
        assertThat(taxCodes(InspectionOrgSpecification.updatedBetween(null, null))).hasSize(3);
    }

    @Test
    @DisplayName("Các điều kiện ghép AND")
    void combinedFilters() {
        Specification<InspectionOrg> spec = InspectionOrgSpecification.hasKeyword("giam dinh")
                .and(InspectionOrgSpecification.hasOrgType("ThuNghiem"))
                .and(InspectionOrgSpecification.equalsText("province", "Hải Phòng"))
                .and(InspectionOrgSpecification.hasStatus(1));
        assertThat(taxCodes(spec)).containsExactly("0100108456");

        // Tên SGS không chứa "giám định" (dù có loại Giám định ở bảng con) nên ghép với Hết hiệu lực phải rỗng.
        assertThat(taxCodes(InspectionOrgSpecification.hasKeyword("giam dinh")
                .and(InspectionOrgSpecification.hasStatus(0)))).isEmpty();
    }
}
