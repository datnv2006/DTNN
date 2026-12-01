import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Cột bảng rule list
 */
export const PERMISSION_RULE_LIST_COLUMNS = (
  statusTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    { header: 'permissionConfig.rule.column.entityName', field: 'entityName', isShowSort: true, width: '150px', index: 1 },
    { header: 'permissionConfig.rule.column.ruleCode', field: 'ruleCode', isShowSort: true, width: '150px', index: 2 },
    { header: 'permissionConfig.rule.column.ruleName', field: 'ruleName', isShowSort: true, width: '200px', index: 3 },
    { header: 'permissionConfig.rule.column.description', field: 'description', width: '250px', index: 4 },
    {
      header: 'common.status',
      field: 'status',
      width: '120px',
      customTemplate: statusTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 5,
    },
    {
      header: 'common.action',
      field: 'action',
      width: '110px',
      customTemplate: actionTemplate,
      isFrozen: true,
      alignFrozen: 'right',
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 6,
    },
  ],
];
