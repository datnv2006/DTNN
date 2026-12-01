import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

/** Đi cùng `white-space: nowrap` trong `scss/shared/_list-page.scss`. */
const NOWRAP = 'log-col-nowrap';

/**
 * Cột bảng "Ứng dụng ghi log". Cột STT bật bằng `props.isShowOrder`; cột Thao tác là cột CUỐI, ghim
 * phải (Rule §11.1); trạng thái + ngày căn giữa (§11.4); link mở chi tiết đặt ở cột MÃ.
 *
 * `isShowSort` chỉ cho cột backend sort được (appCode/appName/status/updatedBy/updatedAt).
 */
export const AUDIT_CLIENT_APP_LIST_COLUMNS = (
  codeTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  dateTemplate: TemplateRef<unknown>,
  actionColTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
      header: 'auditClientApp.column.appCode',
      field: 'appCode',
      isShowSort: true,
      width: '180px',
      customTemplate: codeTemplate,
      index: 1,
    },
    { header: 'auditClientApp.column.appName', field: 'appName', isShowSort: true, width: '240px', index: 2 },
    { header: 'auditClientApp.column.description', field: 'description', width: '300px', index: 3 },
    {
      header: 'auditClientApp.column.status',
      field: 'status',
      isShowSort: true,
      width: '130px',
      customTemplate: statusTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 4,
    },
    { header: 'auditClientApp.column.updatedBy', field: 'updatedBy', isShowSort: true, width: '160px', index: 5 },
    {
      header: 'auditClientApp.column.updatedAt',
      field: 'updatedAt',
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
      header: 'common.action',
      field: '',
      customTemplate: actionColTemplate,
      isFrozen: true,
      alignFrozen: 'right',
      index: 7,
    },
  ],
];
