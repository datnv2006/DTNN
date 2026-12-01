import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Cột bảng Quản lý báo cáo.
 *
 * Cột Thao tác CUỐI + `isFrozen` (Rule §11.1). Ba nút hiện trực tiếp là Xem → Sửa → Xóa;
 * "Cấu hình tham số" và "Nhân bản" nằm trong menu ⋮.
 */
export const REPORT_MANAGEMENT_LIST_COLUMNS = (
  groupTemplate: TemplateRef<unknown>,
  formatTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    { header: 'reportConfig.column.code', field: 'code', isShowSort: true, width: '160px', index: 1 },
    { header: 'reportConfig.column.name', field: 'name', isShowSort: true, width: '280px', index: 2 },
    { header: 'reportConfig.column.group', field: 'reportGroupId', width: '200px', customTemplate: groupTemplate, index: 3 },
    { header: 'reportConfig.column.formats', field: '', width: '220px', customTemplate: formatTemplate, index: 4 },
    { header: 'reportConfig.column.description', field: 'description', width: '260px', index: 5 },
    { header: 'common.status', field: 'status', width: '140px', customTemplate: statusTemplate, index: 6 },
    {
      header: 'common.action',
      field: '',
      width: '160px',
      isFrozen: true,
      customTemplate: actionTemplate,
      index: 7,
    },
  ],
];
