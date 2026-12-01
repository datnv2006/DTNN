import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Cột bảng "Danh sách tham số" trong dialog Cấu hình tham số.
 *
 * Theo Rule/frontend-angular.md: §11.1 — cột **Thao tác** là cột cuối, ghim phải, header
 * `common.action`; §11.4 — trường số căn phải. Cột Thao tác: bề rộng do core tự co theo số nút thật (tối thiểu = chữ tiêu đề),
 * không khai `width` ở đây.
 */
export const PARAMETER_LIST_COLUMNS = (
  positionTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
      header: 'reportParameter.column.position',
      field: 'positionX',
      width: '90px',
      customTemplate: positionTemplate,
      tdClassName: 'text-right',
      thClassName: 'text-right',
      index: 1,
    },
    { header: 'reportParameter.column.hiddenName', field: 'hiddenName', width: '180px', index: 2 },
    { header: 'reportParameter.column.name', field: 'name', width: '180px', index: 3 },
    { header: 'reportParameter.column.elementType', field: 'elementType', width: '120px', index: 4 },
    {
      header: 'common.action',
      field: '',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: actionTemplate,
      index: 5,
    },
  ],
];
