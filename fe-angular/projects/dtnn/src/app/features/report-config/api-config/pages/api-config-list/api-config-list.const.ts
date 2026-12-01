import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

/** Cột Thao tác là cột CUỐI + `isFrozen` + header `common.action` (Rule §11.1). */
export const API_CONFIG_LIST_COLUMNS = (
  typeTemplate: TemplateRef<unknown>,
  paramTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    { header: 'reportApi.column.code', field: 'code', isShowSort: true, width: '160px', index: 1 },
    { header: 'reportApi.column.name', field: 'name', isShowSort: true, width: '240px', index: 2 },
    { header: 'reportApi.column.type', field: 'type', width: '140px', customTemplate: typeTemplate, index: 3 },
    { header: 'reportApi.column.contents', field: 'contents', width: '320px', index: 4 },
    { header: 'reportApi.column.paramCodes', field: 'paramCodes', width: '200px', customTemplate: paramTemplate, index: 5 },
    { header: 'common.status', field: 'status', width: '140px', customTemplate: statusTemplate, index: 6 },
    {
      header: 'common.action',
      field: '',
      width: '120px',
      isFrozen: true,
      customTemplate: actionTemplate,
      index: 7,
    },
  ],
];
