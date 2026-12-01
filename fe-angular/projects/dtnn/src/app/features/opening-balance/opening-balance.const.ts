import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

/** Đã chốt ⇒ bỏ cột Thao tác (bảng chỉ đọc). Cột theo md: Điểm kho · Nhà kho · Ngăn · Lô · Mặt hàng · Đơn giá · ĐVT · Số lượng · Tích lượng kho sử dụng (m²). */
export const OPENING_BALANCE_COLUMNS = (
  number: TemplateRef<unknown>,
  action: TemplateRef<unknown>,
  withAction = true,
): ColumnDefinition[][] => [
  [
    { header: 'openingBalance.field.site', field: 'siteName', width: '130px', index: 1 },
    { header: 'openingBalance.field.building', field: 'buildingName', width: '130px', index: 2 },
    { header: 'openingBalance.field.compartment', field: 'compartmentName', width: '100px', index: 3 },
    { header: 'openingBalance.field.lot', field: 'lotName', width: '90px', index: 4 },
    { header: 'openingBalance.field.goods', field: 'goodsLabel', width: '180px', index: 5 },
    {
      header: 'openingBalance.field.unitPrice',
      field: 'unitPrice',
      width: '100px',
      customTemplate: number,
      tdClassName: 'text-right',
      index: 6,
    },
    { header: 'openingBalance.field.uom', field: 'uomLabel', width: '60px', index: 7 },
    {
      header: 'openingBalance.field.qty',
      field: 'qty',
      width: '90px',
      customTemplate: number,
      tdClassName: 'text-right',
      index: 8,
    },
    {
      header: 'openingBalance.field.usedArea',
      field: 'usedArea',
      width: '110px',
      customTemplate: number,
      tdClassName: 'text-right',
      index: 9,
    },
    {
      header: 'common.action',
      field: '',
      width: '90px',
      customTemplate: action,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      isFrozen: true,
      index: 10,
    },
  ].filter((c) => withAction || c.customTemplate !== action),
];
