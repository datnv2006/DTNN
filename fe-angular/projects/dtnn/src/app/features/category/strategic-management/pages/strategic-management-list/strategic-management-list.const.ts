import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

export const STRATEGIC_LIST_COLUMNS = (
  codeTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  dateTemplate: TemplateRef<unknown>,
  updatedAtTemplate: TemplateRef<unknown>,
  reserveTargetTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
      header: 'strategic.column.code',
      field: 'code',
      isShowSort: true,
      width: '160px',
      customTemplate: codeTemplate,
      index: 1,
    },
    { header: 'strategic.column.name', field: 'name', isShowSort: true, width: '240px', index: 2 },
    { header: 'strategic.column.categoryName', field: 'categoryName', isShowSort: true, width: '180px', index: 3 },
    { header: 'strategic.column.goodsName', field: 'goodsName', isShowSort: true, width: '180px', index: 4 },
    { header: 'strategic.column.goodsCode', field: 'goodsCode', isShowSort: true, width: '180px', index: 5 },
    { header: 'strategic.column.planningYear', field: 'planningYear', isShowSort: true, width: '180px', index: 6 },
    {
      header: 'strategic.column.startingFrom',
      field: 'startingFrom',
      isShowSort: true,
      width: '180px',
      customTemplate: dateTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 7,
    },
    {
      header: 'strategic.column.startingTo',
      field: 'startingTo',
      isShowSort: true,
      width: '180px',
      customTemplate: dateTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 8,
    },
    { header: 'strategic.column.responsibleUnitName', field: 'responsibleUnitName', isShowSort: true, width: '240px', index: 9 },
    {
      header: 'strategic.column.reserveTarget',
      field: 'reserveTarget',
      isShowSort: true,
      width: '240px',
      customTemplate: reserveTargetTemplate,
      index: 10,
    },
   
       {
      header: 'common.updatedDate',
      field: 'updatedAt',
      width: '170px',
      customTemplate: updatedAtTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 11,
    },

    { header: 'common.updatedBy', field: 'updatedBy', width: '140px', index: 12 },

     {
      header: 'common.status',
      field: 'status',
      width: '140px',
      customTemplate: statusTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 13,
    },
    {
      header: 'common.action',
      field: '',
      width: '140px',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: actionTemplate,
      index: 14,
    },

  ],
];
