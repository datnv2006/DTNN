import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Cột bảng cấu hình audit.
 * @param enabledTemplate Template cho cột enabled.
 * @param flagTemplate Template cho cột logInsert, logUpdate, logDelete.
 * @param actionColTemplate Template cho cột action.
 */
export const AUDIT_CONFIG_LIST_COLUMNS = (
  enabledTemplate: TemplateRef<unknown>,
  flagTemplate: TemplateRef<unknown>,
  actionColTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
    [
      { header: 'auditConfig.column.entityName', field: 'entityName', isShowSort: true, width: '220px', index: 1 },
      { header: 'auditConfig.column.tableName', field: 'tableName', isShowSort: true, width: '220px', index: 2 },
      {
        header: 'auditConfig.column.enabled',
        field: 'enabled',
        width: '130px',
        customTemplate: enabledTemplate,
        tdClassName: 'text-center',
        thClassName: 'text-center',
        index: 3,
      },
      {
        header: 'auditConfig.column.logInsert',
        field: 'logInsert',
        width: '130px',
        customTemplate: flagTemplate,
        tdClassName: 'text-center',
        thClassName: 'text-center',
        index: 4,
      },
      {
        header: 'auditConfig.column.logUpdate',
        field: 'logUpdate',
        width: '130px',
        customTemplate: flagTemplate,
        tdClassName: 'text-center',
        thClassName: 'text-center',
        index: 5,
      },
      {
        header: 'auditConfig.column.logDelete',
        field: 'logDelete',
        width: '130px',
        customTemplate: flagTemplate,
        tdClassName: 'text-center',
        thClassName: 'text-center',
        index: 6,
      },
      {
        header: 'common.action',
        field: 'action',
        width: '110px',
        customTemplate: actionColTemplate,
        isFrozen: true,
        alignFrozen: 'right',
        tdClassName: 'text-center',
        thClassName: 'text-center',
        index: 7,
      },
    ],
  ];
