import {
  TemplateRef,
} from '@angular/core';

import {
  ColumnDefinition,
} from '@cdtnn-core/ui';


export const DOC_TYPE_LIST_COLUMNS = (
  codeTemplate: TemplateRef<unknown>,
  updatedAtTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [

  [
    {
      header: 'docType.column.code',

      field: 'code',

      isShowSort: true,

      customTemplate: codeTemplate,

      index: 1,
    },

    {
      header: 'docType.column.name',

      field: 'name',

      isShowSort: true,

      index: 2,
    },

    {
      header: 'docType.column.updatedAt',

      field: 'updatedAt',

      isShowSort: true,
      customTemplate: updatedAtTemplate,

      index: 3,
    },

    {
      header: 'docType.column.updatedBy',

      field: 'updatedBy',

      isShowSort: true,

      index: 4,
    },

    {
      header: 'docType.column.status',

      field: 'status',

      width: '140px',

      customTemplate: statusTemplate,

      index: 5,
    },

    {
      header: 'docType.column.action',

      field: 'action',

      width: '170px',

      customTemplate: actionTemplate,
  tdClassName: 'text-center',
      thClassName: 'text-center',
       isFrozen: true,
      index: 6,
    },

  ],

];