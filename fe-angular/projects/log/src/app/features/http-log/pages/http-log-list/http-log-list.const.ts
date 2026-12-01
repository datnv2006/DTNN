import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Cột bảng Log lượt gọi HTTP.
 *
 * Theo `Rule/frontend-angular.md`:
 *  - §11.1 — cột **Thao tác** là cột CUỐI, `isFrozen` ghim mép phải, header `common.action`.
 *  - §11.4 — chữ căn trái, **ngày và trạng thái căn giữa**; SỐ căn phải.
 *  - §11.2 — ngày đi qua `dateTemplate` (`formatDate`), KHÔNG dùng cờ `isDateTimeField`.
 *
 * Cột STT không khai ở đây — bật bằng `props.isShowOrder = true`.
 *
 * `isShowSort` chỉ đặt cho cột có index trong Mongo (4 index `ix_http_*`, xem
 * `HttpExchangeLog`): `startedAt`, `origin`, `appName`, `status`, `durationMs`. Cột `path` và
 * `requestId` KHÔNG cho sort — bấm vào là quét cả 417k document.
 *
 * CỐ Ý không có cột body/headers: API `/search` không trả (nặng + chứa Authorization). Xem chi
 * tiết thì mở popup.
 */
/** Đi cùng `white-space: nowrap` trong `scss/shared/_list-page.scss`. */
const NOWRAP = 'log-col-nowrap';

export const HTTP_LOG_LIST_COLUMNS = (
  originTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  durationTemplate: TemplateRef<unknown>,
  dateTemplate: TemplateRef<unknown>,
  actionColTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
      header: 'httpLog.column.origin',
      field: 'origin',
      isShowSort: true,
      width: '110px',
      customTemplate: originTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 1,
    },
    { header: 'httpLog.column.appName', field: 'appName', isShowSort: true, width: '160px', index: 2 },
    {
      header: 'httpLog.column.method',
      field: 'method',
      width: '90px',
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 3,
    },
    // Cột rộng nhất — đường dẫn là thứ người dùng đọc để nhận ra lượt gọi.
    { header: 'httpLog.column.path', field: 'path', width: '320px', index: 4 },
    {
      header: 'httpLog.column.status',
      field: 'status',
      isShowSort: true,
      width: '100px',
      customTemplate: statusTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 5,
    },
    {
      header: 'httpLog.column.durationMs',
      field: 'durationMs',
      isShowSort: true,
      width: '110px',
      customTemplate: durationTemplate,
      tdClassName: 'text-right',
      thClassName: 'text-right',
      index: 6,
    },
    { header: 'httpLog.column.username', field: 'username', width: '140px', index: 7 },
    { header: 'httpLog.column.requestId', field: 'requestId', width: '210px', index: 8 },
    {
      header: 'httpLog.column.startedAt',
      field: 'startedAt',
      isShowSort: true,
      width: '180px',
      // `dd/MM/yyyy HH:mm:ss` bị cắt `…` là mất phần giờ → tắt ellipsis, nowrap bù ở `.scss`.
      noEllipsis: true,
      customTemplate: dateTemplate,
      tdClassName: `text-center ${NOWRAP}`,
      thClassName: `text-center ${NOWRAP}`,
      index: 9,
    },
    {
      // Không khai `width`: core tự co cột Thao tác theo số nút thật (khuôn `ap-domain-list`).
      header: 'common.action',
      field: '',
      customTemplate: actionColTemplate,
      isFrozen: true,
      alignFrozen: 'right',
      index: 10,
    },
  ],
];
