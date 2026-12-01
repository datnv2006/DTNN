import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';
import { STOCK_CARD_LABEL } from '../../constants/stock-card.const';

export interface StockCardLineColumnTemplates {
  uom: TemplateRef<unknown>;
  unitPrice: TemplateRef<unknown>;
  qty: TemplateRef<unknown>;
  actualQty: TemplateRef<unknown>;
  actualQtyHeader: TemplateRef<unknown>;
}

/**
 * Cột Bảng chi tiết — STT do `cdtnn-table` tự vẽ (`isShowOrder`). Đơn giá theo từng dòng (thẻ chọn được nhiều
 * đơn giá, mỗi đơn giá một dòng); cột Số thực tế là ô nhập khi không ở chế độ xem.
 */
export const STOCK_CARD_LINE_COLUMNS = (templates: StockCardLineColumnTemplates): ColumnDefinition[][] => [
  [
    { header: STOCK_CARD_LABEL.goodsName, field: 'goodsName', index: 1 },
    { header: STOCK_CARD_LABEL.goodsCode, field: 'goodsCode', width: '140px', index: 2 },
    { header: STOCK_CARD_LABEL.uom, field: 'uom', width: '100px', customTemplate: templates.uom, index: 3 },
    {
      header: STOCK_CARD_LABEL.unitPrice,
      field: 'unitPrice',
      width: '140px',
      customTemplate: templates.unitPrice,
      tdClassName: 'text-right',
      thClassName: 'text-right',
      index: 4,
    },
    {
      header: STOCK_CARD_LABEL.bookQty,
      field: 'bookQty',
      width: '160px',
      customTemplate: templates.qty,
      tdClassName: 'text-right',
      thClassName: 'text-right',
      index: 5,
    },
    {
      header: STOCK_CARD_LABEL.actualQty,
      field: 'actualQty',
      width: '180px',
      customTemplate: templates.actualQty,
      headerTemplate: templates.actualQtyHeader,
      tdClassName: 'text-right',
      thClassName: 'text-right',
      index: 6,
    },
  ],
];
