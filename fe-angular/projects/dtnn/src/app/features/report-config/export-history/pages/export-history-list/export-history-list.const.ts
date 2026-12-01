import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

/** Màn CHỈ ĐỌC: cột Thao tác chỉ có nút Tải file, vẫn ghim cuối bảng (Rule §11.1). */
export const EXPORT_HISTORY_LIST_COLUMNS = (
  statusTemplate: TemplateRef<unknown>,
  sizeTemplate: TemplateRef<unknown>,
  dateTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    { header: 'exportHistory.column.reportCode', field: 'reportCode', isShowSort: true, width: '160px', index: 1 },
    { header: 'exportHistory.column.reportName', field: 'reportName', isShowSort: true, width: '260px', index: 2 },
    { header: 'exportHistory.column.docType', field: 'docType', width: '100px', index: 3 },
    { header: 'exportHistory.column.note', field: 'note', width: '220px', index: 4 },
    { header: 'exportHistory.column.status', field: 'status', width: '150px', customTemplate: statusTemplate, index: 5 },
    { header: 'exportHistory.column.fileName', field: 'fileName', width: '240px', index: 6 },
    { header: 'exportHistory.column.fileSize', field: 'fileSize', width: '130px', customTemplate: sizeTemplate, index: 7 },
    { header: 'exportHistory.column.userName', field: 'userName', width: '140px', index: 8 },
    {
      header: 'exportHistory.column.requestedDatetime',
      field: 'requestedDatetime',
      isShowSort: true,
      width: '180px',
      customTemplate: dateTemplate,
      index: 9,
    },
    {
      header: 'exportHistory.column.finishedDatetime',
      field: 'finishedDatetime',
      width: '180px',
      customTemplate: dateTemplate,
      index: 10,
    },
    {
      header: 'common.action',
      field: '',
      width: '110px',
      isFrozen: true,
      customTemplate: actionTemplate,
      index: 11,
    },
  ],
];
