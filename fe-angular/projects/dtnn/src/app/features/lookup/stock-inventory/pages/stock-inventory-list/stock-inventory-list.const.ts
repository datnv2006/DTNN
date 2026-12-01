import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

/** Cột số căn phải (Rule §11.4) — đi cùng `.si-col-number` trong `.scss`. */
const NUMBER = 'text-right si-col-nowrap';
const CENTER = 'text-center si-col-nowrap';

/**
 * Vùng E — 11 cột theo `tra-cuu-hang-ton-kho.md` §7.2. Cột STT bật bằng `props.isShowOrder`.
 * Màn chỉ đọc nên không có cột Thao tác; *SL tồn* của hàng có serial là liên kết mở vùng F.
 */
export const STOCK_INVENTORY_COLUMNS = (
  totalQtyTemplate: TemplateRef<unknown>,
  numberTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
      header: 'stockInventory.column.goodsCategory',
      field: 'goodsCategoryName',
      isShowSort: true,
      width: '180px',
      index: 1,
    },
    { header: 'stockInventory.column.goodsName', field: 'goodsName', isShowSort: true, width: '220px', index: 2 },
    { header: 'stockInventory.column.branch', field: 'branchName', isShowSort: true, width: '200px', index: 3 },
    { header: 'stockInventory.column.site', field: 'siteName', isShowSort: true, width: '240px', index: 4 },
    { header: 'stockInventory.column.building', field: 'buildingName', isShowSort: true, width: '140px', index: 5 },
    {
      header: 'stockInventory.column.compartment',
      field: 'compartmentName',
      isShowSort: true,
      width: '140px',
      index: 6,
    },
    { header: 'stockInventory.column.lot', field: 'lotName', isShowSort: true, width: '120px', index: 7 },
    {
      header: 'stockInventory.column.totalQty',
      field: 'totalQty',
      isShowSort: true,
      width: '120px',
      customTemplate: totalQtyTemplate,
      tdClassName: NUMBER,
      thClassName: NUMBER,
      index: 8,
    },
    {
      header: 'stockInventory.column.availableQty',
      field: 'availableQty',
      isShowSort: true,
      width: '140px',
      customTemplate: numberTemplate,
      tdClassName: NUMBER,
      thClassName: NUMBER,
      index: 9,
    },
    {
      header: 'stockInventory.column.holdQty',
      field: 'holdQty',
      isShowSort: true,
      width: '120px',
      customTemplate: numberTemplate,
      tdClassName: NUMBER,
      thClassName: NUMBER,
      index: 10,
    },
    {
      header: 'stockInventory.column.uom',
      field: 'uom',
      width: '90px',
      tdClassName: CENTER,
      thClassName: CENTER,
      index: 11,
    },
  ],
];

/** Vùng F — §8.3. Ngày và trạng thái căn giữa (Rule §11.4). */
export const STOCK_INVENTORY_SERIAL_COLUMNS = (
  dateTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  reasonTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    { header: 'stockInventory.serial.serialNo', field: 'serialNo', width: '200px', index: 1 },
    {
      header: 'stockInventory.serial.warrantyFrom',
      field: 'warrantyStartDate',
      width: '160px',
      customTemplate: dateTemplate,
      tdClassName: CENTER,
      thClassName: CENTER,
      index: 2,
    },
    {
      header: 'stockInventory.serial.warrantyTo',
      field: 'warrantyEndDate',
      width: '160px',
      customTemplate: dateTemplate,
      tdClassName: CENTER,
      thClassName: CENTER,
      index: 3,
    },
    {
      header: 'stockInventory.serial.exportStatus',
      field: 'exportable',
      width: '140px',
      customTemplate: statusTemplate,
      tdClassName: CENTER,
      thClassName: CENTER,
      index: 4,
    },
    {
      header: 'stockInventory.serial.reason',
      field: 'holdReason',
      width: '200px',
      customTemplate: reasonTemplate,
      index: 5,
    },
  ],
];
