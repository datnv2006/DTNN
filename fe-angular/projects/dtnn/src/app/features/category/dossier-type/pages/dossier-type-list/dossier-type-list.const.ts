import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

export const DOSSIER_TYPE_LIST_COLUMNS = (
  statusTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
  header: 'Mã loại hồ sơ',
  field: 'code',
  isShowSort: true,
  index: 1,
},

{
  header: 'Tên loại hồ sơ',
  field: 'name',
  isShowSort: true,
  index: 2,
},

{
  header: 'Quy trình áp dụng',
  field: 'processCode',
  isShowSort: true,
  index: 3,
},

{
  header: 'Trạng thái',
  field: 'status',
  width: '140px',
  customTemplate: statusTemplate,
  index: 4,
},

{
  header: 'Thao tác',
  field: 'action',
  width: '120px',
  customTemplate: actionTemplate,
  index: 5,
},
  ],
];