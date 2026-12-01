import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

export interface MinistryOpeningStockColumnTemplates {
  date: TemplateRef<unknown>;
  dateTime: TemplateRef<unknown>;
  number: TemplateRef<unknown>;
  action: TemplateRef<unknown>;
}

/** Cột lưới theo md: STT (tự sinh) · Bộ/Ngành … Kho dự trữ · Ngày/Người tạo, Ngày/Người cập nhật · Thao tác (theo màn mẫu). */
export const MINISTRY_OPENING_STOCK_LIST_COLUMNS = (
  templates: MinistryOpeningStockColumnTemplates,
): ColumnDefinition[][] => [
  [
    { header: 'ministryOpeningStock.column.ministry', field: 'ministryLabel', width: '200px', index: 1 },
    {
      header: 'ministryOpeningStock.column.openingDate',
      field: 'openingDate',
      width: '150px',
      customTemplate: templates.date,
      index: 2,
    },
    { header: 'ministryOpeningStock.column.goodsCategory', field: 'goodsCategoryLabel', width: '200px', index: 3 },
    { header: 'ministryOpeningStock.column.goods', field: 'goodsLabel', width: '200px', index: 4 },
    { header: 'ministryOpeningStock.column.uom', field: 'uomLabel', width: '110px', index: 5 },
    {
      header: 'ministryOpeningStock.column.qty',
      field: 'qty',
      width: '140px',
      customTemplate: templates.number,
      index: 6,
    },
    {
      header: 'ministryOpeningStock.column.unitPrice',
      field: 'unitPrice',
      width: '150px',
      customTemplate: templates.number,
      index: 7,
    },
    {
      header: 'ministryOpeningStock.column.totalValue',
      field: 'totalValue',
      width: '170px',
      customTemplate: templates.number,
      index: 8,
    },
    { header: 'ministryOpeningStock.column.warehouse', field: 'warehouseLabel', width: '200px', index: 9 },
    {
      header: 'common.createdDate',
      field: 'createdAt',
      width: '170px',
      customTemplate: templates.dateTime,
      index: 10,
    },
    { header: 'common.createdBy', field: 'createdBy', width: '140px', index: 11 },
    {
      header: 'common.updatedDate',
      field: 'updatedAt',
      width: '170px',
      customTemplate: templates.dateTime,
      index: 12,
    },
    { header: 'common.updatedBy', field: 'updatedBy', width: '140px', index: 13 },
    {
      header: 'common.action',
      field: '',
      width: '130px',
      customTemplate: templates.action,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      isFrozen: true,
      index: 14,
    },
  ],
];
