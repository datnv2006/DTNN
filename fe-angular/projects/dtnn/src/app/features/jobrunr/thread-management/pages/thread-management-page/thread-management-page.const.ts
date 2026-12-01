import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

export interface ThreadManagementColumnTemplates {
  nameTemplate: TemplateRef<unknown>;
  scheduleTemplate: TemplateRef<unknown>;
  statusTemplate: TemplateRef<unknown>;
  createdUserTemplate: TemplateRef<unknown>;
  updatedUserTemplate: TemplateRef<unknown>;
  shedLockTemplate: TemplateRef<unknown>;
  autoStartTemplate: TemplateRef<unknown>;
  actionTemplate: TemplateRef<unknown>;
}

/**
 * Cột bảng Danh sách tiến trình — dựng hoàn toàn bằng thuộc tính của `cdtnn-table`:
 * - STT do core sinh (`props.isShowOrder`), không khai cột `stt`.
 * - Sắp xếp: `isShowSort` + `props.isSortColumn` (icon/tiêu đề của core); thứ tự thực hiện ở
 *   màn qua `(onSort)` vì `props.lazy = true`.
 * - Cột Thao tác là cột CUỐI, `isFrozen` ghim mép phải (Rule §11.1) — không ghim tay bằng CSS.
 */
export const THREAD_MANAGEMENT_LIST_COLUMNS = (templates: ThreadManagementColumnTemplates): ColumnDefinition[][] => [
  [
    { header: 'threadManagement.column.id', field: 'id', width: '180px', isShowSort: true, index: 1 },
    {
      header: 'threadManagement.column.name',
      field: 'name',
      width: '220px',
      isShowSort: true,
      customTemplate: templates.nameTemplate,
      index: 2,
    },
    {
      header: 'threadManagement.column.scheduleValue',
      field: 'scheduleValue',
      width: '190px',
      isShowSort: true,
      customTemplate: templates.scheduleTemplate,
      index: 3,
    },
    { header: 'threadManagement.column.className', field: 'className', width: '260px', isShowSort: true, index: 4 },
    {
      header: 'threadManagement.column.status',
      field: 'status',
      width: '130px',
      isShowSort: true,
      customTemplate: templates.statusTemplate,
      index: 5,
    },
    {
      header: 'threadManagement.column.createdUser',
      field: 'createdUser',
      width: '170px',
      isShowSort: true,
      customTemplate: templates.createdUserTemplate,
      index: 6,
    },
    {
      header: 'threadManagement.column.updatedUser',
      field: 'updatedUser',
      width: '170px',
      isShowSort: true,
      customTemplate: templates.updatedUserTemplate,
      index: 7,
    },
    {
      header: 'threadManagement.column.shedLock',
      field: 'shedLock',
      width: '190px',
      isShowSort: true,
      customTemplate: templates.shedLockTemplate,
      index: 8,
    },
    {
      header: 'threadManagement.column.autoStart',
      field: 'autoStart',
      width: '160px',
      isShowSort: true,
      customTemplate: templates.autoStartTemplate,
      index: 9,
    },
    {
      // Không khai `width`: bề rộng do core tự co theo số nút thật (tối thiểu = chữ tiêu đề).
      header: 'threadManagement.column.actions',
      field: 'actions',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: templates.actionTemplate,
      index: 10,
    },
  ],
];
