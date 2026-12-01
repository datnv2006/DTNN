package com.fis.inventory.service.impl;

import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.PreservationContractGoodsDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.model.mapper.PreservationBookMapper;
import com.fis.inventory.repository.DocSignatureRepository;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.PreservationBookRepository;
import com.fis.inventory.repository.PreservationLogRepository;
import com.fis.inventory.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test ô "Số hợp đồng" trang bìa Sổ theo dõi bảo quản (BA 14/10, câu 16): API trả từng DÒNG HÀNG của hợp đồng
 * để FE chọn xong tự điền Loại hàng, Tên hàng và 4 ô tách. Không dựng Spring, không cần DB.
 */
class PreservationContractGoodsTest {

    private PreservationBookRepository bookRepository;
    private GoodsRepository goodsRepository;
    private PreservationBookServiceImpl service;

    @BeforeEach
    void setUp() {
        bookRepository = mock(PreservationBookRepository.class);
        goodsRepository = mock(GoodsRepository.class);
        service = new PreservationBookServiceImpl(
                bookRepository,
                mock(PreservationLogRepository.class),
                mock(WarehouseRepository.class),
                mock(GoodsCategoryRepository.class),
                mock(PreservationBookExcelHelper.class),
                mock(PreservationDiaryExcelHelper.class),
                mock(PreservationBookMapper.class),
                mock(MessageHelper.class),
                goodsRepository,
                mock(DocNoGenerator.class),
                mock(DocSignatureRepository.class),
                mock(PreservationBookApprovalFlow.class),
                mock(PreservationBookDocumentService.class),
                mock(com.fis.file.document.pdf.PdfConverter.class),
                TestCatalogs.preservationDocConfig());
    }

    private static Goods goods(Long id, Long categoryId, String name, String uom) {
        return Goods.builder().goodsId(id).goodsCategoryId(categoryId).goodsName(name).uom(uom).status(1).build();
    }

    /** Dòng native 11 cột: ... , CROP_SEASON, GOODS.UOM, CATEGORY_NAME. */
    private static Object[] line(Object goodsCategoryId, Object goodsId, String goodsName, String uom, String categoryName) {
        return new Object[] {
            "HD-03/2026", null, "Hợp đồng", goodsCategoryId, goodsId, goodsName, null, null, null, uom, categoryName
        };
    }

    @Test
    @DisplayName("Dòng hàng hợp đồng: map đủ Số HĐ, ngày ký, trích yếu, loại hàng, hàng, năm SX, xuất xứ, mùa vụ")
    void getContractGoods_mapsRepositoryRows() {
        Object[] row = {
            "HD-01/2026", java.sql.Date.valueOf("2026-03-05"), "Hợp đồng mua gạo 2026",
            new BigDecimal("3"), new BigDecimal("11"), "Gạo hạt dài - tỷ lệ tấm 5% - Đông Xuân - 2026 - xuất xứ trong nước",
            new BigDecimal("2026"), "Việt Nam", "Đông Xuân"
        };
        when(bookRepository.findContractGoodsOptions()).thenReturn(List.<Object[]>of(row));

        List<PreservationContractGoodsDto> result = service.getContractGoods();

        assertThat(result).hasSize(1);
        PreservationContractGoodsDto dto = result.get(0);
        assertThat(dto.getContractNo()).isEqualTo("HD-01/2026");
        assertThat(dto.getContractDate()).isEqualTo(LocalDate.of(2026, 3, 5));
        assertThat(dto.getSummary()).isEqualTo("Hợp đồng mua gạo 2026");
        assertThat(dto.getGoodsCategoryId()).isEqualTo(3L);
        assertThat(dto.getGoodsId()).isEqualTo(11L);
        assertThat(dto.getGoodsName()).startsWith("Gạo hạt dài - tỷ lệ tấm 5%");
        assertThat(dto.getManufactureYear()).isEqualTo(2026);
        assertThat(dto.getOrigin()).isEqualTo("Việt Nam");
        assertThat(dto.getCropSeason()).isEqualTo("Đông Xuân");
    }

    @Test
    @DisplayName("Dòng hàng chưa gắn danh mục hàng / thiếu cột: cột trống map thành null, không lỗi")
    void getContractGoods_nullColumnsStayNull() {
        Object[] row = {"HD-02/2026", null, null, null, null, "Nhà bạt cứu sinh", null, null, null};
        when(bookRepository.findContractGoodsOptions()).thenReturn(List.<Object[]>of(row));

        PreservationContractGoodsDto dto = service.getContractGoods().get(0);

        assertThat(dto.getContractNo()).isEqualTo("HD-02/2026");
        assertThat(dto.getContractDate()).isNull();
        assertThat(dto.getGoodsId()).isNull();
        assertThat(dto.getGoodsCategoryId()).isNull();
        assertThat(dto.getGoodsName()).isEqualTo("Nhà bạt cứu sinh");
        assertThat(dto.getManufactureYear()).isNull();
        assertThat(dto.getOrigin()).isNull();
        assertThat(dto.getCropSeason()).isNull();
    }

    @Test
    @DisplayName("Chưa có hợp đồng nào: trả danh sách rỗng")
    void getContractGoods_emptyWhenNoContracts() {
        when(bookRepository.findContractGoodsOptions()).thenReturn(List.of());

        assertThat(service.getContractGoods()).isEmpty();
    }

    @Test
    @DisplayName("Tester 16/10: đơn vị tính của mặt hàng (mã AP_DOMAIN UNIT) giữ MÃ ở uom, TÊN (kg / Tấn) ở uomName; kèm tên loại hàng")
    void getContractGoods_resolvesUomCodeToName() {
        when(bookRepository.findUomNames()).thenReturn(List.<Object[]>of(
                new Object[] {"5", "kg"}, new Object[] {"11", "Tấn"}));
        when(bookRepository.findContractGoodsOptions()).thenReturn(List.<Object[]>of(
                line(new BigDecimal("3"), new BigDecimal("11"), "Gạo tẻ", "11", "Lương thực"),
                line(new BigDecimal("3"), new BigDecimal("12"), "Thóc tẻ", "5", "Lương thực")));

        List<PreservationContractGoodsDto> result = service.getContractGoods();

        assertThat(result.get(0).getUom()).isEqualTo("11");
        assertThat(result.get(0).getUomName()).isEqualTo("Tấn");
        assertThat(result.get(1).getUom()).isEqualTo("5");
        assertThat(result.get(1).getUomName()).isEqualTo("kg");
        assertThat(result.get(0).getGoodsCategoryName()).isEqualTo("Lương thực");
    }

    @Test
    @DisplayName("Mã ĐVT không có trong danh mục UNIT thì tên giữ nguyên mã; trống thì null")
    void getContractGoods_keepsUnknownUomText() {
        when(bookRepository.findContractGoodsOptions()).thenReturn(List.<Object[]>of(
                line(null, new BigDecimal("11"), "Gạo tẻ", "  99 ", null),
                line(null, new BigDecimal("12"), "Thóc tẻ", "   ", null)));

        List<PreservationContractGoodsDto> result = service.getContractGoods();

        assertThat(result.get(0).getUom()).isEqualTo("99");
        assertThat(result.get(0).getUomName()).isEqualTo("99");
        assertThat(result.get(1).getUom()).isNull();
        assertThat(result.get(1).getUomName()).isNull();
    }

    @Test
    @DisplayName("Dòng hợp đồng chưa gắn mặt hàng (GOODS_ID trống, tester 16/10 HĐ-2026-003): khớp ĐÚNG MỘT mặt hàng theo tên → lấy mặt hàng + loại hàng + đơn vị tính")
    void getContractGoods_matchesUnmappedLineByName() {
        when(bookRepository.findUomNames()).thenReturn(List.<Object[]>of(new Object[] {"11", "Tấn"}));
        when(goodsRepository.findByStatusOrderByGoodsNameAsc(1)).thenReturn(List.of(
                goods(11L, 3L, "Gạo tẻ", "11"), goods(21L, 4L, "Muối ăn", "5")));
        when(bookRepository.findContractGoodsOptions()).thenReturn(List.<Object[]>of(
                line(null, null, "  GẠO   TẺ ", null, null)));

        PreservationContractGoodsDto dto = service.getContractGoods().get(0);

        assertThat(dto.getGoodsId()).isEqualTo(11L);
        assertThat(dto.getGoodsCategoryId()).isEqualTo(3L);
        assertThat(dto.getUom()).isEqualTo("11");
        assertThat(dto.getUomName()).isEqualTo("Tấn");
    }

    @Test
    @DisplayName("Khớp tên mơ hồ (trùng tên ở 2 mặt hàng) hoặc không khớp: KHÔNG đoán — dòng giữ nguyên chưa gắn")
    void getContractGoods_leavesAmbiguousOrUnknownNamesUnmapped() {
        when(goodsRepository.findByStatusOrderByGoodsNameAsc(1)).thenReturn(List.of(
                goods(11L, 3L, "Gạo tẻ", "kg"), goods(12L, 5L, "gạo tẻ", "kg")));
        when(bookRepository.findContractGoodsOptions()).thenReturn(List.<Object[]>of(
                line(null, null, "Gạo tẻ", null, null),
                line(null, null, "Hàng không có trong danh mục", null, null)));

        List<PreservationContractGoodsDto> result = service.getContractGoods();

        for (PreservationContractGoodsDto dto : result) {
            assertThat(dto.getGoodsId()).isNull();
            assertThat(dto.getGoodsCategoryId()).isNull();
            assertThat(dto.getUom()).isNull();
        }
    }

    @Test
    @DisplayName("Dòng đã gắn mặt hàng thì KHÔNG bị khớp tên đè lên; danh mục hàng không bị tra khi mọi dòng đã gắn")
    void getContractGoods_doesNotTouchMappedLines() {
        when(bookRepository.findContractGoodsOptions()).thenReturn(List.<Object[]>of(
                line(new BigDecimal("3"), new BigDecimal("11"), "Gạo tẻ", "kg", "Lương thực")));

        PreservationContractGoodsDto dto = service.getContractGoods().get(0);

        assertThat(dto.getGoodsId()).isEqualTo(11L);
        verify(goodsRepository, never()).findByStatusOrderByGoodsNameAsc(1);
    }
}
