import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Cột bảng Cấu hình template thông báo.
 *
 * Theo `Rule/frontend-angular.md`:
 *  - §11.1 — cột **Thao tác** là cột CUỐI, `isFrozen` ghim mép phải, header `common.action`.
 *  - §11.4 — chữ căn trái, **ngày và trạng thái căn giữa**.
 *  - §11.2 — ngày đi qua `dateTemplate` (`formatDate`).
 *
 * Cột STT không khai ở đây — bật bằng `props.isShowOrder = true`.
 *
 * 4 cột đầu là **khoá nghiệp vụ** (`UK_NTF_TEMPLATE_1`) nên để rộng và cho sort.
 * `senderCode` cố ý KHÔNG cho sort: `NtfTemplateSpecification` không có method nào cho cột đó và
 * DB cũng không đánh index — bấm vào là full scan.
 */
/** Đi cùng `white-space: nowrap` trong `_list-page.scss`. */
const NOWRAP = 'ntf-col-nowrap';

export const TEMPLATE_LIST_COLUMNS = (
  statusTemplate: TemplateRef<unknown>,
  dateTemplate: TemplateRef<unknown>,
  actionColTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
      header: 'notifyTemplate.column.orgUnitCode',
      field: 'orgUnitCode',
      isShowSort: true,
      width: '130px',
      index: 1,
    },
    {
      header: 'notifyTemplate.column.moduleCode',
      field: 'moduleCode',
      isShowSort: true,
      width: '130px',
      index: 2,
    },
    {
      header: 'notifyTemplate.column.channelCode',
      field: 'channelCode',
      isShowSort: true,
      width: '110px',
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 3,
    },
    {
      header: 'notifyTemplate.column.eventCode',
      field: 'eventCode',
      isShowSort: true,
      width: '230px',
      index: 4,
    },
    {
      // SMS -> ITG_ENDPOINT.CODE; EMAIL/WEB/MOBILE để trống (mỗi kênh chỉ có 1 đường gửi).
      header: 'notifyTemplate.column.senderCode',
      field: 'senderCode',
      width: '170px',
      index: 5,
    },
    {
      header: 'notifyTemplate.column.contentType',
      field: 'contentType',
      width: '110px',
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 6,
    },
    {
      header: 'notifyTemplate.column.status',
      field: 'status',
      width: '120px',
      customTemplate: statusTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 7,
    },
    {
      header: 'notifyTemplate.column.updatedAt',
      field: 'updatedAt',
      isShowSort: true,
      width: '180px',
      // `dd/MM/yyyy HH:mm:ss` bị cắt `…` là mất phần giờ → tắt ellipsis, nowrap bù ở `.scss`.
      noEllipsis: true,
      customTemplate: dateTemplate,
      tdClassName: `text-center ${NOWRAP}`,
      thClassName: `text-center ${NOWRAP}`,
      index: 8,
    },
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
