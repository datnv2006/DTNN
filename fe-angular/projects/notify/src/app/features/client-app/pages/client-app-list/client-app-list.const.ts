import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Cột bảng "Ứng dụng nhận thông báo". Cột STT bật bằng `props.isShowOrder`; cột Thao tác là cột
 * CUỐI, ghim phải (Rule §11.1); trạng thái căn giữa (§11.4).
 */
export const CLIENT_APP_LIST_COLUMNS = (
  codeTemplate: TemplateRef<unknown>,
  channelTemplate: TemplateRef<unknown>,
  modulesTemplate: TemplateRef<unknown>,
  fcmTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  actionColTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
      // Mã ứng dụng: hyperlink mở chi tiết (Xem) — link đặt ở cột MÃ, không phải Tên.
      header: 'notifyClientApp.column.appCode',
      field: 'appCode',
      isShowSort: true,
      width: '200px',
      customTemplate: codeTemplate,
      index: 1,
    },
    {
      header: 'notifyClientApp.column.appName',
      field: 'appName',
      isShowSort: true,
      width: '220px',
      index: 2,
    },
    {
      header: 'notifyClientApp.column.channelCode',
      field: 'channelCode',
      isShowSort: true,
      width: '110px',
      customTemplate: channelTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 3,
    },
    {
      header: 'notifyClientApp.column.baseUrl',
      field: 'baseUrl',
      width: '240px',
      index: 4,
    },
    {
      header: 'notifyClientApp.column.moduleCodes',
      field: 'moduleCodes',
      width: '220px',
      customTemplate: modulesTemplate,
      index: 5,
    },
    {
      header: 'notifyClientApp.column.fcmProjectId',
      field: 'fcmProjectId',
      width: '190px',
      customTemplate: fcmTemplate,
      index: 6,
    },
    {
      header: 'notifyClientApp.column.status',
      field: 'status',
      width: '120px',
      customTemplate: statusTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 7,
    },
    {
      header: 'common.action',
      field: '',
      customTemplate: actionColTemplate,
      isFrozen: true,
      alignFrozen: 'right',
      index: 8,
    },
  ],
];
