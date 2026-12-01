package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.QualityCriteriaImportResultDto;
import com.fis.inventory.dto.QualityCriteriaSetDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.QualityCriteriaSet;
import com.fis.inventory.entity.RegulationType;
import com.fis.inventory.model.mapper.QualityCriteriaMapper;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.QualityCriteriaItemRepository;
import com.fis.inventory.repository.QualityCriteriaSetMethodRepository;
import com.fis.inventory.repository.QualityCriteriaSetRepository;
import com.fis.inventory.repository.RegulationTypeRepository;
import jakarta.validation.ValidationException;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Nhập file màn Chỉ tiêu kho ("Yêu cầu về nhà kho") và màn HANG ("Yêu cầu về chất lượng hàng", md 21/10 — cùng mô hình
 * mã hàng DTQG), kèm kiểm tra tiêu đề cột / file rỗng.
 *
 * <p>Từ md 12/10, cột "Mã bộ chỉ tiêu" của file là MÃ HÀNG DTQG của tên hàng cấp cuối, còn {@code CRITERIA_CODE} trong
 * DB là mã nội bộ duy nhất ({@code CTK-xxxx}). Bộ đã có được khớp theo (Mã hàng + Điều kiện áp dụng) để ghi đè; Loại hàng
 * và Tên hàng hóa trong file chỉ để đối chiếu với mặt hàng tìm theo mã. Hai lỗi tester 23/09 vẫn được giữ: chữ Việt khác
 * dạng mã hóa/khoảng trắng vẫn khớp, và Hình thức bảo quản gõ linh tinh bị chặn.</p>
 *
 * <p>Dùng {@link QualityCriteriaExcelHelper} THẬT và file xlsx dựng trong bộ nhớ, không mock phần đọc file.</p>
 */
class QualityCriteriaImportTest {

    private static final String WAREHOUSE = "KHO";

    private QualityCriteriaSetRepository setRepository;
    private GoodsCategoryRepository categoryRepository;
    private GoodsRepository goodsRepository;
    private RegulationTypeRepository regulationRepository;
    private QualityCriteriaServiceImpl service;

    @BeforeEach
    void setUp() {
        setRepository = mock(QualityCriteriaSetRepository.class);
        categoryRepository = mock(GoodsCategoryRepository.class);
        goodsRepository = mock(GoodsRepository.class);
        regulationRepository = mock(RegulationTypeRepository.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        when(messageHelper.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
        when(messageHelper.getMessage(anyString(), any())).thenAnswer(inv -> inv.getArgument(0));
        when(messageHelper.getMessage(anyString(), any(), any())).thenAnswer(inv -> inv.getArgument(0));

        when(setRepository.findByCriteriaCode(anyString())).thenReturn(Optional.empty());
        when(setRepository.findCriteriaCodesStartingWith(anyString())).thenReturn(List.of());
        when(setRepository.save(any(QualityCriteriaSet.class))).thenAnswer(inv -> {
            QualityCriteriaSet saved = inv.getArgument(0);
            if (saved.getCriteriaSetId() == null) {
                saved.setCriteriaSetId(1L);
            }
            return saved;
        });

        service = new QualityCriteriaServiceImpl(
                setRepository,
                mock(QualityCriteriaItemRepository.class),
                mock(QualityCriteriaSetMethodRepository.class),
                categoryRepository,
                goodsRepository,
                regulationRepository,
                new QualityCriteriaExcelHelper(),
                mock(QualityCriteriaMapper.class),
                messageHelper);
    }

    /** Header file màn kho: 9 cột, Hình thức bảo quản chen sau Tên hàng hóa. */
    private static final String[] WAREHOUSE_HEADERS = { "Mã bộ chỉ tiêu", "Tên bộ chỉ tiêu", "Loại hàng", "Tên hàng hóa",
            "Hình thức bảo quản", "Điều kiện áp dụng", "Ngày hiệu lực", "Ngày hết hiệu lực", "Văn bản pháp lý" };

    /** Một dòng file màn Chỉ tiêu kho: Mã · Tên · Loại hàng · Tên hàng · Hình thức · Điều kiện · 2 ngày · VB. */
    private static MockMultipartFile file(String code, String category, String goods, String methods, String applyScope,
                                          String expiry) throws Exception {
        return sheet(WAREHOUSE_HEADERS,
                new String[] { code, "Bộ test", category, goods, methods, applyScope, "01/01/2026", expiry, "VB tự gõ" });
    }

    private static MockMultipartFile file(String code, String category, String goods, String methods) throws Exception {
        return file(code, category, goods, methods, "Nhập hàng", "31/12/2026");
    }

    private static GoodsCategory category(long id, String name, int status) {
        return GoodsCategory.builder().id(id).categoryName(name).status(status).build();
    }

    private static Goods goods(long id, String code, String name, long categoryId) {
        return Goods.builder().goodsId(id).goodsCode(code).goodsName(name).goodsCategoryId(categoryId).status(1).build();
    }

    private void knownGoods(Goods goods) {
        when(goodsRepository.findFirstByGoodsCodeIgnoreCase(goods.getGoodsCode())).thenReturn(Optional.of(goods));
    }

    private QualityCriteriaSet saved() {
        ArgumentCaptor<QualityCriteriaSet> captor = ArgumentCaptor.forClass(QualityCriteriaSet.class);
        verify(setRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("Hai loại hàng cùng tên 'Lương thực': mặt hàng nằm ở loại THỨ HAI vẫn khớp, loại hàng lấy theo mặt hàng")
    void duplicateCategoryNames_goodsInEitherOneMatches() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(
                category(10, "Lương thực", 1), category(20, "Lương thực", 1)));
        knownGoods(goods(2, "0202", "muối test", 20));

        QualityCriteriaImportResultDto result =
                service.importSets(file("0202", "Lương thực", "muối test", "Bảo quản lạnh"), WAREHOUSE);

        assertThat(result.getErrors()).isEmpty();
        assertThat(result.getImported()).isEqualTo(1);
        assertThat(saved().getGoodsId()).isEqualTo(2L);
        assertThat(saved().getGoodsCategoryId()).isEqualTo(20L);
    }

    @Test
    @DisplayName("Nhận file .csv (md: .xlsx, .xls, .csv) — cùng mẫu cột, ngày dạng chuỗi dd/MM/yyyy")
    void importsCsvFile() {
        when(categoryRepository.findAll()).thenReturn(List.of(category(20, "Lương thực", 1)));
        knownGoods(goods(2, "0202", "muối test", 20));
        String csv = String.join(",", WAREHOUSE_HEADERS) + "\n"
                + "0202,Bộ test,Lương thực,muối test,Bảo quản lạnh,Nhập hàng,01/01/2026,31/12/2026,VB tự gõ\n";
        MockMultipartFile file = new MockMultipartFile("file", "chi_tieu.csv", "text/csv",
                csv.getBytes(java.nio.charset.StandardCharsets.UTF_8));

        QualityCriteriaImportResultDto result = service.importSets(file, WAREHOUSE);

        assertThat(result.getErrors()).isEmpty();
        assertThat(result.getImported()).isEqualTo(1);
        assertThat(saved().getGoodsId()).isEqualTo(2L);
        assertThat(saved().getExpiryDate()).isEqualTo(java.time.LocalDate.of(2026, 12, 31));
    }

    @Test
    @DisplayName("Chữ Việt khác dạng mã hóa (tổ hợp) + hoa thường + khoảng trắng thừa vẫn khớp")
    void normalizesVietnameseText() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(2, "0202", "muối test", 10));
        // Dạng NFD: "ố" = "o" + 2 dấu tổ hợp — trông giống hệt nhưng equalsIgnoreCase trả false.
        String decomposed = Normalizer.normalize("  Muối   Test ", Normalizer.Form.NFD);

        QualityCriteriaImportResultDto result = service.importSets(
                file("0202", Normalizer.normalize("LƯƠNG THỰC", Normalizer.Form.NFD), decomposed, "Bảo quản lạnh"), WAREHOUSE);

        assertThat(result.getErrors()).isEmpty();
        assertThat(saved().getGoodsId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("Mặt hàng thật sự không thuộc loại hàng ghi trong file thì VẪN báo lỗi — không nới lỏng quá tay")
    void goodsOutsideCategory_stillRejected() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1), category(30, "Muối", 1)));
        knownGoods(goods(3, "0303", "Muối iốt", 30));

        QualityCriteriaImportResultDto result =
                service.importSets(file("0303", "Lương thực", "Muối iốt", "Bảo quản lạnh"), WAREHOUSE);

        assertThat(result.getImported()).isZero();
        assertThat(result.getErrors()).singleElement().asString().contains("không thuộc loại hàng");
        verify(setRepository, never()).save(any());
    }

    @Test
    @DisplayName("Mã hàng DTQG không có trong danh mục hàng thì dòng bị bỏ qua, báo đúng mã")
    void unknownGoodsCode_rejected() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));

        QualityCriteriaImportResultDto result =
                service.importSets(file("9999", "Lương thực", "Gạo tẻ", "Bảo quản lạnh"), WAREHOUSE);

        assertThat(result.getImported()).isZero();
        assertThat(result.getErrors()).singleElement().asString().contains("9999").contains("không có trong danh mục");
        verify(setRepository, never()).save(any());
    }

    @Test
    @DisplayName("Tên hàng hóa trong file khác tên của mặt hàng theo mã thì báo lỗi, còn để trống thì không sao")
    void goodsNameMismatch_rejected_blankAllowed() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));

        QualityCriteriaImportResultDto mismatch =
                service.importSets(file("0101", "Lương thực", "Thóc", "Bảo quản lạnh"), WAREHOUSE);
        assertThat(mismatch.getImported()).isZero();
        assertThat(mismatch.getErrors()).singleElement().asString().contains("Thóc");

        QualityCriteriaImportResultDto blank =
                service.importSets(file("0101", "Lương thực", "", "Bảo quản lạnh"), WAREHOUSE);
        assertThat(blank.getErrors()).isEmpty();
        assertThat(blank.getImported()).isEqualTo(1);
    }

    @Test
    @DisplayName("Chỉ nhập cho tên hàng CẤP CUỐI: hàng còn hàng con hiệu lực bị bỏ qua")
    void goodsWithChildren_rejected() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo", 10));
        when(goodsRepository.existsByParentIdAndStatus(1L, 1)).thenReturn(true);

        QualityCriteriaImportResultDto result =
                service.importSets(file("0101", "Lương thực", "Gạo", "Bảo quản lạnh"), WAREHOUSE);

        assertThat(result.getImported()).isZero();
        assertThat(result.getErrors()).singleElement().asString().contains("cấp cuối");
        verify(setRepository, never()).save(any());
    }

    @Test
    @DisplayName("Bộ mới: mã nội bộ tự sinh CTK-xxxx, KHÔNG lấy Mã hàng trong file làm CRITERIA_CODE")
    void newSet_getsInternalCode() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));
        when(setRepository.findCriteriaCodesStartingWith("CTK-")).thenReturn(List.of("CTK-0007"));

        QualityCriteriaImportResultDto result =
                service.importSets(file("0101", "Lương thực", "Gạo tẻ", "Bảo quản lạnh"), WAREHOUSE);

        assertThat(result.getImported()).isEqualTo(1);
        assertThat(saved().getCriteriaCode()).isEqualTo("CTK-0008");
        assertThat(saved().getCriteriaGroup()).isEqualTo("KHO");
    }

    @Test
    @DisplayName("Đã có bộ cùng (Mã hàng + Điều kiện + Ngày hiệu lực + Tên bộ): ghi đè bộ đó, giữ mã nội bộ, không tạo bộ mới")
    void existingSetSameKey_isOverwritten() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));
        // Tên khác hoa thường / khoảng trắng vẫn là cùng bộ.
        QualityCriteriaSet existing = QualityCriteriaSet.builder().criteriaSetId(77L).criteriaCode("CTK-0003")
                .criteriaSetName("bộ  TEST").criteriaGroup("KHO").goodsId(1L).goodsCategoryId(10L)
                .applyScope("NhapHang").effectiveDate(LocalDate.of(2026, 1, 1)).status(1).build();
        when(setRepository.findByCriteriaGroupAndGoodsIdAndApplyScopeInAndEffectiveDate("KHO", 1L, List.of("0", "NhapHang"), LocalDate.of(2026, 1, 1)))
                .thenReturn(List.of(existing));

        QualityCriteriaImportResultDto result =
                service.importSets(file("0101", "Lương thực", "Gạo tẻ", "Bảo quản lạnh"), WAREHOUSE);

        assertThat(result.getImported()).isEqualTo(1);
        QualityCriteriaSet saved = saved();
        assertThat(saved).isSameAs(existing);
        assertThat(saved.getCriteriaCode()).isEqualTo("CTK-0003");
        assertThat(saved.getCriteriaSetName()).isEqualTo("Bộ test");
    }

    @Test
    @DisplayName("Điều kiện áp dụng khác nhau là 2 bộ khác nhau: Xuất hàng không ghi đè bộ Nhập hàng")
    void differentScope_createsNewSet() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));
        // Chỉ có bộ Nhập hàng; file nhập bộ Xuất hàng ⇒ truy vấn (Xuất hàng) trả rỗng.
        when(setRepository.findByCriteriaGroupAndGoodsIdAndApplyScopeInAndEffectiveDate("KHO", 1L, List.of("0", "NhapHang"), LocalDate.of(2026, 1, 1)))
                .thenReturn(List.of(QualityCriteriaSet.builder().criteriaSetId(77L).criteriaCode("CTK-0003")
                        .criteriaSetName("Bộ test").build()));

        service.importSets(file("0101", "Lương thực", "Gạo tẻ", "Bảo quản lạnh", "Xuất hàng", "31/12/2026"), WAREHOUSE);

        assertThat(saved().getCriteriaSetId()).isNotEqualTo(77L);
        assertThat(saved().getApplyScope()).isEqualTo("1");
    }

    @Test
    @DisplayName("Nhiều bộ cùng hẳn khoá (Mã hàng + Điều kiện + Ngày hiệu lực + Tên bộ): báo lỗi dòng, KHÔNG đoán ghi đè bộ nào")
    void severalMatchingSets_rejected() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));
        when(setRepository.findByCriteriaGroupAndGoodsIdAndApplyScopeInAndEffectiveDate("KHO", 1L, List.of("0", "NhapHang"), LocalDate.of(2026, 1, 1)))
                .thenReturn(List.of(
                        QualityCriteriaSet.builder().criteriaSetId(1L).criteriaCode("CTK-0001").criteriaSetName("Bộ test").build(),
                        QualityCriteriaSet.builder().criteriaSetId(2L).criteriaCode("CTK-0002").criteriaSetName("Bộ test").build()));

        QualityCriteriaImportResultDto result =
                service.importSets(file("0101", "Lương thực", "Gạo tẻ", "Bảo quản lạnh"), WAREHOUSE);

        assertThat(result.getImported()).isZero();
        assertThat(result.getErrors()).singleElement().asString().contains("2 bộ");
        verify(setRepository, never()).save(any());
    }

    @Test
    @DisplayName("File kho: Ngày hết hiệu lực để trống vẫn nhập được (không bắt buộc), trạng thái Hiệu lực")
    void warehouseImport_expiryOptional() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));

        QualityCriteriaImportResultDto result =
                service.importSets(file("0101", "Lương thực", "Gạo tẻ", "Bảo quản lạnh", "Nhập hàng", ""), WAREHOUSE);

        assertThat(result.getErrors()).isEmpty();
        assertThat(saved().getExpiryDate()).isNull();
        assertThat(saved().getStatus()).isEqualTo(1);
    }

    @Test
    @DisplayName("Văn bản pháp lý của bộ kho tự điền theo hàng, bỏ qua chữ trong file")
    void warehouseImport_legalDocFromGoods() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        Goods rice = goods(1, "0101", "Gạo tẻ", 10);
        rice.setRegulationTypeId(55L);
        knownGoods(rice);
        when(regulationRepository.findById(55L)).thenReturn(Optional.of(
                RegulationType.builder().id(55L).symbol("QCVN 01:2020/BTC").build()));

        service.importSets(file("0101", "Lương thực", "Gạo tẻ", "Bảo quản lạnh"), WAREHOUSE);

        assertThat(saved().getLegalDoc()).isEqualTo("QCVN 01:2020/BTC");
    }

    @Test
    @DisplayName("Hình thức bảo quản gõ linh tinh ('x', 'đại đại đi') bị chặn, báo đúng giá trị sai")
    void unknownPreservationMethod_rejected() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));

        QualityCriteriaImportResultDto result =
                service.importSets(file("0101", "Lương thực", "Gạo tẻ", "Bảo quản lạnh; x; đại đại đi"), WAREHOUSE);

        assertThat(result.getImported()).isZero();
        assertThat(result.getErrors()).singleElement().asString()
                .contains("\"x\"").contains("\"đại đại đi\"").contains("Bảo quản lạnh");
        verify(setRepository, never()).save(any());
    }

    @Test
    @DisplayName("Hình thức hợp lệ nhận cả NHÃN lẫn MÃ (7 giá trị mới + 5 mã cũ), không phân biệt hoa thường")
    void knownMethodsByLabelOrCode_accepted() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));

        QualityCriteriaImportResultDto result = service.importSets(
                file("0101", "Lương thực", "Gạo tẻ", "bảo quản lạnh; KhoKhoThoang; Đổ rời"), WAREHOUSE);

        assertThat(result.getErrors()).isEmpty();
        assertThat(result.getImported()).isEqualTo(1);
    }

    @Test
    @DisplayName("API thêm mới cũng chặn hình thức lạ — form chỉ cho chọn 7 giá trị nhưng API thì không")
    void createSet_unknownMethod_rejected() {
        // Bộ kho phải gắn vào mặt hàng CẤP CUỐI có thật; stub để lỗi trả về đúng là lỗi hình thức bảo quản.
        when(goodsRepository.findById(1L)).thenReturn(Optional.of(goods(1, "0101", "Gạo tẻ", 10)));
        QualityCriteriaSetDto dto = new QualityCriteriaSetDto();
        dto.setCriteriaGroup(WAREHOUSE);
        dto.setCriteriaCode("CTK-T02");
        dto.setCriteriaSetName("Bộ test");
        dto.setGoodsCategoryId(10L);
        dto.setGoodsId(1L);
        dto.setApplyScope("NhapHang");
        dto.setEffectiveDate(LocalDate.of(2026, 1, 1));
        dto.setExpiryDate(LocalDate.of(2026, 12, 31));
        dto.setPreservationMethods(List.of("BaoQuanLanh", "x"));

        assertThatThrownBy(() -> service.createSet(dto))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("qualityCriteriaSet.validation.preservationMethod.invalid");
        verify(setRepository, never()).save(any());
    }

    // ----- Màn Yêu cầu về chất lượng hàng (HANG) — cùng mô hình mã hàng DTQG như màn kho (md 21/10) -----

    private static final String GOODS_GROUP = "HANG";

    /** Header file HANG: 8 cột, KHÔNG có Hình thức bảo quản. */
    private static final String[] GOODS_HEADERS = { "Mã bộ chỉ tiêu", "Tên bộ chỉ tiêu", "Loại hàng", "Tên hàng hóa",
            "Điều kiện áp dụng", "Ngày hiệu lực", "Ngày hết hiệu lực", "Văn bản pháp lý" };

    private static MockMultipartFile goodsFile(String code, String category, String goods, String applyScope,
                                               String expiry) throws Exception {
        return sheet(GOODS_HEADERS, new String[] { code, "Bộ test", category, goods, applyScope, "01/01/2026", expiry,
                "VB tự gõ" });
    }

    @Test
    @DisplayName("HANG: Ngày hết hiệu lực để trống vẫn nhập được (không bắt buộc) — trạng thái do ngày hết hạn quyết lúc đọc")
    void goodsImport_expiryOptional() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));

        QualityCriteriaImportResultDto result =
                service.importSets(goodsFile("0101", "Lương thực", "Gạo tẻ", "Nhập hàng", ""), GOODS_GROUP);

        assertThat(result.getErrors()).isEmpty();
        assertThat(result.getImported()).isEqualTo(1);
        assertThat(saved().getExpiryDate()).isNull();
        assertThat(saved().getStatus()).isEqualTo(1);
        assertThat(saved().getCriteriaGroup()).isEqualTo("HANG");
    }

    @Test
    @DisplayName("HANG: cột Mã là Mã hàng DTQG — bộ mới nhận mã nội bộ CTH-xxxx, không lấy mã hàng làm CRITERIA_CODE")
    void goodsImport_newSetGetsInternalCode() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));
        when(setRepository.findCriteriaCodesStartingWith("CTH-")).thenReturn(List.of("CTH-0002"));

        service.importSets(goodsFile("0101", "Lương thực", "", "Xuất hàng", "31/12/2026"), GOODS_GROUP);

        assertThat(saved().getCriteriaCode()).isEqualTo("CTH-0003");
        assertThat(saved().getGoodsId()).isEqualTo(1L);
        assertThat(saved().getApplyScope()).isEqualTo("1");
    }

    @Test
    @DisplayName("HANG: chỉ nhập cho tên hàng CẤP CUỐI; mã hàng lạ bị bỏ qua, báo đúng mã")
    void goodsImport_rejectsNonLeafAndUnknownCode() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo", 10));
        when(goodsRepository.existsByParentIdAndStatus(1L, 1)).thenReturn(true);

        QualityCriteriaImportResultDto nonLeaf =
                service.importSets(goodsFile("0101", "Lương thực", "Gạo", "Nhập hàng", ""), GOODS_GROUP);
        assertThat(nonLeaf.getImported()).isZero();
        assertThat(nonLeaf.getErrors()).singleElement().asString().contains("cấp cuối");

        QualityCriteriaImportResultDto unknown =
                service.importSets(goodsFile("GAO-01", "Lương thực", "Gạo", "Nhập hàng", ""), GOODS_GROUP);
        assertThat(unknown.getImported()).isZero();
        assertThat(unknown.getErrors()).singleElement().asString().contains("GAO-01").contains("không có trong danh mục");
        verify(setRepository, never()).save(any());
    }

    @Test
    @DisplayName("HANG: ghi đè bộ cùng khoá của nhóm HANG, không đụng bộ KHO; bộ đã xóa mềm không được khớp")
    void goodsImport_overwritesOnlyLiveSetOfSameGroup() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));
        QualityCriteriaSet live = QualityCriteriaSet.builder().criteriaSetId(77L).criteriaCode("CTH-0003")
                .criteriaSetName("Bộ test").criteriaGroup("HANG").goodsId(1L).applyScope("NhapHang").status(1).build();
        QualityCriteriaSet deleted = QualityCriteriaSet.builder().criteriaSetId(78L).criteriaCode("CTH-0004")
                .criteriaSetName("Bộ test").criteriaGroup("HANG").goodsId(1L).applyScope("NhapHang").status(0).build();
        when(setRepository.findByCriteriaGroupAndGoodsIdAndApplyScopeInAndEffectiveDate("HANG", 1L, List.of("0", "NhapHang"), LocalDate.of(2026, 1, 1)))
                .thenReturn(List.of(deleted, live));

        QualityCriteriaImportResultDto result =
                service.importSets(goodsFile("0101", "Lương thực", "Gạo tẻ", "Nhập hàng", "31/12/2026"), GOODS_GROUP);

        assertThat(result.getErrors()).isEmpty();
        assertThat(saved()).isSameAs(live);
        assertThat(live.getCriteriaCode()).isEqualTo("CTH-0003");
        assertThat(live.getExpiryDate()).isEqualTo(LocalDate.of(2026, 12, 31));
        verify(setRepository, never())
                .findByCriteriaGroupAndGoodsIdAndApplyScopeInAndEffectiveDate(eq("KHO"), anyLong(), anyCollection(), any());
    }

    @Test
    @DisplayName("HANG (lỗi 28/10): file nhiều bộ cùng Mã hàng + Điều kiện áp dụng → nhập ĐỦ, không dòng sau ghi đè dòng trước")
    void goodsImport_manySetsOfSameGoodsAndScope_allImported() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));
        AtomicLong ids = new AtomicLong(100);
        when(setRepository.save(any(QualityCriteriaSet.class))).thenAnswer(inv -> {
            QualityCriteriaSet s = inv.getArgument(0);
            if (s.getCriteriaSetId() == null) {
                s.setCriteriaSetId(ids.incrementAndGet());
            }
            return s;
        });

        QualityCriteriaImportResultDto result = service.importSets(sheet(GOODS_HEADERS,
                new String[] { "0101", "Bộ A", "Lương thực", "Gạo tẻ", "Nhập hàng", "01/01/2026", "", "" },
                new String[] { "0101", "Bộ B", "Lương thực", "Gạo tẻ", "Nhập hàng", "01/01/2026", "", "" },
                new String[] { "0101", "Bộ A", "Lương thực", "Gạo tẻ", "Nhập hàng", "01/06/2026", "", "" },
                new String[] { "0101", "Bộ C", "Lương thực", "Gạo tẻ", "Xuất hàng", "01/01/2026", "", "" }), GOODS_GROUP);

        assertThat(result.getErrors()).isEmpty();
        assertThat(result.getImported()).isEqualTo(4);
        ArgumentCaptor<QualityCriteriaSet> captor = ArgumentCaptor.forClass(QualityCriteriaSet.class);
        verify(setRepository, times(4)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(QualityCriteriaSet::getCriteriaSetId).doesNotHaveDuplicates();
        assertThat(captor.getAllValues()).extracting(QualityCriteriaSet::getCriteriaCode).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("Hai dòng trong file trùng hẳn khoá → dòng sau báo 'Trùng dòng n', dòng trước vẫn được nhập")
    void duplicateRowInFile_secondRejected() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));
        String[] row = { "0101", "Bộ A", "Lương thực", "Gạo tẻ", "Nhập hàng", "01/01/2026", "", "" };
        String[] sameKey = { "0101", " bộ a ", "Lương thực", "Gạo tẻ", "Nhập hàng", "01/01/2026", "31/12/2026", "" };

        QualityCriteriaImportResultDto result = service.importSets(sheet(GOODS_HEADERS, row, sameKey), GOODS_GROUP);

        assertThat(result.getImported()).isEqualTo(1);
        assertThat(result.getErrors()).singleElement().asString().startsWith("Dòng 3").contains("Trùng dòng 2");
    }

    // ----- Kiểm tra tiêu đề cột / file rỗng (md: "File không có dữ liệu", "File chưa đúng định dạng") -----

    @Test
    @DisplayName("File chỉ có dòng tiêu đề (hoặc rỗng) → 'File không có dữ liệu', không nhập dòng nào")
    void fileWithoutDataRows_isRejected() throws Exception {
        MockMultipartFile headerOnly = sheet(GOODS_HEADERS);

        assertThatThrownBy(() -> service.importSets(headerOnly, GOODS_GROUP))
                .isInstanceOf(ValidationException.class).hasMessage("File không có dữ liệu");
        MockMultipartFile empty = sheet(new String[0]);
        assertThatThrownBy(() -> service.importSets(empty, GOODS_GROUP))
                .isInstanceOf(ValidationException.class).hasMessage("File không có dữ liệu");
        verify(setRepository, never()).save(any());
    }

    @Test
    @DisplayName("Thiếu cột bắt buộc → 'File chưa đúng định dạng. Thiếu cột bắt buộc: …' (liệt kê đủ các cột thiếu)")
    void missingRequiredColumns_isRejected() throws Exception {
        MockMultipartFile noScopeNoCategory = sheet(
                new String[] { "Mã bộ chỉ tiêu", "Tên bộ chỉ tiêu", "Tên hàng hóa", "Ngày hiệu lực" },
                new String[] { "0101", "Bộ test", "Gạo tẻ", "01/01/2026" });

        assertThatThrownBy(() -> service.importSets(noScopeNoCategory, GOODS_GROUP))
                .isInstanceOf(ValidationException.class)
                .hasMessage("File chưa đúng định dạng. Thiếu cột bắt buộc: Loại hàng, Điều kiện áp dụng");
        verify(setRepository, never()).save(any());
    }

    @Test
    @DisplayName("Có cột ngoài mẫu → 'Cột không hợp lệ: …'; thiếu và thừa cùng lúc thì báo cả hai")
    void extraColumns_areRejected() throws Exception {
        String[] headers = { "Mã bộ chỉ tiêu", "Tên bộ chỉ tiêu", "Loại hàng", "Điều kiện áp dụng", "Ngày hiệu lực",
                "Ghi chú", "Cột lạ" };
        String[] values = { "0101", "Bộ test", "Lương thực", "Nhập hàng", "01/01/2026", "x", "y" };

        MockMultipartFile extra = sheet(headers, values);
        assertThatThrownBy(() -> service.importSets(extra, GOODS_GROUP))
                .isInstanceOf(ValidationException.class)
                .hasMessage("File chưa đúng định dạng. Cột không hợp lệ: Ghi chú, Cột lạ");

        String[] missingAndExtra = { "Mã bộ chỉ tiêu", "Tên bộ chỉ tiêu", "Loại hàng", "Ngày hiệu lực", "Cột lạ" };
        MockMultipartFile missingAndExtraFile = sheet(missingAndExtra, new String[] { "a", "b", "c", "d", "e" });
        assertThatThrownBy(() -> service.importSets(missingAndExtraFile, GOODS_GROUP))
                .isInstanceOf(ValidationException.class)
                .hasMessage("File chưa đúng định dạng. Thiếu cột bắt buộc: Điều kiện áp dụng. Cột không hợp lệ: Cột lạ");
    }

    @Test
    @DisplayName("Cột không bắt buộc được vắng mặt (và đảo thứ tự): vẫn đọc đúng theo tiêu đề, không lệch cột")
    void optionalColumnsMayBeAbsent_columnsAreReadByHeader() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));
        // Không có Tên hàng hóa / Ngày hết hiệu lực / Văn bản pháp lý; cột đảo thứ tự và tiêu đề viết hoa + thừa khoảng trắng.
        MockMultipartFile file = sheet(
                new String[] { "ĐIỀU KIỆN ÁP DỤNG", "Loại hàng", "  Mã  bộ chỉ tiêu ", "Ngày hiệu lực", "Tên bộ chỉ tiêu" },
                new String[] { "Xuất hàng", "Lương thực", "0101", "05/02/2026", "Bộ đảo cột" });

        QualityCriteriaImportResultDto result = service.importSets(file, GOODS_GROUP);

        assertThat(result.getErrors()).isEmpty();
        assertThat(result.getImported()).isEqualTo(1);
        assertThat(saved().getCriteriaSetName()).isEqualTo("Bộ đảo cột");
        assertThat(saved().getApplyScope()).isEqualTo("1");
        assertThat(saved().getEffectiveDate()).isEqualTo(LocalDate.of(2026, 2, 5));
        assertThat(saved().getExpiryDate()).isNull();
    }

    @Test
    @DisplayName("File xuất ra nhập ngược lại được: 2 cột Người cập nhật / Trạng thái của file xuất được bỏ qua, không tính là cột lạ")
    void exportedFile_canBeImportedBack() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));
        String[] headers = { "Mã bộ chỉ tiêu", "Tên bộ chỉ tiêu", "Loại hàng", "Tên hàng hóa", "Điều kiện áp dụng",
                "Ngày hiệu lực", "Ngày hết hiệu lực", "Văn bản pháp lý", "Người cập nhật", "Trạng thái" };
        String[] values = { "0101", "Bộ test", "Lương thực", "Gạo tẻ", "Nhập hàng", "01/01/2026", "", "", "hanx",
                "Hiệu lực" };

        QualityCriteriaImportResultDto result = service.importSets(sheet(headers, values), GOODS_GROUP);

        assertThat(result.getErrors()).isEmpty();
        assertThat(result.getImported()).isEqualTo(1);
    }

    @Test
    @DisplayName("Dòng thiếu Ngày hiệu lực vẫn bị bỏ qua kèm lý do (Ngày hết hiệu lực không còn là lý do)")
    void rowWithoutEffectiveDate_isSkipped() throws Exception {
        when(categoryRepository.findAll()).thenReturn(List.of(category(10, "Lương thực", 1)));
        knownGoods(goods(1, "0101", "Gạo tẻ", 10));
        String[] values = { "0101", "Bộ test", "Lương thực", "Gạo tẻ", "Nhập hàng", "", "31/12/2026", "" };

        QualityCriteriaImportResultDto result = service.importSets(sheet(GOODS_HEADERS, values), GOODS_GROUP);

        assertThat(result.getImported()).isZero();
        assertThat(result.getErrors()).singleElement().asString().contains("Dòng 2").contains("Thiếu Ngày hiệu lực");
    }

    /** Dựng file xlsx trong bộ nhớ: dòng 1 là tiêu đề, các dòng sau là dữ liệu (mọi ô là chuỗi). */
    private static MockMultipartFile sheet(String[] headers, String[]... dataRows) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet();
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
            }
            for (int r = 0; r < dataRows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int i = 0; i < dataRows[r].length; i++) {
                    row.createCell(i).setCellValue(dataRows[r][i]);
                }
            }
            workbook.write(out);
            return new MockMultipartFile("file", "ctk.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());
        }
    }
}
