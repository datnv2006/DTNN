import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

/** Cột Thao tác là cột CUỐI + `isFrozen` + header `common.action` (Rule §11.1). */
export const REPORT_GROUP_LIST_COLUMNS = (
  statusTemplate: TemplateRef<unknown>,
  dateTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    { header: 'reportGroup.column.code', field: 'code', isShowSort: true, width: '160px', index: 1 },
    { header: 'reportGroup.column.name', field: 'name', isShowSort: true, width: '260px', index: 2 },
    { header: 'reportGroup.column.parentName', field: 'parentName', width: '220px', index: 3 },
    { header: 'reportGroup.column.description', field: 'description', width: '280px', index: 4 },
    { header: 'common.status', field: 'status', width: '140px', customTemplate: statusTemplate, index: 5 },
    { header: 'common.createdBy', field: 'createdBy', width: '140px', index: 6 },
    { header: 'common.createdDate', field: 'createdAt', width: '160px', customTemplate: dateTemplate, index: 7 },
    {
      header: 'common.action',
      field: '',
      width: '120px',
      isFrozen: true,
      customTemplate: actionTemplate,
      index: 8,
    },
  ],
];
