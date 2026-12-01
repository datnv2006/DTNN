package com.fis.inventory.service.impl;

import com.fis.core.exception.BadRequestException;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.StockOrderGoodsDto;
import com.fis.inventory.repository.StockOrderGoodsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Chi tiết hàng theo Lệnh nhập kho: suy hạn bảo quản, chất lượng, trạng thái hàng (hanx 17/10 "tự suy theo chứng từ"). */
class StockOrderGoodsServiceImplTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 17);

    private StockOrderGoodsRepository repository;
    private StockOrderGoodsServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(StockOrderGoodsRepository.class);
        WarehouseTreeHelper tree = mock(WarehouseTreeHelper.class);
        when(tree.ancestorsOf(org.mockito.ArgumentMatchers.any())).thenReturn(Map.of());
        MessageHelper messages = mock(MessageHelper.class);
        when(messages.getMessage(anyString())).thenAnswer(c -> c.getArgument(0));
        service = new StockOrderGoodsServiceImpl(repository, tree, messages, TestCatalogs.execConfig());
        ReflectionTestUtils.setField(service, "nearExpiryDays", 90);
    }

    /** Một dòng repository: [0 movementId … 19 outForServiceCount] — xem javadoc {@link StockOrderGoodsRepository#movementsOf}. */
    private static Object[] row(LocalDate importDate, int detailCount, String remaining, LocalDate recordedDeadline,
                                Integer rank, String grade, String conclusion, int failed, Integer months) {
        return new Object[]{5L, 16L, 8L, "6968", "Gạo tẻ", "Lương thực", "kg", "PNK/0031/2026/CC-HN",
                importDate == null ? null : Date.valueOf(importDate), new BigDecimal("100"), (long) detailCount,
                new BigDecimal(remaining), recordedDeadline == null ? null : Date.valueOf(recordedDeadline),
                rank == null ? null : (long) rank, grade, conclusion, (long) failed,
                months == null ? null : (long) months, "ORDER", 0L};
    }

    private StockOrderGoodsDto.Item only(Object[] r) {
        when(repository.findOrder("LNK/0004", List.of("LNK"))).thenReturn(List.<Object[]>of(new Object[]{827L, "LNK/0004"}));
        when(repository.movementsOf(827L, List.of("PKNCL", "PKTCL"), List.of("LNK"))).thenReturn(List.<Object[]>of(r));
        return service.byOrder("LNK/0004").items().get(0);
    }

    @Test
    @DisplayName("Hạn bảo quản: chưa ghi thì = ngày nhập + thời hạn lưu kho (tháng) của mặt hàng; chất lượng = kết luận phiếu")
    void derivesDeadlineAndQuality() {
        var item = only(row(LocalDate.of(2026, 10, 13), 1, "100", null, 1, "Loại 1", "Đạt QCVN", 0, 24));

        assertThat(item.storageDeadline()).isEqualTo(LocalDate.of(2028, 10, 13));
        assertThat(item.deadlineSource()).isEqualTo("DERIVED");
        assertThat(item.quality()).isEqualTo("Đạt QCVN");
        assertThat(item.goodsCondition()).isEqualTo("NORMAL");
        assertThat(item.remainingQty()).isEqualByComparingTo("100");
    }

    @Test
    @DisplayName("Hạn đã ghi ở tồn chi tiết thắng hạn tự tính; chưa có phiếu chất lượng thì dùng phẩm cấp đã ghi")
    void recordedDeadlineWinsAndGradeFallback() {
        var item = only(row(LocalDate.of(2026, 1, 1), 1, "50", LocalDate.of(2030, 1, 1), 1, "Loại 2", null, 0, 6));

        assertThat(item.storageDeadline()).isEqualTo(LocalDate.of(2030, 1, 1));
        assertThat(item.deadlineSource()).isEqualTo("RECORDED");
        assertThat(item.quality()).isEqualTo("Loại 2");
    }

    @Test
    @DisplayName("Lần nhập chưa có tồn chi tiết (ghi sổ kiểu cũ): coi cả số nhập còn trong kho")
    void noDetailRowsKeepsImportedQty() {
        assertThat(only(row(TODAY, 0, "0", null, null, null, null, 0, null)).remainingQty()).isEqualByComparingTo("100");
    }

    @Test
    @DisplayName("Trạng thái hàng: hết hàng (bảo hành / đã xuất) > hết hạn > sắp hết hạn > chất lượng không đạt > bình thường")
    void conditionPriority() {
        BigDecimal some = BigDecimal.TEN;
        assertThat(service.condition(1L, true, BigDecimal.ZERO, TODAY.minusDays(1), true, TODAY)).isEqualTo("OUT_FOR_SERVICE");
        assertThat(service.condition(1L, false, BigDecimal.ZERO, TODAY.minusDays(1), true, TODAY)).isEqualTo("EXPORTED");
        assertThat(service.condition(1L, true, some, TODAY.minusDays(1), true, TODAY)).isEqualTo("EXPIRED");
        assertThat(service.condition(1L, false, some, TODAY.plusDays(90), true, TODAY)).isEqualTo("NEAR_EXPIRY");
        assertThat(service.condition(3L, false, some, null, false, TODAY)).isEqualTo("NEAR_EXPIRY");
        assertThat(service.condition(1L, false, some, TODAY.plusDays(91), true, TODAY)).isEqualTo("WARNING");
        assertThat(service.condition(2L, false, some, null, false, TODAY)).isEqualTo("WARNING");
        assertThat(service.condition(1L, true, some, TODAY.plusDays(91), false, TODAY)).isEqualTo("NORMAL");
        assertThat(service.condition(null, false, some, null, false, TODAY)).isEqualTo("NORMAL");
    }

    @Test
    @DisplayName("Số lệnh trống / quá dài: 400; lệnh không có (hoặc ngoài phạm vi dữ liệu): 404")
    void validatesOrderNo() {
        when(repository.findOrder("KHONG-CO", List.of("LNK"))).thenReturn(List.of());

        assertThatThrownBy(() -> service.byOrder("  ")).isInstanceOf(BadRequestException.class);
        String tooLongOrderNo = "x".repeat(51);
        assertThatThrownBy(() -> service.byOrder(tooLongOrderNo)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.byOrder("KHONG-CO")).isInstanceOf(NotFoundException.class);
    }
}
