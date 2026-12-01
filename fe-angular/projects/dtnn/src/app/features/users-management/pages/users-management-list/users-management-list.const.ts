import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

export const USERS_LIST_COLUMNS = (
  usernameTemplate: TemplateRef<unknown>,
  enableTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
      header: 'usersManagement.column.username',
      field: 'username',
      width: '200px',
      customTemplate: usernameTemplate,
      index: 1,
    },
    { header: 'usersManagement.column.fullName', field: 'fullName', width: '220px', index: 2 },
    { header: 'usersManagement.column.email', field: 'email', width: '240px', index: 3 },
    {
      header: 'usersManagement.column.enable',
      field: 'enabled',
      width: '140px',
      customTemplate: enableTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 4,
    },
    { header: 'usersManagement.column.positionName', field: 'positionName', width: '220px', index: 5 },
    { header: 'usersManagement.column.orgUnitName', field: 'orgUnitName', width: '240px', index: 6 },
    {
      header: 'common.action',
      field: '',
      width: '130px',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: actionTemplate,
      index: 7,
    },
  ],
];