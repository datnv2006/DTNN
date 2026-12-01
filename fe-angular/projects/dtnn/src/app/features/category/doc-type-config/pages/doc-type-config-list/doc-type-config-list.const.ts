import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

export const DOC_TYPE_LIST_COLUMNS = (
  codeTemplate: TemplateRef<unknown>,
  nameTemplate: TemplateRef<unknown>,
  numberingTemplate: TemplateRef<unknown>,
  behaviourTemplate: TemplateRef<unknown>,
  configTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
      header: 'docType.column.code',
      field: 'code',
      isShowSort: true,
      customTemplate: codeTemplate,
      width: '140px',
      index: 1,
    },
    {
      header: 'docType.column.name',
      field: 'name',
      isShowSort: true,
      customTemplate: nameTemplate,
      index: 2,
    },
    {
      header: 'docType.column.numberingRule',
      field: 'numberingRule',
      customTemplate: numberingTemplate,
      width: '210px',
      index: 3,
    },
    {
      header: 'docType.column.behaviour',
      field: 'stockEffect',
      customTemplate: behaviourTemplate,
      width: '180px',
      index: 4,
    },
    {
      header: 'docType.column.configuration',
      field: 'configCount',
      customTemplate: configTemplate,
      width: '310px',
      index: 5,
    },
    {
      header: 'docType.column.status',
      field: 'status',
      width: '140px',
      customTemplate: statusTemplate,
      index: 6,
    },
    {
      header: 'docType.column.action',
      field: 'action',
      width: '180px',
      customTemplate: actionTemplate,
      isFrozen: true,
      alignFrozen: 'right',
      index: 7,
    },
  ],
];
