import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

export const MENU_ITEM_LIST_COLUMNS = (
  codeTemplate: TemplateRef<unknown>,
  labelTemplate: TemplateRef<unknown>,
  parentTemplate: TemplateRef<unknown>,
  moduleTemplate: TemplateRef<unknown>,
  targetTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
      header: 'Mã',
      field: 'code',
      isShowSort: true,
      width: '180px',
      customTemplate: codeTemplate,
      index: 1,
    },
    {
      header: 'Nhãn',
      field: 'label',
      isShowSort: true,
      customTemplate: labelTemplate,
      index: 2,
    },
    {
      header: 'Thuộc nhóm',
      field: 'parentCode',
      width: '170px',
      customTemplate: parentTemplate,
      index: 3,
    },
    {
      header: 'Phân hệ',
      field: 'moduleCode',
      width: '180px',
      customTemplate: moduleTemplate,
      index: 4,
    },
    {
      header: 'Mở gì',
      field: 'target',
      width: '260px',
      customTemplate: targetTemplate,
      index: 5,
    },
    {
      header: 'Trạng thái',
      field: 'status',
      width: '120px',
      customTemplate: statusTemplate,
      index: 6,
    },
    {
      header: 'Thao tác',
      field: 'action',
      width: '140px',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: actionTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 7,
    },
  ],
];
