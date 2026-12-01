import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Cột bảng Log gửi thông báo.
 *
 * Theo `Rule/frontend-angular.md`:
 *  - §11.1 — cột **Thao tác** là cột CUỐI, `isFrozen` ghim mép phải, header `common.action`.
 *  - §11.4 — chữ căn trái, **ngày và trạng thái căn giữa**; SỐ căn phải.
 *  - §11.2 — ngày đi qua `dateTemplate` (`formatDate`), KHÔNG dùng cờ `isDateTimeField`.
 *
 * Cột STT không khai ở đây — bật bằng `props.isShowOrder = true`.
 *
 * `isShowSort` CHỈ đặt cho field là **tiền tố của một index thật** (xem `NotifySendLog` của
 * backend + `SORTABLE_FIELDS` của `NotifySendLogQueryServiceImpl`): `createdAt`, `status`,
 * `eventCode`, `recipient`. Cố ý KHÔNG cho sort `channelCode` — nó là thành phần THỨ HAI của
 * `ix_send_event_channel`, không phải tiền tố, nên sort riêng theo nó buộc Mongo sắp trong bộ
 * nhớ. Backend cũng tự bỏ field lạ, nhưng bật mũi sort ở đây là hứa với người dùng một thứ
 * không xảy ra.
 *
 * CỐ Ý không có cột `renderedBody` / `providerResponse` / `variables`: nội dung đã render có thể
 * vài KB, đưa vào bảng là không đọc được. Xem chi tiết thì mở popup.
 */
/** Đi cùng `white-space: nowrap` trong `_list-page.scss`. */
const NOWRAP = 'ntf-col-nowrap';

export const SEND_LOG_LIST_COLUMNS = (
  channelTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  dateTemplate: TemplateRef<unknown>,
  actionColTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
      header: 'sendLog.column.createdAt',
      field: 'createdAt',
      isShowSort: true,
      width: '180px',
      // `dd/MM/yyyy HH:mm:ss` bị cắt `…` là mất phần giờ → tắt ellipsis, nowrap bù ở `.scss`.
      noEllipsis: true,
      customTemplate: dateTemplate,
      tdClassName: `text-center ${NOWRAP}`,
      thClassName: `text-center ${NOWRAP}`,
      index: 1,
    },
    {
      header: 'sendLog.column.channelCode',
      field: 'channelCode',
      width: '110px',
      customTemplate: channelTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 2,
    },
    {
      header: 'sendLog.column.status',
      field: 'status',
      isShowSort: true,
      width: '150px',
      customTemplate: statusTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 3,
    },
    // Người nhận là thứ đầu tiên người vận hành tìm khi có khiếu nại -> để rộng, ngay sau trạng thái.
    { header: 'sendLog.column.recipient', field: 'recipient', isShowSort: true, width: '220px', index: 4 },
    { header: 'sendLog.column.eventCode', field: 'eventCode', isShowSort: true, width: '200px', index: 5 },
    { header: 'sendLog.column.renderedTitle', field: 'renderedTitle', width: '260px', index: 6 },
    { header: 'sendLog.column.orgUnitCode', field: 'orgUnitCode', width: '110px', index: 7 },
    { header: 'sendLog.column.moduleCode', field: 'moduleCode', width: '110px', index: 8 },
    {
      // Không khai `width`: core tự co cột Thao tác theo số nút thật (khuôn `ap-domain-list`).
      header: 'common.action',
      field: '',
      customTemplate: actionColTemplate,
      isFrozen: true,
      alignFrozen: 'right',
      index: 9,
    },
  ],
];
