import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Cột bảng "Danh sách mẫu in" trong tab Biến thể template — cùng khuôn với `PARAMETER_LIST_COLUMNS`.
 * Cột Thao tác: cuối, ghim phải, header `common.action`, bề rộng do core tự co theo số nút.
 */
export const TEMPLATE_VARIANT_COLUMNS = (
  scriptApplyTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    { header: 'reportTemplate.column.name', field: 'name', width: '180px', index: 1 },
    {
      header: 'reportTemplate.column.scriptApply',
      field: 'scriptApply',
      width: '220px',
      customTemplate: scriptApplyTemplate,
      // Biểu thức MVEL dài phải xuống dòng (break-all) — để core cắt 1 dòng thì mất nội dung.
      noEllipsis: true,
      index: 2,
    },
    {
      header: 'common.action',
      field: '',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: actionTemplate,
      index: 3,
    },
  ],
];
