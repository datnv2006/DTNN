import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Cột bảng Lịch sử thay đổi dữ liệu.
 *
 * Theo `Rule/frontend-angular.md`:
 *  - §11.1 — cột **Thao tác** là cột CUỐI, `isFrozen` ghim mép phải, header `common.action`.
 *  - §11.4 — chữ căn trái, **ngày và trạng thái căn giữa**.
 *  - §11.2 — ngày đi qua `dateTemplate` (`formatDate`), KHÔNG dùng cờ `isDateTimeField`
 *    (có trong type nhưng thư viện không xử lý).
 *
 * Cột STT không khai ở đây — bật bằng `props.isShowOrder = true`.
 *
 * `isShowSort` chỉ đặt cho cột backend sort được: `AuditLogQueryServiceImpl` sort trên `TableLog`,
 * nên `tableName` / `actionType` / `userId` / `actionDate` được; cột `rowId` thì không có index nên
 * cố ý KHÔNG cho sort (bấm vào là quét collection).
 */
/** Đi cùng `white-space: nowrap` trong `scss/shared/_list-page.scss`. */
const NOWRAP = 'log-col-nowrap';

export const AUDIT_LOG_LIST_COLUMNS = (
  appTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
  dateTemplate: TemplateRef<unknown>,
  actionColTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    // Tên app tra từ danh mục theo `appCode` (template). Không sort: backend chỉ sort theo trường `TableLog`.
    { header: 'auditLog.column.appName', field: 'appCode', width: '200px', customTemplate: appTemplate, index: 1 },
    { header: 'auditLog.column.tableName', field: 'tableName', isShowSort: true, width: '220px', index: 2 },
    { header: 'auditLog.column.rowId', field: 'rowId', width: '160px', index: 3 },
    {
      header: 'auditLog.column.actionType',
      field: 'actionType',
      isShowSort: true,
      width: '130px',
      customTemplate: actionTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 4,
    },
    { header: 'auditLog.column.userId', field: 'userId', isShowSort: true, width: '160px', index: 5 },
    {
      header: 'auditLog.column.actionDate',
      field: 'actionDate',
      isShowSort: true,
      width: '180px',
      // `dd/MM/yyyy HH:mm:ss` bị cắt `…` là mất phần giờ → tắt ellipsis, nowrap bù ở `.scss`.
      noEllipsis: true,
      customTemplate: dateTemplate,
      tdClassName: `text-center ${NOWRAP}`,
      thClassName: `text-center ${NOWRAP}`,
      index: 6,
    },
    {
      // Không khai `width`: core tự co cột Thao tác theo số nút thật (khuôn `ap-domain-list`).
      header: 'common.action',
      field: '',
      customTemplate: actionColTemplate,
      isFrozen: true,
      alignFrozen: 'right',
      index: 7,
    },
  ],
];
