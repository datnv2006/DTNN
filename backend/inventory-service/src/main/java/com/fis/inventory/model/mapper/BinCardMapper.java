package com.fis.inventory.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.inventory.dto.BinCardDto;
import com.fis.inventory.dto.BinCardLineDto;
import com.fis.inventory.entity.StockCard;
import com.fis.inventory.entity.StockLedger;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * Map StockCard / StockLedger (entity) <-> DTO Thẻ kho.
 *
 * <p>Số lượng nhập/xuất của dòng nằm ở IN_QTY hoặc OUT_QTY theo Loại phiếu nên service tự gán
 * {@code qty}; Tồn ở BOOK_QTY.</p>
 */
@Mapper(config = MapstructConfig.class)
public interface BinCardMapper {

    BinCardDto toDto(StockCard entity);

    StockCard toEntity(BinCardDto dto);

    @Mapping(target = "stockQty", source = "bookQty")
    BinCardLineDto toLineDto(StockLedger entity);

    List<BinCardLineDto> toLineDtos(List<StockLedger> entities);
}
