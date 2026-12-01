import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

/** Class riêng của màn để giữ cột ngày/trạng thái trên 1 dòng — xem `.wf-col-nowrap` trong scss. */
const NOWRAP = 'wf-col-nowrap';

/**
 * Cột của bảng danh sách quy trình — độ rộng + căn lề theo khuôn `ap-domain-list.const.ts`.
 * Cột STT do `cdtnn-table` tự sinh (`isShowOrder: true`) nên không khai ở đây.
 */
export const PROCESS_LIST_COLUMNS = (
  statusTemplate: TemplateRef<unknown>,
  dateTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    { header: 'workflow.column.code', field: 'processKey', isShowSort: true, width: '200px', index: 1 },
    { header: 'workflow.column.name', field: 'name', isShowSort: true, width: '300px', index: 2 },
    {
      header: 'workflow.column.draftStatus',
      field: 'draftStatus',
      width: '150px',
      customTemplate: statusTemplate,
      tdClassName: `text-center ${NOWRAP}`,
      thClassName: `text-center ${NOWRAP}`,
      index: 3,
    },
    { header: 'common.createdBy', field: 'createdBy', width: '160px', index: 4 },
    {
      header: 'common.createdDate',
      field: 'createdAt',
      width: '180px',
      noEllipsis: true,
      customTemplate: dateTemplate,
      tdClassName: `text-center ${NOWRAP}`,
      thClassName: `text-center ${NOWRAP}`,
      index: 5,
    },
    { header: 'common.updatedBy', field: 'updatedBy', width: '160px', index: 6 },
    {
      header: 'common.updatedDate',
      field: 'updatedAt',
      width: '180px',
      noEllipsis: true,
      customTemplate: dateTemplate,
      tdClassName: `text-center ${NOWRAP}`,
      thClassName: `text-center ${NOWRAP}`,
      index: 7,
    },
    {
      header: 'common.action',
      field: '',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: actionTemplate,
      index: 8,
    },
  ],
];
