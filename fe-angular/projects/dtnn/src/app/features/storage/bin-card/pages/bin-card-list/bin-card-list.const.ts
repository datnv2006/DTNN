import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';
import { BIN_CARD_LABEL } from '../../constants/bin-card.const';

export interface BinCardColumnTemplates {
  date: TemplateRef<unknown>;
  qty: TemplateRef<unknown>;
  lineUnitPrice: TemplateRef<unknown>;
  lineQty: TemplateRef<unknown>;
  lineStockQty: TemplateRef<unknown>;
  direction: TemplateRef<unknown>;
  status: TemplateRef<unknown>;
  action: TemplateRef<unknown>;
}

const num = { tdClassName: 'text-right', thClassName: 'text-right' };
const center = { tdClassName: 'text-center', thClassName: 'text-center' };

/**
 * Cột bảng — đúng thứ tự tài liệu `the-kho.md` (tài liệu ghi cột Đơn giá 2 lần, giữ 1). STT và ô chọn
 * do `cdtnn-table` tự vẽ. Số phiếu hiển thị dạng chữ, KHÔNG liên kết — mở chi tiết qua icon Xem.
 */
export const BIN_CARD_LIST_COLUMNS = (t: BinCardColumnTemplates): ColumnDefinition[][] => [
  [
    { header: BIN_CARD_LABEL.goodsName, field: 'goodsName', width: '200px', index: 1 },
    { header: BIN_CARD_LABEL.uom, field: 'uom', width: '80px', index: 2 },
    { header: BIN_CARD_LABEL.contractNo, field: 'contractNo', width: '160px', index: 3 },
    {
      header: BIN_CARD_LABEL.contractDate,
      field: 'contractDate',
      width: '130px',
      customTemplate: t.date,
      ...center,
      index: 4,
    },
    { header: BIN_CARD_LABEL.branch, field: 'branchName', width: '160px', index: 5 },
    { header: BIN_CARD_LABEL.site, field: 'siteName', width: '150px', index: 6 },
    { header: BIN_CARD_LABEL.building, field: 'buildingName', width: '120px', index: 7 },
    { header: BIN_CARD_LABEL.compartment, field: 'compartmentName', width: '120px', index: 8 },
    { header: BIN_CARD_LABEL.lot, field: 'lotName', width: '100px', index: 9 },
    { header: BIN_CARD_LABEL.unitPrice, field: 'unitPrice', width: '130px', customTemplate: t.lineUnitPrice, ...num, index: 10 },
    {
      header: BIN_CARD_LABEL.cardDate,
      field: 'cardDate',
      width: '130px',
      customTemplate: t.date,
      ...center,
      index: 11,
    },
    {
      header: BIN_CARD_LABEL.voucherDirection,
      field: 'voucherDirection',
      width: '110px',
      customTemplate: t.direction,
      ...center,
      index: 12,
    },
    { header: BIN_CARD_LABEL.voucherNo, field: 'voucherNo', width: '160px', index: 13 },
    {
      header: BIN_CARD_LABEL.voucherDate,
      field: 'voucherDate',
      width: '130px',
      customTemplate: t.date,
      ...center,
      index: 14,
    },
    {
      header: BIN_CARD_LABEL.voucherIoDate,
      field: 'voucherIoDate',
      width: '130px',
      customTemplate: t.date,
      ...center,
      index: 15,
    },
    { header: BIN_CARD_LABEL.qty, field: 'qty', width: '150px', customTemplate: t.lineQty, ...num, index: 16 },
    { header: BIN_CARD_LABEL.stockQty, field: 'stockQty', width: '120px', customTemplate: t.lineStockQty, ...num, index: 17 },
    {
      header: 'common.status',
      field: 'approvalStatus',
      width: '130px',
      customTemplate: t.status,
      ...center,
      index: 18,
    },
    {
      header: 'common.action',
      field: '',
      width: '120px',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: t.action,
      index: 19,
    },
  ],
];
