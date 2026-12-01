package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeGridConfigDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

/**
 * Chứng từ có tác động kho phải khai đủ 4 khoá hệ thống (GOODS_ID · WAREHOUSE_ID · ACTUAL_QTY · UOM) trong
 * MỘT lưới — cau-hinh-chung-tu.md §4.2, §5. Chặn lúc gửi duyệt.
 */
@ExtendWith(MockitoExtension.class)
class StockKeyRequirementValidatorTest {

    @Mock
    private MessageHelper messageHelper;

    private StockKeyRequirementValidator validator;

    @BeforeEach
    void setUp() {
        validator = new StockKeyRequirementValidator(messageHelper);
    }

    private static DocTypeGridConfigDto grid(String... cols) {
        DocTypeGridConfigDto grid = new DocTypeGridConfigDto();
        grid.setGridKey("GOODS");
        grid.setCols(List.of(cols));
        return grid;
    }

    private static DocTypeConfigDto config(String stockEffect, DocTypeGridConfigDto... grids) {
        DocTypeConfigDto config = new DocTypeConfigDto();
        config.setCode("PNK");
        config.setName("Phiếu nhập kho");
        config.setStockEffect(stockEffect);
        config.setGrids(List.of(grids));
        return config;
    }

    @Test
    void noStockEffect_needsNoSystemKeys() {
        assertThatCode(() -> validator.validate(config("NONE"))).doesNotThrowAnyException();
        assertThatCode(() -> validator.validate(config(null))).doesNotThrowAnyException();
        assertThatCode(() -> validator.validate(null)).doesNotThrowAnyException();
    }

    @Test
    void stockEffect_withAllFourKeysInOneGrid_passes() {
        assertThatCode(() -> validator.validate(
                config("IN", grid("GOODS_ID", "WAREHOUSE_ID", "ACTUAL_QTY", "UOM", "UNIT_PRICE"))))
                .doesNotThrowAnyException();
    }

    @Test
    void stockEffect_matchesKeysIgnoringCase() {
        assertThatCode(() -> validator.validate(config("OUT", grid("goods_id", "warehouse_id", "actual_qty", "uom"))))
                .doesNotThrowAnyException();
    }

    @Test
    void stockEffect_withAKeyMissing_throws() {
        var invalidInput1 = config("IN", grid("GOODS_ID", "WAREHOUSE_ID", "ACTUAL_QTY"));
        assertThatThrownBy(() -> validator.validate(invalidInput1))
                .isInstanceOf(ValidationException.class);

        verify(messageHelper).getMessage(
                "docType.stock.systemKeysMissing", "Phiếu nhập kho", "GOODS_ID · WAREHOUSE_ID · ACTUAL_QTY · UOM");
    }

    @Test
    void stockEffect_withKeysSpreadOverTwoGrids_throws() {
        // V_DOC_LINE đọc các khoá từ MỘT lưới; khoá rải ở hai lưới không ghi được STOCK_MOVEMENT.
        var invalidInput2 = config("ADJUST", grid("GOODS_ID", "WAREHOUSE_ID"), grid("ACTUAL_QTY", "UOM"));
        assertThatThrownBy(() -> validator.validate(invalidInput2))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void stockEffect_withoutAnyGrid_throws() {
        var invalidInput3 = config("TRANSFER");
        assertThatThrownBy(() -> validator.validate(invalidInput3)).isInstanceOf(ValidationException.class);
    }
}
