import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

/** Đi cùng `white-space: nowrap` trong `ministry-list.component.scss` (cột ngày không rớt dòng). */
const NOWRAP = 'ministry-col-nowrap';
const CENTER = `text-center ${NOWRAP}`;
const RIGHT = 'text-right';

export interface MinistryListTemplates {
  /** Ngày thuần `dd/MM/yyyy`. */
  date: TemplateRef<unknown>;
  /** `dd/MM/yyyy HH:mm:ss`. */
  dateTime: TemplateRef<unknown>;
  number: TemplateRef<unknown>;
  action: TemplateRef<unknown>;
}

/**
 * Cột đúng thứ tự md: STT (bật bằng `props.isShowOrder`) · Bộ/Ngành · Ngày nhập/xuất · Loại ·
 * Danh mục hàng DTQG · Tên hàng · ĐVT · Số lượng · Đơn giá · Giá trị · Kho dự trữ · Ngày tạo · Người tạo ·
 * Ngày cập nhật · Người cập nhật · Thao tác (ghim phải, §11.1). Chữ trái · số phải · ngày giữa (§11.4).
 * `i18n` = `ministryImport` | `ministryExport` (nhãn Ngày/Loại khác nhau giữa 2 màn).
 */
export const ministryListColumns = (i18n: string, t: MinistryListTemplates): ColumnDefinition[][] => [
  [
    { header: `${i18n}.column.ministry`, field: 'ministryLabel', width: '200px', index: 1 },
    {
      header: `${i18n}.column.date`,
      field: 'date',
      width: '130px',
      noEllipsis: true,
      customTemplate: t.date,
      tdClassName: CENTER,
      thClassName: CENTER,
      index: 2,
    },
    { header: `${i18n}.column.method`, field: 'methodLabel', width: '180px', index: 3 },
    { header: `${i18n}.column.category`, field: 'categoryLabel', width: '200px', index: 4 },
    { header: `${i18n}.column.goods`, field: 'goodsLabel', width: '220px', index: 5 },
    { header: `${i18n}.column.uom`, field: 'uom', width: '110px', index: 6 },
    {
      header: `${i18n}.column.qty`,
      field: 'qty',
      width: '130px',
      customTemplate: t.number,
      tdClassName: RIGHT,
      thClassName: RIGHT,
      index: 7,
    },
    {
      header: `${i18n}.column.unitPrice`,
      field: 'unitPrice',
      width: '150px',
      customTemplate: t.number,
      tdClassName: RIGHT,
      thClassName: RIGHT,
      index: 8,
    },
    {
      header: `${i18n}.column.amount`,
      field: 'amount',
      width: '170px',
      customTemplate: t.number,
      tdClassName: RIGHT,
      thClassName: RIGHT,
      index: 9,
    },
    { header: `${i18n}.column.warehouse`, field: 'warehouseLabel', width: '220px', index: 10 },
    {
      header: 'common.createdDate',
      field: 'createdAt',
      width: '180px',
      noEllipsis: true,
      customTemplate: t.dateTime,
      tdClassName: CENTER,
      thClassName: CENTER,
      index: 11,
    },
    { header: 'common.createdBy', field: 'createdBy', width: '160px', index: 12 },
    {
      header: 'common.updatedDate',
      field: 'updatedAt',
      width: '180px',
      noEllipsis: true,
      customTemplate: t.dateTime,
      tdClassName: CENTER,
      thClassName: CENTER,
      index: 13,
    },
    { header: 'common.updatedBy', field: 'updatedBy', width: '160px', index: 14 },
    { header: 'common.action', field: '', isFrozen: true, alignFrozen: 'right', customTemplate: t.action, index: 15 },
  ],
];
