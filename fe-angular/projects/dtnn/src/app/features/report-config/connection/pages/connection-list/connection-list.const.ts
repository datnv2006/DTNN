import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Định nghĩa cột bảng Kết nối CSDL.
 *
 * Cột **Thao tác** là cột CUỐI và `isFrozen: true` (ghim mép phải), header `common.action`
 * — Rule/frontend-angular.md §11.1.
 */
export const CONNECTION_LIST_COLUMNS = (
  driverTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  dateTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    { header: 'reportConnection.column.code', field: 'code', isShowSort: true, width: '140px', index: 1 },
    { header: 'reportConnection.column.name', field: 'name', isShowSort: true, width: '220px', index: 2 },
    { header: 'reportConnection.column.url', field: 'url', isShowSort: true, width: '280px', index: 3 },
    {
      header: 'reportConnection.column.driver',
      field: 'driver',
      isShowSort: true,
      width: '200px',
      customTemplate: driverTemplate,
      index: 4,
    },
    { header: 'reportConnection.column.username', field: 'username', width: '140px', index: 5 },
    { header: 'common.status', field: 'status', width: '140px', customTemplate: statusTemplate, index: 6 },
    { header: 'common.createdBy', field: 'createdBy', width: '140px', index: 7 },
    { header: 'common.createdDate', field: 'createdAt', width: '160px', customTemplate: dateTemplate, index: 8 },
    {
      header: 'common.action',
      field: '',
      width: '120px',
      isFrozen: true,
      customTemplate: actionTemplate,
      index: 9,
    },
  ],
];
