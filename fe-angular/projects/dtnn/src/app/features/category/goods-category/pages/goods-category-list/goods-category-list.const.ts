import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

export interface GoodsCategoryColumnTemplates {
  code: TemplateRef<unknown>;
  name: TemplateRef<unknown>;
  ministry: TemplateRef<unknown>;
  purpose: TemplateRef<unknown>;
  updatedAt: TemplateRef<unknown>;
  updatedBy: TemplateRef<unknown>;
  status: TemplateRef<unknown>;
  action: TemplateRef<unknown>;
}

export const GOODS_CATEGORY_LIST_COLUMNS = (templates: GoodsCategoryColumnTemplates): ColumnDefinition[][] => [
  [
    {
      header: 'goodsCategory.field.categoryCode',
      field: 'categoryCode',
      isShowSort: true,
      customTemplate: templates.code,
      index: 1,
      width: '160px',
    },
    {
      header: 'goodsCategory.field.goodsClassName',
      field: 'goodsClassName',
      isShowSort: true,
      customTemplate: templates.name,
      index: 2,
    },
    {
      header: 'goodsCategory.field.ministryCode',
      field: 'ministryCode',
      isShowSort: true,
      customTemplate: templates.ministry,
      index: 3,
      width: '240px',
    },
    {
      header: 'goodsCategory.field.purpose',
      field: 'purpose',
      isShowSort: true,
      customTemplate: templates.purpose,
      index: 4,
      width: '160px',
    },
    {
      header: 'goodsCategory.field.updatedAt',
      field: 'updatedAt',
      width: '140px',
      customTemplate: templates.updatedAt,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      isShowSort: true,
      index: 5,
    },
    {
      header: 'goodsCategory.field.updatedBy',
      field: 'updatedBy',
      width: '150px',
      customTemplate: templates.updatedBy,
      isShowSort: true,
      index: 6,
    },
    {
      header: 'common.status',
      field: 'status',
      width: '140px',
      isShowSort: true,
      customTemplate: templates.status,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 7,
    },
    {
      header: 'common.action',
      field: '',
      width: '170px',
      customTemplate: templates.action,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      isFrozen: true,
      index: 8,
    },
  ],
];
