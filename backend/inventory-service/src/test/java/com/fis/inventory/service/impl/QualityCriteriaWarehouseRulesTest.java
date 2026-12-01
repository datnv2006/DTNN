package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.QualityCriteriaSetDto;
import com.fis.inventory.entity.Goods;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Luật gắn bộ vào mặt hàng — phần server phải giữ vì form chỉ là UI. Màn KHO ("Yêu cầu về nhà kho", md 12/10) và màn HANG
 * ("Yêu cầu về chất lượng hàng", md 21/10) theo CÙNG mô hình: Ngày hiệu lực = ngày lưu, Loại hàng/Tên hàng khoá theo
 * node cây (cấp cuối), Văn bản pháp lý tự điền theo hàng, Mã bộ tự sinh (mã hiển thị là Mã hàng DTQG), Ngày hết hiệu lực
 * tuỳ chọn. Khác biệt còn lại: Hình thức bảo quản chỉ bắt buộc ở KHO, tiền tố mã nội bộ CTK- / CTH-.
 *
 * <p>Trạng thái hiệu lực tính LÚC ĐỌC từ Ngày hết hiệu lực; cột STATUS là cờ xóa mềm (xóa → bộ không còn xem/sửa được).</p>
 */
class QualityCriteriaWarehouseRulesTest {

    private static final long RICE = 8L;
    private static final long RICE_CATEGORY = 2L;

    private QualityCriteriaSetRepository setRepository;
    private QualityCriteriaSetMethodRepository methodRepository;
    private GoodsRepository goodsRepository;
    private QualityCriteriaMapper mapper;
    private QualityCriteriaServiceImpl service;

    @BeforeEach
    void setUp() {
        setRepository = mock(QualityCriteriaSetRepository.class);
        methodRepository = mock(QualityCriteriaSetMethodRepository.class);
        goodsRepository = mock(GoodsRepository.class);
        RegulationTypeRepository regulationRepository = mock(RegulationTypeRepository.class);
        mapper = mock(QualityCriteriaMapper.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        when(messageHelper.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));
        when(messageHelper.getMessage(anyString(), any(), any())).thenAnswer(inv -> inv.getArgument(0));
        when(messageHelper.getMessage(anyString(), any())).thenAnswer(inv -> inv.getArgument(0));

        when(goodsRepository.findById(RICE)).thenReturn(Optional.of(Goods.builder().goodsId(RICE).goodsCode("0101")
                .goodsName("Gạo tẻ").goodsCategoryId(RICE_CATEGORY).regulationTypeId(55L).status(1).build()));
        when(goodsRepository.existsByParentIdAndStatus(anyLong(), any())).thenReturn(false);
        when(regulationRepository.findById(55L)).thenReturn(Optional.of(
                RegulationType.builder().id(55L).symbol("QCVN 01:2020/BTC").docName("Quy chuẩn gạo").build()));

        when(setRepository.findCriteriaCodesStartingWith(anyString())).thenReturn(List.of());
        when(setRepository.existsByCriteriaCode(anyString())).thenReturn(false);
        when(setRepository.save(any(QualityCriteriaSet.class))).thenAnswer(inv -> {
            QualityCriteriaSet saved = inv.getArgument(0);
            if (saved.getCriteriaSetId() == null) {
                saved.setCriteriaSetId(1L);
            }
            return saved;
        });
        when(mapper.toEntity(any(QualityCriteriaSetDto.class))).thenAnswer(inv -> {
            QualityCriteriaSetDto d = inv.getArgument(0);
            return QualityCriteriaSet.builder().criteriaCode(d.getCriteriaCode()).criteriaSetName(d.getCriteriaSetName())
                    .goodsCategoryId(d.getGoodsCategoryId()).goodsId(d.getGoodsId()).applyScope(d.getApplyScope())
                    .effectiveDate(d.getEffectiveDate()).expiryDate(d.getExpiryDate()).legalDoc(d.getLegalDoc()).build();
        });
        when(mapper.toDto(any(QualityCriteriaSet.class))).thenReturn(new QualityCriteriaSetDto());
        when(methodRepository.findByCriteriaSetIdOrderBySortOrderAscSetMethodIdAsc(any())).thenReturn(List.of());

        service = new QualityCriteriaServiceImpl(setRepository, mock(QualityCriteriaItemRepository.class), methodRepository,
                mock(GoodsCategoryRepository.class), goodsRepository, regulationRepository,
                new QualityCriteriaExcelHelper(), mapper, messageHelper);
    }

    /** Payload form kho: client gửi cả vài giá trị SAI cố ý (loại hàng, ngày hiệu lực, văn bản pháp lý) để thử server giữ luật. */
    private QualityCriteriaSetDto warehouseDto() {
        return QualityCriteriaSetDto.builder()
                .criteriaGroup("KHO").criteriaSetName("Bộ nhà kho Gạo tẻ")
                .goodsCategoryId(99L).goodsId(RICE).applyScope("NhapHang")
                .effectiveDate(LocalDate.of(2020, 1, 1)).legalDoc("tự gõ")
                .preservationMethods(List.of("KinNapN2")).build();
    }

    private QualityCriteriaSet savedSet() {
        ArgumentCaptor<QualityCriteriaSet> captor = ArgumentCaptor.forClass(QualityCriteriaSet.class);
        verify(setRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("Tạo bộ kho: Ngày hiệu lực = ngày lưu, bỏ qua ngày client gửi")
    void create_effectiveDateIsSaveDate() {
        service.createSet(warehouseDto());

        assertThat(savedSet().getEffectiveDate()).isEqualTo(LocalDate.now());
    }

    @Test
    @DisplayName("Tạo bộ kho: Ngày hết hiệu lực không bắt buộc, để trống = Hiệu lực")
    void create_expiryDateIsOptional() {
        assertThatCode(() -> service.createSet(warehouseDto())).doesNotThrowAnyException();

        QualityCriteriaSet saved = savedSet();
        assertThat(saved.getExpiryDate()).isNull();
        assertThat(saved.getStatus()).isEqualTo(1);
    }

    @Test
    @DisplayName("Tạo bộ kho: Ngày hết hiệu lực nhỏ hơn ngày lưu bị từ chối")
    void create_expiryBeforeSaveDate_isRejected() {
        QualityCriteriaSetDto dto = warehouseDto();
        dto.setExpiryDate(LocalDate.now().minusDays(1));

        assertThatThrownBy(() -> service.createSet(dto)).isInstanceOf(ValidationException.class)
                .hasMessage("qualityCriteriaSet.validation.expiryDate.beforeEffective");
    }

    @Test
    @DisplayName("Tạo bộ kho: Loại hàng lấy theo mặt hàng, bỏ qua loại hàng client gửi")
    void create_categoryComesFromGoods() {
        service.createSet(warehouseDto());

        assertThat(savedSet().getGoodsCategoryId()).isEqualTo(RICE_CATEGORY);
    }

    @Test
    @DisplayName("Tạo bộ kho: Văn bản pháp lý tự điền theo Quy chuẩn của hàng, bỏ qua chữ client gõ")
    void create_legalDocComesFromGoodsRegulation() {
        service.createSet(warehouseDto());

        assertThat(savedSet().getLegalDoc()).isEqualTo("QCVN 01:2020/BTC");
    }

    @Test
    @DisplayName("Tạo bộ kho: hàng chưa khai Quy chuẩn thì Văn bản pháp lý để trống")
    void create_goodsWithoutRegulation_legalDocEmpty() {
        when(goodsRepository.findById(RICE)).thenReturn(Optional.of(Goods.builder().goodsId(RICE).goodsCode("0101")
                .goodsName("Gạo tẻ").goodsCategoryId(RICE_CATEGORY).status(1).build()));

        service.createSet(warehouseDto());

        assertThat(savedSet().getLegalDoc()).isNull();
    }

    @Test
    @DisplayName("Tạo bộ kho: mặt hàng không tồn tại bị từ chối")
    void create_unknownGoods_isRejected() {
        when(goodsRepository.findById(RICE)).thenReturn(Optional.empty());
        QualityCriteriaSetDto dto = warehouseDto();

        assertThatThrownBy(() -> service.createSet(dto)).isInstanceOf(ValidationException.class)
                .hasMessage("qualityCriteriaSet.validation.goods.invalid");
    }

    @Test
    @DisplayName("Tạo bộ kho: chỉ gắn vào tên hàng CẤP CUỐI, hàng còn hàng con hiệu lực bị từ chối")
    void create_goodsWithActiveChildren_isRejected() {
        when(goodsRepository.existsByParentIdAndStatus(RICE, 1)).thenReturn(true);
        QualityCriteriaSetDto dto = warehouseDto();

        assertThatThrownBy(() -> service.createSet(dto)).isInstanceOf(ValidationException.class)
                .hasMessage("qualityCriteriaSet.validation.goods.notLeaf");
    }

    @Test
    @DisplayName("Tạo bộ kho: phải chọn ít nhất 1 Hình thức bảo quản")
    void create_withoutPreservationMethod_isRejected() {
        QualityCriteriaSetDto dto = warehouseDto();
        dto.setPreservationMethods(List.of());

        assertThatThrownBy(() -> service.createSet(dto)).isInstanceOf(ValidationException.class)
                .hasMessage("qualityCriteriaSet.validation.preservationMethod.required");
    }

    @Test
    @DisplayName("Hình thức bảo quản: nhận đủ 7 giá trị của md, vẫn nhận 5 mã cũ để bộ đã lưu sửa được")
    void preservationMethods_sevenFromMd_plusLegacyFive() {
        List<String> sevenFromMd = List.of("KinNapN2", "ApSuatThap", "ThongGioTuNhien", "HutAmCoHoc", "BaoQuanLanh",
                "KhoKhoThoang", "BaoThungChongGi");
        List<String> legacyFive = List.of("DoRoi", "DongBao", "KinBoSung", "Thoang", "LanhKho");

        assertThat(sevenFromMd).isNotEmpty().allMatch(QualityCriteriaExcelHelper::isKnownMethod);
        assertThat(legacyFive).isNotEmpty().allMatch(QualityCriteriaExcelHelper::isKnownMethod);
        assertThat(QualityCriteriaExcelHelper.isKnownMethod("x")).isFalse();
    }

    /** Payload form HANG: client KHÔNG gửi mã (ô khóa), gửi cả vài giá trị SAI cố ý để thử server giữ luật. */
    private QualityCriteriaSetDto goodsDto() {
        return QualityCriteriaSetDto.builder()
                .criteriaGroup("HANG").criteriaSetName("Bộ chất lượng Gạo tẻ")
                .goodsCategoryId(99L).goodsId(RICE).applyScope("XuatHang")
                .effectiveDate(LocalDate.of(2020, 1, 1)).legalDoc("tự gõ").build();
    }

    @Test
    @DisplayName("HANG (md 21/10): Ngày hết hiệu lực không bắt buộc — bỏ trống vẫn tạo được, STATUS (cờ xóa) = 1")
    void create_goodsGroup_expiryIsOptional() {
        assertThatCode(() -> service.createSet(goodsDto())).doesNotThrowAnyException();

        QualityCriteriaSet saved = savedSet();
        assertThat(saved.getExpiryDate()).isNull();
        assertThat(saved.getStatus()).isEqualTo(1);
    }

    @Test
    @DisplayName("HANG: Mã bộ tự sinh CTH-xxxx khi client không gửi — mã nội bộ, không phải mã hàng, không kiểm trùng mã hàng")
    void create_goodsGroup_codeIsGeneratedInternally() {
        when(setRepository.findCriteriaCodesStartingWith("CTH-")).thenReturn(List.of("CTH-0004", "CTH-0009", "CTH-abc"));

        service.createSet(goodsDto());

        assertThat(savedSet().getCriteriaCode()).isEqualTo("CTH-0010");
        assertThat(savedSet().getCriteriaGroup()).isEqualTo("HANG");
    }

    @Test
    @DisplayName("HANG: Ngày hiệu lực = ngày lưu, Loại hàng lấy theo hàng, Văn bản pháp lý lấy theo Quy chuẩn của hàng")
    void create_goodsGroup_sameLockedFieldsAsWarehouse() {
        service.createSet(goodsDto());

        QualityCriteriaSet saved = savedSet();
        assertThat(saved.getEffectiveDate()).isEqualTo(LocalDate.now());
        assertThat(saved.getGoodsCategoryId()).isEqualTo(RICE_CATEGORY);
        assertThat(saved.getLegalDoc()).isEqualTo("QCVN 01:2020/BTC");
    }

    @Test
    @DisplayName("HANG: chỉ gắn vào tên hàng CẤP CUỐI — cấp cha bị từ chối (trước đây HANG không kiểm)")
    void create_goodsGroup_goodsWithActiveChildren_isRejected() {
        when(goodsRepository.existsByParentIdAndStatus(RICE, 1)).thenReturn(true);
        QualityCriteriaSetDto dto = goodsDto();

        assertThatThrownBy(() -> service.createSet(dto)).isInstanceOf(ValidationException.class)
                .hasMessage("qualityCriteriaSet.validation.goods.notLeaf");
    }

    @Test
    @DisplayName("HANG: không cần Hình thức bảo quản (chỉ bắt buộc ở KHO)")
    void create_goodsGroup_noPreservationMethodNeeded() {
        QualityCriteriaSetDto dto = goodsDto();
        dto.setPreservationMethods(null);

        assertThatCode(() -> service.createSet(dto)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("HANG: Ngày hết hiệu lực nhỏ hơn ngày lưu vẫn bị từ chối")
    void create_goodsGroup_expiryBeforeSaveDate_isRejected() {
        QualityCriteriaSetDto dto = goodsDto();
        dto.setExpiryDate(LocalDate.now().minusDays(1));

        assertThatThrownBy(() -> service.createSet(dto)).isInstanceOf(ValidationException.class)
                .hasMessage("qualityCriteriaSet.validation.expiryDate.beforeEffective");
    }

    @Test
    @DisplayName("HANG: chưa chọn tên hàng thì bị từ chối (Tên hàng hóa là ô bắt buộc)")
    void create_goodsGroup_withoutGoods_isRejected() {
        QualityCriteriaSetDto dto = goodsDto();
        dto.setGoodsId(null);

        assertThatThrownBy(() -> service.createSet(dto)).isInstanceOf(ValidationException.class)
                .hasMessage("qualityCriteriaSet.validation.goods.required");
    }

    private QualityCriteriaSet existingGoodsSet() {
        QualityCriteriaSet existing = QualityCriteriaSet.builder().criteriaSetId(6L).criteriaCode("CTH-0006")
                .criteriaSetName("Tên cũ").criteriaGroup("HANG").goodsCategoryId(RICE_CATEGORY).goodsId(RICE)
                .applyScope("NhapHang").effectiveDate(LocalDate.of(2026, 1, 5)).legalDoc("VB đã lưu").status(1).build();
        when(setRepository.findById(6L)).thenReturn(Optional.of(existing));
        return existing;
    }

    @Test
    @DisplayName("Sửa bộ HANG: khoá Mã/Loại hàng/Tên hàng/Ngày hiệu lực theo bản đã lưu, sửa được Tên bộ/Ngày hết hạn/Điều kiện")
    void update_goodsGroup_locksCodeGoodsAndEffectiveDate() {
        QualityCriteriaSet existing = existingGoodsSet();
        QualityCriteriaSetDto dto = goodsDto();
        dto.setCriteriaSetId(6L);
        dto.setCriteriaCode("MA-LA-DO-CLIENT-GUI");
        dto.setCriteriaSetName("Tên mới");
        dto.setGoodsId(9L);
        dto.setExpiryDate(LocalDate.now().plusDays(30));

        service.updateSet(dto);

        assertThat(existing.getCriteriaCode()).isEqualTo("CTH-0006");
        assertThat(existing.getCriteriaSetName()).isEqualTo("Tên mới");
        assertThat(existing.getEffectiveDate()).isEqualTo(LocalDate.of(2026, 1, 5));
        assertThat(existing.getGoodsId()).isEqualTo(RICE);
        assertThat(existing.getGoodsCategoryId()).isEqualTo(RICE_CATEGORY);
        assertThat(existing.getApplyScope()).isEqualTo("1");
        assertThat(existing.getExpiryDate()).isEqualTo(LocalDate.now().plusDays(30));
        assertThat(existing.getStatus()).isEqualTo(1);
    }

    @Test
    @DisplayName("Sửa: hàng không khai Quy chuẩn thì GIỮ Văn bản pháp lý đã lưu (md: Danh mục hàng không có giá trị → giữ)")
    void update_goodsWithoutRegulation_keepsStoredLegalDoc() {
        when(goodsRepository.findById(RICE)).thenReturn(Optional.of(Goods.builder().goodsId(RICE).goodsCode("0101")
                .goodsName("Gạo tẻ").goodsCategoryId(RICE_CATEGORY).status(1).build()));
        QualityCriteriaSet existing = existingGoodsSet();
        QualityCriteriaSetDto dto = goodsDto();
        dto.setCriteriaSetId(6L);

        service.updateSet(dto);

        assertThat(existing.getLegalDoc()).isEqualTo("VB đã lưu");
    }

    @Test
    @DisplayName("Sửa: bộ đã QUÁ HẠN (Hết hiệu lực) bị từ chối — chỉ bộ Hiệu lực được sửa")
    void update_expiredSet_isRejected() {
        QualityCriteriaSet existing = existingGoodsSet();
        existing.setExpiryDate(LocalDate.now().minusDays(1));
        QualityCriteriaSetDto dto = goodsDto();
        dto.setCriteriaSetId(6L);

        assertThatThrownBy(() -> service.updateSet(dto)).isInstanceOf(ValidationException.class)
                .hasMessage("qualityCriteriaSet.validation.inactive");
    }

    @Test
    @DisplayName("Sửa: ngày hết hạn rơi đúng HÔM NAY vẫn còn hiệu lực nên sửa được")
    void update_setExpiringToday_isStillEditable() {
        QualityCriteriaSet existing = existingGoodsSet();
        existing.setExpiryDate(LocalDate.now());
        QualityCriteriaSetDto dto = goodsDto();
        dto.setCriteriaSetId(6L);
        dto.setExpiryDate(LocalDate.now());

        assertThatCode(() -> service.updateSet(dto)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Xóa mềm: đặt cờ STATUS = 0 (bộ biến mất khỏi danh sách), không đụng Ngày hết hiệu lực")
    void delete_setsSoftDeleteFlagOnly() {
        QualityCriteriaSet existing = existingGoodsSet();
        existing.setExpiryDate(LocalDate.now().plusDays(10));

        service.deleteSet(6L);

        assertThat(existing.getStatus()).isZero();
        assertThat(existing.getExpiryDate()).isEqualTo(LocalDate.now().plusDays(10));
    }

    @Test
    @DisplayName("Bộ đã xóa mềm coi như không tồn tại: xem/sửa/xóa lại/ghi chỉ tiêu đều báo không tìm thấy")
    void deletedSet_isNotFoundEverywhere() {
        QualityCriteriaSet existing = existingGoodsSet();
        existing.setStatus(0);
        QualityCriteriaSetDto dto = goodsDto();
        dto.setCriteriaSetId(6L);

        assertThatThrownBy(() -> service.getSetById(6L)).isInstanceOf(ValidationException.class)
                .hasMessage("qualityCriteriaSet.notFound");
        assertThatThrownBy(() -> service.updateSet(dto)).isInstanceOf(ValidationException.class)
                .hasMessage("qualityCriteriaSet.notFound");
        assertThatThrownBy(() -> service.deleteSet(6L)).isInstanceOf(ValidationException.class)
                .hasMessage("qualityCriteriaSet.notFound");
        assertThatThrownBy(() -> service.saveItems(6L, List.of())).isInstanceOf(ValidationException.class)
                .hasMessage("qualityCriteriaSet.notFound");
    }

    @Test
    @DisplayName("Bộ quá hạn: chỉ xem — ghi chỉ tiêu con bị chặn; bộ còn hạn (hoặc không có hạn) ghi được")
    void saveItems_expiredSet_isRejected_activeAccepted() {
        QualityCriteriaSet existing = existingGoodsSet();
        existing.setExpiryDate(LocalDate.now().minusDays(1));
        assertThatThrownBy(() -> service.saveItems(6L, List.of())).isInstanceOf(ValidationException.class)
                .hasMessage("qualityCriteriaSet.validation.inactive");

        existing.setExpiryDate(null);
        assertThatCode(() -> service.saveItems(6L, List.of())).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Trạng thái tính LÚC ĐỌC: cột STATUS lưu 1 nhưng Ngày hết hiệu lực < hôm nay thì trả Hết hiệu lực (0)")
    void read_statusIsComputedFromExpiryDate_notStored() {
        QualityCriteriaSet stored = QualityCriteriaSet.builder().criteriaSetId(7L).criteriaCode("CTH-0007")
                .criteriaGroup("HANG").status(1).build();
        when(setRepository.findById(7L)).thenReturn(Optional.of(stored));
        when(mapper.toDto(any(QualityCriteriaSet.class))).thenReturn(QualityCriteriaSetDto.builder()
                .criteriaSetId(7L).status(1).expiryDate(LocalDate.now().minusDays(1)).build());

        assertThat(service.getSetById(7L).getStatus()).isZero();

        when(mapper.toDto(any(QualityCriteriaSet.class))).thenReturn(QualityCriteriaSetDto.builder()
                .criteriaSetId(7L).status(0).expiryDate(null).build());
        assertThat(service.getSetById(7L).getStatus()).isEqualTo(1);
    }

    @Test
    @DisplayName("validityOf: trống = Hiệu lực; hôm nay = Hiệu lực; hôm qua = Hết hiệu lực")
    void validityOf_boundaries() {
        assertThat(QualityCriteriaServiceImpl.validityOf(null)).isEqualTo(1);
        assertThat(QualityCriteriaServiceImpl.validityOf(LocalDate.now())).isEqualTo(1);
        assertThat(QualityCriteriaServiceImpl.validityOf(LocalDate.now().plusDays(1))).isEqualTo(1);
        assertThat(QualityCriteriaServiceImpl.validityOf(LocalDate.now().minusDays(1))).isZero();
    }

    @Test
    @DisplayName("validityOf(ngày hiệu lực, ngày hết hiệu lực): ngày hiệu lực tương lai = 3 Chưa hiệu lực; quá hạn vẫn là 0")
    void validityOf_notYetEffective() {
        LocalDate today = LocalDate.now();
        assertThat(QualityCriteriaServiceImpl.validityOf(today.plusDays(1), null)).isEqualTo(3);
        assertThat(QualityCriteriaServiceImpl.validityOf(today.plusDays(1), today.plusDays(30))).isEqualTo(3);
        assertThat(QualityCriteriaServiceImpl.validityOf(today, null)).isEqualTo(1);
        assertThat(QualityCriteriaServiceImpl.validityOf(null, null)).isEqualTo(1);
        assertThat(QualityCriteriaServiceImpl.validityOf(today.minusDays(5), today.minusDays(1))).isZero();
        assertThat(QualityCriteriaServiceImpl.validityOf(today.plusDays(2), today.minusDays(1))).isZero();
    }

    @Test
    @DisplayName("Sửa bộ kho: giữ nguyên Ngày hiệu lực, Mã hàng và Loại hàng đã lưu; Văn bản pháp lý tính lại theo hàng")
    void update_locksEffectiveDateAndGoods() {
        QualityCriteriaSet existing = QualityCriteriaSet.builder().criteriaSetId(5L).criteriaCode("CTK-0005")
                .criteriaSetName("Tên cũ").criteriaGroup("KHO").goodsCategoryId(RICE_CATEGORY).goodsId(RICE)
                .applyScope("NhapHang").effectiveDate(LocalDate.of(2026, 1, 5)).status(1).build();
        when(setRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(setRepository.existsByCriteriaCodeAndCriteriaSetIdNot(anyString(), anyLong())).thenReturn(false);
        QualityCriteriaSetDto dto = warehouseDto();
        dto.setCriteriaSetId(5L);
        dto.setCriteriaCode("CTK-0005");
        dto.setCriteriaSetName("Tên mới");
        dto.setGoodsId(9L);

        service.updateSet(dto);

        assertThat(existing.getCriteriaSetName()).isEqualTo("Tên mới");
        assertThat(existing.getEffectiveDate()).isEqualTo(LocalDate.of(2026, 1, 5));
        assertThat(existing.getGoodsId()).isEqualTo(RICE);
        assertThat(existing.getGoodsCategoryId()).isEqualTo(RICE_CATEGORY);
        assertThat(existing.getLegalDoc()).isEqualTo("QCVN 01:2020/BTC");
    }
}
