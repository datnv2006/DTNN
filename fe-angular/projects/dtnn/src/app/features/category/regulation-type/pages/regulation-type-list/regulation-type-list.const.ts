import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

export const REGULATION_TYPE_LIST_COLUMNS = (
  docCodeColTemplate: TemplateRef<unknown>,
  statusColTemplate: TemplateRef<unknown>,
  dateColTemplate: TemplateRef<unknown>,
  issuerCodeColTemplate: TemplateRef<unknown>,
  standardTypeColTemplate: TemplateRef<unknown>,
  actionColTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => {
  return [
    [
      {
        header: 'regulationType.column.docCode',
        field: 'docCode',
        isShowSort: true,
        width: '100px',
        customTemplate: docCodeColTemplate,
        index: 1,
      },
      {
        header: 'regulationType.column.standardType',
        field: 'standardType',
        isShowSort: true,
        width: '80px',
        customTemplate: standardTypeColTemplate,
        index: 2,
      },
      { header: 'regulationType.column.symbol', field: 'symbol', isShowSort: true, width: '100px', index: 3 },
      { header: 'regulationType.column.docName', field: 'docName', isShowSort: true, width: '250px', index: 4 },
      {
        header: 'regulationType.column.issuerCode',
        field: 'issuerCode',
        isShowSort: true,
        width: '150px',
        customTemplate: issuerCodeColTemplate,
        index: 5,
      },
      {
        header: 'regulationType.column.issuedDate',
        field: 'issuedDate',
        width: '120px',
        customTemplate: dateColTemplate,
        tdClassName: 'text-center',
        thClassName: 'text-center',
        index: 6,
      },
      {
        header: 'regulationType.column.effectiveDate',
        field: 'effectiveDate',
        width: '120px',
        customTemplate: dateColTemplate,
        tdClassName: 'text-center',
        thClassName: 'text-center',
        index: 7,
      },
      {
        header: 'regulationType.column.updatedAt',
        field: 'updatedAt',
        width: '130px',
        customTemplate: dateColTemplate,
        tdClassName: 'text-center',
        thClassName: 'text-center',
        index: 8,
      },
      {
        header: 'regulationType.column.updatedBy',
        field: 'updatedBy',
        isShowSort: true,
        width: '130px',
        index: 9,
      },
      {
        header: 'common.status',
        field: 'status',
        width: '140px',
        customTemplate: statusColTemplate,
        tdClassName: 'text-center',
        thClassName: 'text-center',
        index: 10,
      },
      {
        header: 'common.action',
        field: '',
        width: '120px',
        isFrozen: true,
        alignFrozen: 'right',
        customTemplate: actionColTemplate,
        index: 11,
      },
    ],
  ];
};
