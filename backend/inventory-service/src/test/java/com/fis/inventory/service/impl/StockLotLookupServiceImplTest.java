package com.fis.inventory.service.impl;

import com.fis.inventory.dto.StockLotGoodsDto;
import com.fis.inventory.repository.StockLotGoodsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tên hàng theo Lô của Phiếu kiểm tra chất lượng: chỉ tra khi kiểm tra trong kho, lô trống ⇒ rỗng để FE giữ ô. */
class StockLotLookupServiceImplTest {

    private StockLotGoodsRepository repository;
    private StockLotLookupServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(StockLotGoodsRepository.class);
        service = new StockLotLookupServiceImpl(repository);
    }

    @Test
    @DisplayName("Trước khi nhập kho (0) hoặc thiếu loại kiểm tra: không tra, trả rỗng")
    void skipsBeforeImport() {
        assertThat(service.lotGoods("5", "0")).isEqualTo(StockLotGoodsDto.builder().build());
        assertThat(service.lotGoods("5", " ")).isEqualTo(StockLotGoodsDto.builder().build());
        assertThat(service.lotGoods("5", null)).isEqualTo(StockLotGoodsDto.builder().build());
        verify(repository, never()).goodsInLots(any());
    }

    @Test
    @DisplayName("Kiểm tra trong kho: lấy mặt hàng tồn lớn nhất, bỏ lô sai định dạng, số lượng bỏ số 0 thừa")
    void picksTopGoods() {
        when(repository.goodsInLots(any())).thenReturn(List.<Object[]>of(
                new Object[]{8L, "Gạo tẻ", new BigDecimal("500.000")},
                new Object[]{21L, "Thóc tẻ", new BigDecimal("120")}));

        StockLotGoodsDto result = service.lotGoods("227, abc ,229%2C230", "1");

        assertThat(result.getGoodsId()).isEqualTo(8L);
        assertThat(result.getGoodsName()).isEqualTo("Gạo tẻ");
        assertThat(result.getQty()).hasToString("500");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<Long>> lots = ArgumentCaptor.forClass(Collection.class);
        verify(repository).goodsInLots(lots.capture());
        assertThat(Set.copyOf(lots.getValue())).containsExactlyInAnyOrder(227L, 229L, 230L);
    }

    @Test
    @DisplayName("Lô không có hàng hoặc không có lô hợp lệ: trả rỗng")
    void emptyWhenNothingFound() {
        when(repository.goodsInLots(any())).thenReturn(List.of());
        assertThat(service.lotGoods("145", "2")).isEqualTo(StockLotGoodsDto.builder().build());
        assertThat(service.lotGoods("abc", "2")).isEqualTo(StockLotGoodsDto.builder().build());
        assertThat(service.lotGoods(null, "2")).isEqualTo(StockLotGoodsDto.builder().build());
    }
}
