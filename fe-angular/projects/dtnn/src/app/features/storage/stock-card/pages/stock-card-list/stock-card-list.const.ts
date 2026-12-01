import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';
import { STOCK_CARD_LABEL } from '../../constants/stock-card.const';

export interface StockCardColumnTemplates {
  link: TemplateRef<unknown>;
  date: TemplateRef<unknown>;
  qty: TemplateRef<unknown>;
  status: TemplateRef<unknown>;
  action: TemplateRef<unknown>;
}

/**
 * Cột bảng — đúng thứ tự header của prototype (`The-kiem-ke-luong-thuc/index.html`), STT và ô chọn do
 * `cdtnn-table` tự vẽ (`isShowOrder` / `isShowCheckBox`).
 */
export const STOCK_CARD_LIST_COLUMNS = (templates: StockCardColumnTemplates): ColumnDefinition[][] => [
  [
    {
      header: STOCK_CARD_LABEL.cutoffTime,
      field: 'cutoffTime',
      width: '160px',
      customTemplate: templates.link,
      index: 1,
    },
    { header: STOCK_CARD_LABEL.goodsName, field: 'goodsName', width: '180px', index: 2 },
    { header: STOCK_CARD_LABEL.branch, field: 'branchName', width: '160px', index: 3 },
    { header: STOCK_CARD_LABEL.site, field: 'siteName', width: '150px', index: 4 },
    { header: STOCK_CARD_LABEL.building, field: 'buildingName', width: '120px', index: 5 },
    { header: STOCK_CARD_LABEL.compartment, field: 'compartmentName', width: '120px', index: 6 },
    { header: STOCK_CARD_LABEL.lot, field: 'lotName', width: '100px', index: 7 },
    {
      header: STOCK_CARD_LABEL.unitPrice,
      field: 'unitPrice',
      width: '130px',
      customTemplate: templates.qty,
      tdClassName: 'text-right',
      thClassName: 'text-right',
      index: 8,
    },
    {
      header: STOCK_CARD_LABEL.bookQty,
      field: 'totalBookQty',
      width: '150px',
      customTemplate: templates.qty,
      tdClassName: 'text-right',
      thClassName: 'text-right',
      index: 9,
    },
    {
      header: STOCK_CARD_LABEL.actualQty,
      field: 'totalQty',
      width: '150px',
      customTemplate: templates.qty,
      tdClassName: 'text-right',
      thClassName: 'text-right',
      index: 10,
    },
    { header: STOCK_CARD_LABEL.uom, field: 'uom', width: '80px', index: 11 },
    {
      header: STOCK_CARD_LABEL.cardDate,
      field: 'cardDate',
      width: '130px',
      customTemplate: templates.date,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 12,
    },
    {
      header: 'common.status',
      field: 'approvalStatus',
      width: '130px',
      customTemplate: templates.status,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 13,
    },
    {
      header: 'common.action',
      field: '',
      width: '120px',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: templates.action,
      index: 14,
    },
  ],
];
