package com.fis.configengine.specification;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.request.DocHeaderFilterRequest;
import com.fis.configengine.service.impl.DocHeaderListFilter;
import com.fis.configengine.service.impl.DocListSearchResolver;
import com.fis.core.helper.MessageHelper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;

import java.text.Normalizer;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * Lọc danh sách chứng từ của màn Kiểm tra chất lượng — nhóm hàng (nút Lương thực / Muối), Quý, Ngày kiểm tra và loại
 * trừ trạng thái Đã hủy. Nhóm hàng đi qua số hợp đồng của chứng từ tới loại hàng của dòng hàng hợp đồng; chứng từ KHÔNG
 * có hợp đồng (vd Phiếu kiểm nghiệm chất lượng) đi theo Tên hàng / Loại hàng đã lưu ở DOC_ATTR. Chạy Hibernate thật trên
 * CSDL nhúng để thấy câu EXISTS lồng nhau sinh ra có chạy được, không mock Criteria API.
 *
 * <p><b>Giới hạn:</b> chạy trên H2 chứ không phải Oracle 19c. H2 không có {@code COMPOSE} nên test tự khai một hàm cùng tên
 * (chuẩn hoá NFC bằng {@link Normalizer}) — hành vi so sánh Unicode trên Oracle thật chưa được test này kiểm chứng.</p>
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:doc_goods_group;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE,VERSION",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
})
@EntityScan(basePackageClasses = DocHeader.class)
class DocHeaderSpecificationGoodsGroupIT {

    /** Cấu hình rỗng riêng: không kéo cấu hình quét thư viện (Redis, BPM...) cần hạ tầng thật. */
    @SpringBootConfiguration
    @AutoConfigurationPackage(basePackageClasses = DocHeader.class)
    static class TestApp {
    }

    /** Hàm Oracle {@code COMPOSE} cho H2 (public: H2 gọi qua reflection từ gói khác). */
    public static class H2Functions {
        public static String compose(String text) {
            return text == null ? null : Normalizer.normalize(text, Normalizer.Form.NFC);
        }
    }

    private static final String NFD_THOC = Normalizer.normalize("Thóc tẻ", Normalizer.Form.NFD);
    private static final String NFD_MUOI_HOA = Normalizer.normalize("MUỐI I-ỐT", Normalizer.Form.NFD);

    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbc;

    private long nextAttrId;

    @BeforeEach
    void seed() {
        nextAttrId = 1;
        jdbc.execute("CREATE ALIAS IF NOT EXISTS COMPOSE FOR \""
                + H2Functions.class.getName() + ".compose\"");
        jdbc.update("DELETE FROM DOC_ATTR");
        jdbc.update("DELETE FROM DOC_HEADER");
        jdbc.update("DELETE FROM SYNC_CONTRACT_GOODS");
        jdbc.update("DELETE FROM SYNC_CONTRACT");
        jdbc.update("DELETE FROM GOODS_CATEGORY");

        jdbc.update("INSERT INTO GOODS_CATEGORY (GOODS_CATEGORY_ID, CATEGORY_CODE) VALUES (1, 'LT')");
        jdbc.update("INSERT INTO GOODS_CATEGORY (GOODS_CATEGORY_ID, CATEGORY_CODE) VALUES (2, 'MUOI')");
        jdbc.update("INSERT INTO GOODS_CATEGORY (GOODS_CATEGORY_ID, CATEGORY_CODE) VALUES (3, 'M14')");

        contract(1, "C-GAO", 1, 1);
        contract(2, "C-MUOI", 1, 2);
        contract(3, "C-CU", 0, 1);       // hợp đồng đã ngừng hiệu lực
        contract(4, "C-KHAC", 1, 3);     // loại hàng không phải LT/MUOI

        header(10, "A-HD-DAU", "C-GAO");  // số hợp đồng ở đầu chứng từ
        header(11, "B-HD-ATTR", null);    // số hợp đồng chỉ ở DOC_ATTR
        attr(11, "CONTRACT_NO", "C-MUOI");
        header(12, "C-HD-NGUNG", "C-CU");
        header(13, "D-KHONG-HD", null);   // không hợp đồng, không dữ liệu hàng: không thuộc nhóm nào
        header(14, "E-DAU-THANG-ATTR", "C-MUOI"); // đầu chứng từ ưu tiên hơn DOC_ATTR
        attr(14, "CONTRACT_NO", "C-GAO");
        header(15, "F-LOAI-KHAC", "C-KHAC");

        // Chứng từ KHÔNG có hợp đồng: nhóm theo dữ liệu hàng của chính chứng từ (H01)
        header(20, "L-TEN-GAO", null);
        attr(20, "GOODS_NAME", "Gạo tẻ hạt dài - tỷ lệ tấm 15% - Đông Xuân - 2026");
        header(21, "L-TEN-THOC-NFD", null);
        attr(21, "GOODS_NAME", NFD_THOC);                   // chữ có dấu dạng tổ hợp (NFD)
        header(22, "L-TEN-KHONG-DAU-HOA", null);
        attr(22, "GOODS_NAME", "  GAO TE");                 // khoảng trắng đầu, chữ hoa, không dấu
        header(23, "M-TEN-MUOI", null);
        attr(23, "GOODS_NAME", "Muối trắng hạt nhỏ");
        header(24, "M-TEN-MUOI-NFD-HOA", null);
        attr(24, "GOODS_NAME", NFD_MUOI_HOA);
        header(25, "M-TEN-MUOI-KHONG-DAU", null);
        attr(25, "GOODS_NAME", "Muoi Iot");
        header(26, "X-TEN-VAT-TU", null);
        attr(26, "GOODS_NAME", "Phao tròn cứu sinh");       // không phải hàng của hai nhóm
        header(27, "N-KHONG-DU-LIEU", null);
        attr(27, "GOODS_NAME", null);                       // Oracle coi '' là NULL: ô có mặt nhưng trống
        header(28, "L-LOAI-GAO", null);
        attr(28, "GOODS_CATEGORY", "Gạo");                  // không có Tên hàng: theo Loại hàng
        header(29, "L-LOAI-THOC-HOA", null);
        attr(29, "GOODS_CATEGORY", "THOC");
        header(30, "M-LOAI-MUOI", null);
        attr(30, "GOODS_CATEGORY", "Muối");
        header(31, "M-TEN-THANG-LOAI", null);
        attr(31, "GOODS_NAME", "Muối trắng");
        attr(31, "GOODS_CATEGORY", "Gạo");                 // có Tên hàng thì Tên hàng thắng Loại hàng
        header(32, "X-HD-ATTR-LOAI-KHAC", null);
        attr(32, "CONTRACT_NO", "C-KHAC");
        attr(32, "GOODS_NAME", "Gạo tẻ");                   // CÓ hợp đồng: chỉ đi nhánh hợp đồng, không cứu bằng Tên hàng
        header(33, "X-HD-DAU-LOAI-KHAC", "C-KHAC");
        attr(33, "GOODS_NAME", "Gạo tẻ");
        header(34, "L-HD-THANG-TEN", "C-GAO");
        attr(34, "GOODS_NAME", "Muối trắng");               // hợp đồng gạo thắng Tên hàng muối
    }

    private static final List<String> LT_EXPECTED = List.of("A-HD-DAU", "L-TEN-GAO", "L-TEN-THOC-NFD",
            "L-TEN-KHONG-DAU-HOA", "L-LOAI-GAO", "L-LOAI-THOC-HOA", "L-HD-THANG-TEN");
    private static final List<String> MUOI_EXPECTED = List.of("B-HD-ATTR", "E-DAU-THANG-ATTR", "M-TEN-MUOI",
            "M-TEN-MUOI-NFD-HOA", "M-TEN-MUOI-KHONG-DAU", "M-LOAI-MUOI", "M-TEN-THANG-LOAI");

    @Test
    @DisplayName("LT: chứng từ có hợp đồng còn hiệu lực với dòng hàng LT, cộng chứng từ không hợp đồng có Tên/Loại hàng Gạo-Thóc")
    void groupLt() {
        assertThat(docNos("LT")).containsExactlyInAnyOrderElementsOf(LT_EXPECTED);
    }

    @Test
    @DisplayName("MUOI: hợp đồng ở đầu chứng từ hoặc chỉ ở DOC_ATTR (đầu chứng từ thắng), cộng chứng từ không hợp đồng có Tên/Loại hàng Muối")
    void groupMuoi() {
        assertThat(docNos("MUOI")).containsExactlyInAnyOrderElementsOf(MUOI_EXPECTED);
    }

    @Test
    @DisplayName("Hai nhóm LT và MUOI không giao nhau")
    void groupsDoNotOverlap() {
        assertThat(docNos("LT")).doesNotContainAnyElementsOf(docNos("MUOI"));
    }

    @Test
    @DisplayName("Nhánh theo hợp đồng giữ nguyên: chứng từ CÓ số hợp đồng không được 'cứu' bằng Tên hàng")
    void contractBranchUnchanged() {
        // 12 hợp đồng ngừng, 15 loại khác, 32/33 hợp đồng loại khác dù Tên hàng là Gạo
        assertThat(docNos("LT")).doesNotContain("C-HD-NGUNG", "F-LOAI-KHAC", "X-HD-ATTR-LOAI-KHAC", "X-HD-DAU-LOAI-KHAC",
                "D-KHONG-HD");
        assertThat(docNos("MUOI")).doesNotContain("C-HD-NGUNG", "F-LOAI-KHAC", "L-HD-THANG-TEN");
    }

    @Test
    @DisplayName("Không hợp đồng và không có dữ liệu hàng (hoặc hàng ngoài hai nhóm) thì không thuộc nhóm nào")
    void noDataBelongsToNoGroup() {
        assertThat(docNos("LT")).doesNotContain("N-KHONG-DU-LIEU", "X-TEN-VAT-TU");
        assertThat(docNos("MUOI")).doesNotContain("N-KHONG-DU-LIEU", "X-TEN-VAT-TU");
    }

    @Test
    @DisplayName("Mã nhóm khác (M14) chỉ có nhánh hợp đồng, không suy theo Tên hàng")
    void otherGroupOnlyByContract() {
        assertThat(docNos("M14")).containsExactlyInAnyOrder("F-LOAI-KHAC", "X-HD-ATTR-LOAI-KHAC", "X-HD-DAU-LOAI-KHAC");
    }

    @Test
    @DisplayName("Nhóm khai nhiều mã loại hàng (AP_DOMAIN VALUE): hợp đồng thuộc BẤT KỲ mã nào đều vào nhóm")
    void groupWithSeveralCategoryCodes() {
        assertThat(docNosOf(DocHeaderSpecification.hasGoodsGroup("NHOM_X", List.of("MUOI", "M14"), List.of())))
                .containsExactlyInAnyOrder("B-HD-ATTR", "E-DAU-THANG-ATTR", "F-LOAI-KHAC", "X-HD-ATTR-LOAI-KHAC",
                        "X-HD-DAU-LOAI-KHAC");
        // danh sách rỗng ⇒ chỉ chính mã nhóm (hành vi cũ)
        assertThat(docNosOf(DocHeaderSpecification.hasGoodsGroup("M14", List.of(), List.of())))
                .containsExactlyInAnyOrder("F-LOAI-KHAC", "X-HD-ATTR-LOAI-KHAC", "X-HD-DAU-LOAI-KHAC");
    }

    @Test
    @DisplayName("Bỏ trống nhóm = không lọc")
    void blankGroupKeepsAll() {
        assertThat(docNos(null)).hasSize(21);
        assertThat(docNos("  ")).hasSize(21);
    }

    @Test
    @DisplayName("Mã nhóm không có loại hàng nào mang mã đó thì không ra chứng từ")
    void unknownGroup() {
        assertThat(docNos("XX")).isEmpty();
    }

    /**
     * H2 không phân biệt VARCHAR2 với NVARCHAR2 nên không tái hiện được ORA-12704 (DOC_HEADER.CONTRACT_NO là
     * VARCHAR2, DOC_ATTR.VALUE là NVARCHAR2). Chặn từ gốc: điều kiện không được trộn 2 cột đó qua COALESCE/NVL.
     */
    @Test
    @DisplayName("Điều kiện không dùng coalesce/nvl trộn VARCHAR2 với NVARCHAR2 (Oracle ORA-12704)")
    void noMixedCharsetFunction() {
        for (String group : List.of("LT", "MUOI")) {
            CriteriaBuilder cb = em.getCriteriaBuilder();
            CriteriaQuery<DocHeader> query = cb.createQuery(DocHeader.class);
            Root<DocHeader> root = query.from(DocHeader.class);
            query.select(root).where(goods(group).toPredicate(root, query, cb));

            String hql = em.createQuery(query).unwrap(org.hibernate.query.Query.class).getQueryString().toLowerCase();
            assertThat(hql).doesNotContain("coalesce").doesNotContain("nvl");
        }
    }

    @Test
    @DisplayName("Loại trừ trạng thái: bỏ Đã hủy, giữ bản chưa có trạng thái; danh sách trống/null/rỗng chữ = không loại gì")
    void excludesApprovalStatuses() {
        jdbc.update("DELETE FROM DOC_ATTR");
        jdbc.update("DELETE FROM DOC_HEADER");
        header(50, "S-DU-THAO", null, "DuThao");
        header(51, "S-DA-HUY", null, "DaHuy");
        header(52, "S-CHO-DUYET", null, "ChoDuyet");
        header(53, "S-CHUA-CO", null, null);

        assertThat(docNosOf(DocHeaderSpecification.excludesApprovalStatuses(List.of("DaHuy"))))
                .containsExactlyInAnyOrder("S-DU-THAO", "S-CHO-DUYET", "S-CHUA-CO");
        assertThat(docNosOf(DocHeaderSpecification.excludesApprovalStatuses(List.of(" DaHuy ", "DuThao", ""))))
                .containsExactlyInAnyOrder("S-CHO-DUYET", "S-CHUA-CO");
        assertThat(docNosOf(DocHeaderSpecification.excludesApprovalStatuses(null))).hasSize(4);
        assertThat(docNosOf(DocHeaderSpecification.excludesApprovalStatuses(List.of()))).hasSize(4);
        assertThat(docNosOf(DocHeaderSpecification.excludesApprovalStatuses(List.of(" ")))).hasSize(4);
        // Cộng với lọc Trạng thái = Đã hủy (ô lọc nâng cao): kết quả rỗng
        assertThat(docNosOf(DocHeaderSpecification.excludesApprovalStatuses(List.of("DaHuy"))
                .and(DocHeaderSpecification.hasApprovalStatus("DaHuy")))).isEmpty();
    }

    @Test
    @DisplayName("Quý và Ngày kiểm tra lọc theo ô INSPECTION_PERIOD_NO / INSPECTION_FROM_DATE ở DOC_ATTR; trống = không lọc")
    void inspectionPeriodAndDate() {
        jdbc.update("DELETE FROM DOC_ATTR");
        jdbc.update("DELETE FROM DOC_HEADER");
        header(60, "Q-QUY-2", null);
        attr(60, "INSPECTION_PERIOD_NO", "2");
        header(61, "Q-QUY-3", null);
        attr(61, "INSPECTION_PERIOD_NO", "3");
        header(62, "D-NGAY-21", null);
        attr(62, "INSPECTION_FROM_DATE", "2026-10-21");
        header(63, "D-NGAY-22", null);
        attr(63, "INSPECTION_FROM_DATE", "2026-10-22");
        header(64, "Z-KHONG-CO", null);

        assertThat(docNosOf(DocHeaderSpecification.hasInspectionPeriodNo("2"))).containsExactly("Q-QUY-2");
        assertThat(docNosOf(DocHeaderSpecification.hasInspectionPeriodNo(" 3 "))).containsExactly("Q-QUY-3");
        assertThat(docNosOf(DocHeaderSpecification.hasInspectionDate("2026-10-22"))).containsExactly("D-NGAY-22");
        assertThat(docNosOf(DocHeaderSpecification.hasInspectionPeriodNo(null))).hasSize(5);
        assertThat(docNosOf(DocHeaderSpecification.hasInspectionPeriodNo(" "))).hasSize(5);
        assertThat(docNosOf(DocHeaderSpecification.hasInspectionDate(""))).hasSize(5);
    }

    /**
     * Chốt chặn chỗ NỐI: bộ lọc nằm đúng ở Specification nhưng danh sách (và xuất Excel) chỉ có tác dụng khi
     * {@code DocHeaderListFilter.build} gọi nó. Dòng nối này từng bị mất âm thầm khi merge (2 nhánh cùng
     * thêm 1 dòng vào cuối chuỗi {@code .and(...)}) — Specification vẫn đúng, test ở trên vẫn xanh, màn thì không lọc gì.
     * Test này đi qua chính {@code buildListSpecification} với bộ lọc người dùng gửi lên.
     */
    @Test
    @DisplayName("buildListSpecification của danh sách có nối goodsGroup (không thì 2 nút Lương thực/Muối ra cùng kết quả)")
    void listSpecificationIsWiredToGoodsGroup() {
        DocHeaderListFilter service = listService();

        assertThat(docNosOf(listSpec(service, "LT"))).containsExactlyInAnyOrderElementsOf(LT_EXPECTED);
        assertThat(docNosOf(listSpec(service, "MUOI"))).containsExactlyInAnyOrderElementsOf(MUOI_EXPECTED);
        assertThat(docNosOf(listSpec(service, null))).hasSize(21);
    }

    @Test
    @DisplayName("buildListSpecification nối loại trừ Đã hủy, Quý và Ngày kiểm tra; giá trị sai định dạng báo ValidationException")
    void listSpecificationIsWiredToQlclFilters() {
        jdbc.update("DELETE FROM DOC_ATTR");
        jdbc.update("DELETE FROM DOC_HEADER");
        header(70, "W-QUY-2", null, "DaDuyet");
        attr(70, "INSPECTION_PERIOD_NO", "2");
        header(71, "W-QUY-2-HUY", null, "DaHuy");
        attr(71, "INSPECTION_PERIOD_NO", "2");
        header(72, "W-QUY-3", null, "DaDuyet");
        attr(72, "INSPECTION_PERIOD_NO", "3");
        header(73, "W-NGAY", null, "DuThao");
        attr(73, "INSPECTION_FROM_DATE", "2026-10-22");
        DocHeaderListFilter service = listService();

        DocHeaderFilterRequest quarter = new DocHeaderFilterRequest();
        quarter.setDirection("IMPORT");
        quarter.setInspectionPeriodNo("2");
        assertThat(docNosOf(build(service, quarter))).containsExactlyInAnyOrder("W-QUY-2", "W-QUY-2-HUY");
        quarter.setExcludeApprovalStatuses(List.of("DaHuy"));
        assertThat(docNosOf(build(service, quarter))).containsExactly("W-QUY-2");

        DocHeaderFilterRequest date = new DocHeaderFilterRequest();
        date.setDirection("IMPORT");
        date.setInspectionDate(" 2026-10-22 ");
        assertThat(docNosOf(build(service, date))).containsExactly("W-NGAY");

        DocHeaderFilterRequest cancelledPicked = new DocHeaderFilterRequest();
        cancelledPicked.setDirection("IMPORT");
        cancelledPicked.setApprovalStatus("DaHuy");
        cancelledPicked.setExcludeApprovalStatuses(List.of("DaHuy"));
        assertThat(docNosOf(build(service, cancelledPicked))).isEmpty();

        // "0" là Mốc định kỳ Vật tư hợp lệ (PERIODIC_MILESTONE 0..2 theo sheet Danh mục dùng chung 01/11) — không còn là giá trị sai
        for (String bad : List.of("00", "13", "Q2", "2.5", "-1")) {
            DocHeaderFilterRequest invalid = new DocHeaderFilterRequest();
            invalid.setDirection("IMPORT");
            invalid.setInspectionPeriodNo(bad);
            assertThatThrownBy(() -> build(service, invalid)).isInstanceOf(ValidationException.class);
        }
        for (String bad : List.of("22/10/2026", "2026-13-01", "hôm nay")) {
            DocHeaderFilterRequest invalid = new DocHeaderFilterRequest();
            invalid.setDirection("IMPORT");
            invalid.setInspectionDate(bad);
            assertThatThrownBy(() -> build(service, invalid)).isInstanceOf(ValidationException.class);
        }
    }

    private DocHeaderListFilter listService() {
        DocHeaderListFilter service = mock(DocHeaderListFilter.class, withSettings().defaultAnswer(CALLS_REAL_METHODS));
        DocListSearchResolver resolver = mock(DocListSearchResolver.class);
        when(resolver.resolve(any())).thenReturn((root, query, cb) -> cb.conjunction());
        ReflectionTestUtils.setField(service, "docListSearchResolver", resolver);
        ReflectionTestUtils.setField(service, "signPermission", mock(com.fis.configengine.service.approval.DocSignPermission.class));
        // Phạm vi hiển thị theo cấu hình (AP_DOMAIN) cần DB — ở đây không lọc thêm gì
        var visibility = mock(com.fis.configengine.service.impl.DocListVisibilityService.class);
        when(visibility.visibleRecords(any(), any())).thenReturn((root, query, cb) -> cb.conjunction());
        when(visibility.visibleRecords(any(), any(), any(), any(), any())).thenReturn((root, query, cb) -> cb.conjunction());
        ReflectionTestUtils.setField(service, "listVisibility", visibility);
        var execution = mock(com.fis.configengine.service.impl.DocExecutionStatusService.class);
        when(execution.filterList(any(), any())).thenAnswer(call -> call.getArgument(0));
        ReflectionTestUtils.setField(service, "executionStatus", execution);
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString(), any(Object.class))).thenReturn("loi dinh dang");
        ReflectionTestUtils.setField(service, "messageHelper", messages);
        // AP_DOMAIN GOODS_GROUP_NAME_WORDS (seed bo-hard-code 30/10)
        ReflectionTestUtils.setField(service, "goodsKinds", new com.fis.configengine.service.quality.QualityGoodsKinds(
                new com.fis.configengine.service.impl.TestApDomain()
                        .add("GOODS_GROUP_NAME_WORDS", "LT", "Gạo (Thóc)", "gạo,gao,thóc,thoc")
                        .add("GOODS_GROUP_NAME_WORDS", "MUOI", "Muối", "muối,muoi")));
        return service;
    }

    private static Specification<DocHeader> listSpec(DocHeaderListFilter service, String group) {
        DocHeaderFilterRequest filter = new DocHeaderFilterRequest();
        filter.setDirection("IMPORT");
        filter.setGoodsGroup(group);
        return build(service, filter);
    }

    private static Specification<DocHeader> build(DocHeaderListFilter service, DocHeaderFilterRequest filter) {
        return ReflectionTestUtils.invokeMethod(service, "build", filter);
    }

    private List<String> docNosOf(Specification<DocHeader> spec) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<DocHeader> query = cb.createQuery(DocHeader.class);
        Root<DocHeader> root = query.from(DocHeader.class);
        query.select(root).where(spec.toPredicate(root, query, cb));
        return em.createQuery(query).getResultList().stream().map(DocHeader::getDocNo).toList();
    }

    /** Từ mở đầu Tên hàng theo nhóm — đúng giá trị seed AP_DOMAIN GOODS_GROUP_NAME_WORDS (chữ thường, NFC). */
    private static final java.util.Map<String, List<String>> OWN_GOODS_WORDS = java.util.Map.of(
            "LT", List.of("gạo", "gao", "thóc", "thoc"), "MUOI", List.of("muối", "muoi"));

    private static org.springframework.data.jpa.domain.Specification<DocHeader> goods(String group) {
        return DocHeaderSpecification.hasGoodsGroup(group, group == null ? List.<String>of() : OWN_GOODS_WORDS.getOrDefault(group, List.of()));
    }

    private List<String> docNos(String group) {
        return docNosOf(goods(group));
    }

    private void contract(long id, String no, int status, long categoryId) {
        jdbc.update("INSERT INTO SYNC_CONTRACT (CONTRACT_ID, CONTRACT_NO, STATUS) VALUES (?, ?, ?)", id, no, status);
        jdbc.update("INSERT INTO SYNC_CONTRACT_GOODS (CONTRACT_GOODS_ID, CONTRACT_ID, GOODS_CATEGORY_ID) VALUES (?, ?, ?)",
                id, id, categoryId);
    }

    private void header(long id, String docNo, String contractNo) {
        header(id, docNo, contractNo, null);
    }

    private void header(long id, String docNo, String contractNo, String approvalStatus) {
        jdbc.update("INSERT INTO DOC_HEADER (DOC_HEADER_ID, DIRECTION, DOC_NO, CONTRACT_NO, APPROVAL_STATUS) "
                + "VALUES (?, 'IMPORT', ?, ?, ?)", id, docNo, contractNo, approvalStatus);
    }

    private void attr(long docHeaderId, String key, String value) {
        jdbc.update("INSERT INTO DOC_ATTR (DOC_ATTR_ID, DOC_HEADER_ID, FIELD_KEY, VALUE) VALUES (?, ?, ?, ?)",
                nextAttrId++, docHeaderId, key, value);
    }
}
