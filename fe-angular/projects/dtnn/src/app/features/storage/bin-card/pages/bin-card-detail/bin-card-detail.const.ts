import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';
import { BIN_CARD_LABEL } from '../../constants/bin-card.const';

export interface BinCardLineColumnTemplates {
  uom: TemplateRef<unknown>;
  qty: TemplateRef<unknown>;
}

/** Cột Bảng chi tiết (readonly) — STT do `cdtnn-table` tự vẽ (`isShowOrder`). */
export const BIN_CARD_LINE_COLUMNS = (templates: BinCardLineColumnTemplates): ColumnDefinition[][] => [
  [
    { header: BIN_CARD_LABEL.goodsName, field: 'goodsName', index: 1 },
    { header: BIN_CARD_LABEL.goodsCode, field: 'goodsCode', width: '140px', index: 2 },
    {
      header: BIN_CARD_LABEL.uom,
      field: 'uom',
      width: '90px',
      customTemplate: templates.uom,
      tdClassName: 'text-center',
      index: 3,
    },
    {
      header: BIN_CARD_LABEL.unitPrice,
      field: 'unitPrice',
      width: '140px',
      customTemplate: templates.qty,
      tdClassName: 'text-right',
      thClassName: 'text-right',
      index: 4,
    },
    {
      header: BIN_CARD_LABEL.lineQty,
      field: 'qty',
      width: '140px',
      customTemplate: templates.qty,
      tdClassName: 'text-right',
      thClassName: 'text-right',
      index: 5,
    },
    {
      header: BIN_CARD_LABEL.stockQty,
      field: 'stockQty',
      width: '140px',
      customTemplate: templates.qty,
      tdClassName: 'text-right',
      thClassName: 'text-right',
      index: 6,
    },
  ],
];
