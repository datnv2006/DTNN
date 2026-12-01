import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

export interface JobHistoryColumnTemplates {
  idTemplate?: TemplateRef<unknown>;
  jobNameTemplate?: TemplateRef<unknown>;
  createdAtTemplate?: TemplateRef<unknown>;
  scheduledTimeTemplate?: TemplateRef<unknown>;
  stateTemplate?: TemplateRef<unknown>;
  actionTemplate?: TemplateRef<unknown>;
}

/**
 * Định nghĩa cột bảng Lịch sử hoạt động JobRunr.
 * Theo đặc tả B.A (docs/jobrunr/jobrunr(chx convert)/monitoring.md §2.3) và chuẩn DTNN:
 * - Cột STT do `cdtnn-table` tự sinh (`props.isShowOrder = true`).
 * - Sắp xếp: `isShowSort` + `props.isSortColumn` (icon/tiêu đề của core). `props.lazy = true` nên
 *   bảng không tự sắp — thứ tự do `MonitoringFacade` quyết (có giá trị suy: ngày tạo lấy từ lịch sử,
 *   giờ chạy lấy `nextRun`).
 * - Cột Thao tác là cột cuối, `isFrozen` ghim mép phải.
 * - Ngày tạo, ngày chạy và trạng thái căn giữa (`tdClassName: 'text-center'`).
 */
export const JOB_HISTORY_LIST_COLUMNS = (templates: JobHistoryColumnTemplates): ColumnDefinition[][] => [
  [
    {
      header: 'monitoring.history.column.jobId',
      field: 'id',
      width: '140px',
      minWidth: '140px',
      isShowSort: true,
      customTemplate: templates.idTemplate,
      index: 1,
    },
    {
      header: 'monitoring.history.column.jobName',
      field: 'jobName',
      width: '220px',
      minWidth: '200px',
      isShowSort: true,
      customTemplate: templates.jobNameTemplate,
      index: 2,
    },
    {
      header: 'monitoring.history.column.createdAt',
      field: 'createdAt',
      width: '160px',
      minWidth: '160px',
      isShowSort: true,
      customTemplate: templates.createdAtTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 3,
    },
    {
      header: 'monitoring.history.column.scheduledTime',
      field: 'scheduledTime',
      width: '160px',
      minWidth: '160px',
      isShowSort: true,
      customTemplate: templates.scheduledTimeTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 4,
    },
    {
      header: 'monitoring.history.column.status',
      field: 'state',
      width: '140px',
      minWidth: '140px',
      customTemplate: templates.stateTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 5,
    },
    {
      // Chỉ có 1 nút Xoá — bề rộng do core tự co theo số nút thật (tối thiểu = chữ tiêu đề).
      header: 'monitoring.history.column.actions',
      field: 'actions',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: templates.actionTemplate,
      index: 6,
    },
  ],
];
