import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

export const GOODS_COMPONENT_LIST_COLUMNS = (
  codeColTemplate: TemplateRef<unknown>,
  statusColTemplate: TemplateRef<unknown>,
  dateColTemplate: TemplateRef<unknown>,
  actionColTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    { header: 'goodsComponent.column.code', field: 'code', width: '160px', customTemplate: codeColTemplate, index: 1 },
    { header: 'goodsComponent.column.name', field: 'name', width: '280px', index: 2 },
    {
      header: 'common.status',
      field: 'status',
      width: '140px',
      customTemplate: statusColTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 3,
    },
    { header: 'common.updatedBy', field: 'updatedBy', width: '150px', index: 4 },
    {
      header: 'common.updatedDate',
      field: 'updatedAt',
      width: '160px',
      customTemplate: dateColTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 5,
    },
    {
      header: 'common.action',
      field: '',
      width: '120px',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: actionColTemplate,
      index: 6,
    },
  ],
];
