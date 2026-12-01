package com.fis.inventory.service.impl;

import com.fis.common.model.Pagination;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.QualityCriteriaSetDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.GoodsCategory;
import com.fis.inventory.entity.QualityCriteriaSet;
import com.fis.inventory.model.mapper.QualityCriteriaMapper;
import com.fis.inventory.model.request.QualityCriteriaSetFilterRequest;
import com.fis.inventory.repository.GoodsCategoryRepository;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.QualityCriteriaItemRepository;
import com.fis.inventory.repository.QualityCriteriaSetMethodRepository;
import com.fis.inventory.repository.QualityCriteriaSetRepository;
import com.fis.inventory.repository.RegulationTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Danh sách bộ chỉ tiêu: mã hiển thị là MÃ HÀNG DTQG của mặt hàng (md "Yêu cầu về nhà kho" 12/10), và ô tìm nhanh
 * phải tìm được theo mã hàng đó. {@code CRITERIA_CODE} trong DB vẫn là mã nội bộ duy nhất nên cần tra danh mục hàng.
 */
class QualityCriteriaSearchTest {

    private static final long RICE = 8L;

    private QualityCriteriaSetRepository setRepository;
    private GoodsRepository goodsRepository;
    private QualityCriteriaServiceImpl service;

    @BeforeEach
    void setUp() {
        setRepository = mock(QualityCriteriaSetRepository.class);
        goodsRepository = mock(GoodsRepository.class);
        GoodsCategoryRepository categoryRepository = mock(GoodsCategoryRepository.class);
        QualityCriteriaSetMethodRepository methodRepository = mock(QualityCriteriaSetMethodRepository.class);
        QualityCriteriaMapper mapper = mock(QualityCriteriaMapper.class);
        MessageHelper messageHelper = mock(MessageHelper.class);
        when(messageHelper.getMessage(anyString())).thenAnswer(inv -> inv.getArgument(0));

        QualityCriteriaSet entity = QualityCriteriaSet.builder()
                .criteriaSetId(1L).criteriaCode("CTK-0001").criteriaSetName("Bộ nhà kho Gạo tẻ")
                .criteriaGroup("KHO").goodsCategoryId(2L).goodsId(RICE).status(1).build();
        when(setRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(List.of(entity)));
        when(mapper.toDto(any(QualityCriteriaSet.class))).thenAnswer(inv -> {
            QualityCriteriaSet e = inv.getArgument(0);
            return QualityCriteriaSetDto.builder().criteriaSetId(e.getCriteriaSetId()).criteriaCode(e.getCriteriaCode())
                    .goodsCategoryId(e.getGoodsCategoryId()).goodsId(e.getGoodsId()).build();
        });
        when(methodRepository.findByCriteriaSetIdOrderBySortOrderAscSetMethodIdAsc(any())).thenReturn(List.of());
        when(categoryRepository.findByIdIn(anyList())).thenReturn(List.of(
                GoodsCategory.builder().id(2L).categoryName("Lương thực").build()));
        when(goodsRepository.findByGoodsIdIn(anyList())).thenReturn(List.of(
                Goods.builder().goodsId(RICE).goodsCode("0101").goodsName("Gạo tẻ").build()));

        service = new QualityCriteriaServiceImpl(setRepository, mock(QualityCriteriaItemRepository.class), methodRepository,
                categoryRepository, goodsRepository, mock(RegulationTypeRepository.class), new QualityCriteriaExcelHelper(), mapper,
                messageHelper);
    }

    private SearchRequest<QualityCriteriaSetFilterRequest> request(QualityCriteriaSetFilterRequest filter) {
        SearchRequest<QualityCriteriaSetFilterRequest> request = new SearchRequest<>();
        request.setFilter(filter);
        Pagination pagination = new Pagination();
        pagination.setPage(1);
        pagination.setSize(6);
        request.setPagination(pagination);
        return request;
    }

    @Test
    @DisplayName("Dòng danh sách mang Mã hàng DTQG của mặt hàng để FE hiển thị làm Mã bộ chỉ tiêu")
    void searchSets_returnsGoodsCodeOfTheGoods() {
        PageableResponse<QualityCriteriaSetDto> page = service.searchSets(request(new QualityCriteriaSetFilterRequest()));

        assertThat(page.getContent()).singleElement().satisfies(row -> {
            assertThat(row.getGoodsCode()).isEqualTo("0101");
            assertThat(row.getGoodsName()).isEqualTo("Gạo tẻ");
            assertThat(row.getCriteriaCode()).isEqualTo("CTK-0001");
        });
    }

    @Test
    @DisplayName("Ô tìm nhanh có chữ: tra danh mục hàng theo mã để tìm được bộ khi gõ mã hàng")
    void searchSets_keywordLooksUpGoodsByCode() {
        QualityCriteriaSetFilterRequest filter = new QualityCriteriaSetFilterRequest();
        filter.setKeyword(" 0101 ");

        service.searchSets(request(filter));

        verify(goodsRepository).findByGoodsCodeContainingIgnoreCase("0101");
    }

    @Test
    @DisplayName("Không gõ từ khoá thì không tốn truy vấn tra mã hàng")
    void searchSets_noKeyword_skipsGoodsCodeLookup() {
        service.searchSets(request(new QualityCriteriaSetFilterRequest()));

        verify(goodsRepository, never()).findByGoodsCodeContainingIgnoreCase(anyString());
    }
}
