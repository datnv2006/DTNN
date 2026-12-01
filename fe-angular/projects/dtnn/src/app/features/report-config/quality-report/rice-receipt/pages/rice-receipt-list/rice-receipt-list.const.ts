import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Cột của Danh sách báo cáo đã lập theo Bảng T2 của spec. Cột STT (cột 1) do `cdtnn-table` tự sinh
 * (`isShowOrder`), nên ở đây khai 11 cột còn lại; cột Đợt nhập đứng ngay sau Thời gian, cột Lý do hủy/từ chối
 * ngay sau Trạng thái (BA), cột Hành động ghim cuối bảng.
 */
export const RICE_RECEIPT_LIST_COLUMNS = (
  codeTemplate: TemplateRef<unknown>,
  orgTemplate: TemplateRef<unknown>,
  periodTemplate: TemplateRef<unknown>,
  batchTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  reasonTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    { header: 'qualityReport.column.reportCode', field: 'reportCode', width: '240px', customTemplate: codeTemplate, index: 1 },
    { header: 'qualityReport.column.org', field: 'orgName', width: '240px', customTemplate: orgTemplate, index: 2 },
    { header: 'qualityReport.column.period', field: 'periodType', width: '120px', customTemplate: periodTemplate, index: 3 },
    { header: 'qualityReport.column.year', field: 'year', width: '110px', index: 4 },
    {
      header: 'qualityReport.column.batch',
      field: 'batch',
      width: '140px',
      customTemplate: batchTemplate,
      index: 5,
    },
    { header: 'qualityReport.column.performer', field: 'performerName', width: '220px', index: 6 },
    { header: 'qualityReport.column.performedAt', field: 'performedAt', width: '180px', index: 7 },
    { header: 'qualityReport.column.position', field: 'performerPosition', width: '180px', index: 8 },
    {
      header: 'qualityReport.column.status',
      field: 'approvalStatus',
      width: '140px',
      customTemplate: statusTemplate,
      index: 9,
    },
    {
      header: 'qualityReport.column.reason',
      field: 'reason',
      width: '220px',
      customTemplate: reasonTemplate,
      index: 10,
    },
    {
      header: 'qualityReport.column.action',
      field: '',
      width: '110px',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: actionTemplate,
      index: 11,
    },
  ],
];
