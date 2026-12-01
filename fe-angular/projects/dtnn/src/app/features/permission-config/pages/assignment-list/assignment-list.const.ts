import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Cột bảng assignment list
 */
export const PERMISSION_ASSIGNMENT_LIST_COLUMNS = (
  subjectTypeTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
    [
      {
        header: 'permissionConfig.assignment.column.subjectType',
        field: 'subjectType',
        width: '120px',
        customTemplate: subjectTypeTemplate,
        tdClassName: 'text-center',
        thClassName: 'text-center',
        index: 1,
      },
      // { header: 'permissionConfig.assignment.column.subjectName', field: 'subjectName', width: '180px', index: 2 },
      { header: 'permissionConfig.assignment.column.entityName', field: 'entityName', isShowSort: true, width: '130px', index: 3 },
      { header: 'permissionConfig.assignment.column.ruleName', field: 'ruleName', width: '200px', index: 4 },
      { header: 'permissionConfig.assignment.column.priority', field: 'priority', isShowSort: true, width: '100px', tdClassName: 'text-center', thClassName: 'text-center', index: 5 },
      {
        header: 'common.status',
        field: 'status',
        width: '120px',
        customTemplate: statusTemplate,
        tdClassName: 'text-center',
        thClassName: 'text-center',
        index: 6,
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
        index: 7,
      },
    ],
  ];
