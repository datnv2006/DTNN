import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

export interface DocFieldKeyListTemplates {
  fieldKeyTemplate: TemplateRef<unknown>;
  labelTemplate: TemplateRef<unknown>;
  dataTypeTemplate: TemplateRef<unknown>;
  storageTemplate: TemplateRef<unknown>;
  sourceTemplate: TemplateRef<unknown>;
  showInListTemplate: TemplateRef<unknown>;
  clickTemplate: TemplateRef<unknown>;
  usedByTemplate: TemplateRef<unknown>;
  statusTemplate: TemplateRef<unknown>;
  actionTemplate: TemplateRef<unknown>;
}

export const DOC_FIELD_KEY_LIST_COLUMNS = (
  { fieldKeyTemplate, labelTemplate, dataTypeTemplate, storageTemplate, sourceTemplate,
    showInListTemplate, clickTemplate, usedByTemplate, statusTemplate, actionTemplate }: DocFieldKeyListTemplates,
): ColumnDefinition[][] => [
  [
    {
      header: 'Khoá',
      field: 'fieldKey',
      isShowSort: true,
      width: '200px',
      customTemplate: fieldKeyTemplate,
      index: 1,
    },
    {
      header: 'Nhãn',
      field: 'labelVi',
      isShowSort: true,
      customTemplate: labelTemplate,
      index: 2,
    },
    {
      header: 'Kiểu dữ liệu',
      field: 'dataType',
      width: '130px',
      customTemplate: dataTypeTemplate,
      index: 3,
    },
    {
      header: 'Lưu ở',
      field: 'storage',
      width: '190px',
      customTemplate: storageTemplate,
      index: 4,
    },
    {
      header: 'Nguồn chọn',
      field: 'sourceKind',
      width: '200px',
      customTemplate: sourceTemplate,
      index: 5,
    },
    {
      header: 'Hiện ở lưới',
      field: 'showInList',
      width: '110px',
      customTemplate: showInListTemplate,
      index: 6,
    },
    {
      header: 'Bấm vào',
      field: 'clickAction',
      width: '200px',
      customTemplate: clickTemplate,
      index: 7,
    },
    {
      header: 'Dùng ở',
      field: 'usedCount',
      width: '110px',
      customTemplate: usedByTemplate,
      index: 8,
    },
    {
      header: 'Trạng thái',
      field: 'status',
      width: '120px',
      customTemplate: statusTemplate,
      index: 9,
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
      index: 10,
    },
  ],
];
