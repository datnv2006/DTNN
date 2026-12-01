package com.fis.category.repository.partner;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Chạy THẬT các câu native SQL của API Liên danh trên H2 chế độ Oracle — phần mà test mock không chạm tới: tên cột,
 * cú pháp UNION/subquery, và luật dựng lô tồn tại ngày T. Dữ liệu: {@code partner/partner-api-data.sql}.
 *
 * <p><b>Giới hạn:</b> H2 chứ không phải Oracle 19c — phải gọi thử trên DEV sau deploy.</p>
 *
 * @since 22/10/2026
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:partner_api_it;MODE=Oracle;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
        "spring.datasource.password=", "spring.jpa.hibernate.ddl-auto=none",
        "spring.sql.init.mode=always", "spring.sql.init.encoding=UTF-8",
        "spring.sql.init.schema-locations=classpath:partner/partner-api-schema.sql",
        "spring.sql.init.data-locations=classpath:partner/partner-api-data.sql",
})
@Import({PartnerCatalogRepository.class, PartnerStockRepository.class, PartnerExportDecisionRepository.class})
class PartnerRepositoryIT {

    @Autowired
    private PartnerStockRepository stockRepository;

    @Autowired
    private PartnerCatalogRepository catalogRepository;

    @Autowired
    private PartnerExportDecisionRepository exportDecisionRepository;

    @Test
    @DisplayName("Tồn theo lô ngày 15/10: lô đã xuất hết SAU ngày đó vẫn còn, dòng HOLD/CANCEL bị bỏ, số dư khởi tạo trừ xuất")
    void lotsAtDateInsideBranch() {
        List<Object[]> rows = stockRepository.lots(Set.of(2L, 3L), "0101", LocalDate.of(2026, 10, 15));

        assertThat(rows).extracting(r -> r[0] + ":" + r[14] + ":" + new BigDecimal(r[8].toString()).stripTrailingZeros()
                        .toPlainString())
                .containsExactlyInAnyOrder("IMPORT:PNK-1:100", "IMPORT:PNK-2:50", "OPENING:null:20");
        Object[] pnk1 = byVoucher(rows, "PNK-1");
        assertThat(pnk1[9]).as("dòng chi tiết đã xoá ⇒ không có giá lô").isNull();
        assertThat(pnk1[10]).as("giá trên dòng hàng của phiếu").hasToString("12000");
        assertThat(pnk1[17]).hasToString("HD-1");
        Object[] pnk2 = byVoucher(rows, "PNK-2");
        assertThat(new BigDecimal(pnk2[9].toString())).isEqualByComparingTo("15000");
        assertThat(pnk2[16]).as("Năm kế hoạch ở trường động").hasToString("2025");
        assertThat(pnk2[18]).as("Số hợp đồng ở trường động").hasToString("HD-2");
        assertThat(pnk2[7]).hasToString("Tấn");
    }

    @Test
    @DisplayName("Tồn theo lô ngày 25/10 mọi kho: lô xuất hết biến mất, lô kho khác hiện ra")
    void lotsAfterFullExport() {
        List<Object[]> rows = stockRepository.lots(null, null, LocalDate.of(2026, 10, 25));

        assertThat(rows).extracting(r -> r[0] + ":" + r[2] + ":" + r[5])
                .containsExactlyInAnyOrder("IMPORT:NK1:0101", "OPENING:NK1:0101", "IMPORT:DK2:0202", "IMPORT:DK2:0202");
        Object[] ministryOpening = rows.stream().filter(r -> r[14] == null && "IMPORT".equals(r[0])
                && new BigDecimal(r[8].toString()).compareTo(new BigDecimal("12")) == 0).findFirst().orElseThrow();
        assertThat(new BigDecimal(ministryOpening[9].toString())).as("tồn đầu Bộ: giá lấy ở STOCK_MOVEMENT_DETAIL")
                .isEqualByComparingTo("7100");
    }

    @Test
    @DisplayName("Trước ngày nhập đầu tiên chỉ còn số dư khởi tạo nguyên vẹn")
    void lotsBeforeFirstImport() {
        List<Object[]> rows = stockRepository.lots(null, null, LocalDate.of(2026, 9, 30));

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0)[0]).hasToString("OPENING");
        assertThat(new BigDecimal(rows.get(0)[8].toString())).isEqualByComparingTo("30");
    }

    @Test
    @DisplayName("Đợt theo QĐ: Số QĐ của phiếu nhập + QĐ nhập hàng còn hiệu lực (bỏ bản đã hủy) kèm Đợt nhập, văn bản căn cứ")
    void importRoundSources() {
        assertThat(stockRepository.voucherDecisions(Set.of(100L, 102L)))
                .extracting(r -> ((Number) r[0]).longValue() + ":" + r[2]).containsExactlyInAnyOrder("100:QDN-1", "102:QDN-3");
        assertThat(stockRepository.importDecisions(List.of("QDNH"), Set.of("QDN-1", "QDC-1")))
                .extracting(r -> r[0] + "|" + r[1] + "|" + r[2])
                .containsExactlyInAnyOrder("QDN-1|null|QDC-1", "QDC-1|Đợt 2|null");
    }

    @Test
    @DisplayName("Năm sản xuất theo dòng hàng hợp đồng")
    void manufactureYears() {
        List<Object[]> rows = stockRepository.manufactureYears(Set.of("HD-1", "HD-X"));

        assertThat(rows).extracting(r -> r[0] + "|" + ((Number) r[1]).longValue() + "|" + ((Number) r[2]).longValue()).containsExactly("HD-1|10|2025");
    }

    @Test
    @DisplayName("Danh mục chỉ trả bản ghi STATUS = 1")
    void catalogsActiveOnly() {
        assertThat(catalogRepository.goods(null)).extracting(r -> r[1].toString())
                .containsExactly("0101", "0202", "020201");
        assertThat(catalogRepository.goods("VT")).extracting(r -> r[1] + ":" + r[3] + ":" + r[5])
                .containsExactly("0202:null:Cái", "020201:0202:Chiếc");
        assertThat(catalogRepository.categories()).extracting(r -> r[1].toString()).containsExactly("LT", "VT");
        assertThat(catalogRepository.ministries()).extracting(r -> r[0] + ":" + r[1] + ":" + r[2])
                .containsExactly("1:BTC:Bộ Tài chính", "1:BQP:Bộ Quốc phòng", "2:XYZ:null");
        assertThat(catalogRepository.warehouses(null)).extracting(r -> r[1] + ":" + r[5])
                .containsExactly("CUC:null", "DK1:CUC", "NK1:DK1", "DK2:CUC");
        assertThat(catalogRepository.warehouses("site")).extracting(r -> r[1].toString()).containsExactly("DK1", "DK2");
        assertThat(catalogRepository.domain("UNIT")).extracting(r -> r[2] + ":" + r[5])
                .containsExactly("11:null", "15:null", "2:Đếm theo cái");
    }

    @Test
    @DisplayName("Xuất cấp: QĐ = QDXH đã duyệt; phiếu = PXK đã duyệt của QĐ (số ở cột hoặc trường động); chỉ lưới GOODS")
    void exportDecision() {
        assertThat(exportDecisionRepository.decisions(List.of("QDXH"), "QD-1")).extracting(h -> ((Number) h[0]).longValue())
                .containsExactly(200L);
        assertThat(exportDecisionRepository.vouchers(List.of("PXK"), "QD-1")).extracting(h -> ((Number) h[0]).longValue())
                .containsExactly(300L, 301L);

        assertThat(exportDecisionRepository.attrs(List.of(200L), List.of("ISSUING_ORG_NAME", "INSPECTION_TO_DATE")))
                .extracting(a -> a[1] + "=" + a[2])
                .containsExactlyInAnyOrder("ISSUING_ORG_NAME=Chi cục Hà Nội", "INSPECTION_TO_DATE=2026-12-31");
        assertThat(exportDecisionRepository.gridCells(List.of(300L, 301L)))
                .extracting(c -> ((Number) c[0]).longValue() + ":" + c[1] + ":" + c[2])
                .containsExactlyInAnyOrder("300:1:GOODS_NAME", "300:1:ACTUAL_QTY", "301:1:GOODS_NAME");
        assertThat(catalogRepository.domainNames("VN_PROVINCE", Set.of("01"))).extracting(r -> r[1].toString())
                .containsExactly("Thành phố Hà Nội");
    }

    private static Object[] byVoucher(List<Object[]> rows, String voucherNo) {
        return rows.stream().filter(r -> voucherNo.equals(r[14])).findFirst().orElseThrow();
    }
}
