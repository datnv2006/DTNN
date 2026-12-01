import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';

export interface GoodsAttributeColumnTemplates {
  code: TemplateRef<unknown>;
  dataType: TemplateRef<unknown>;
  goodsCategory: TemplateRef<unknown>;
  updatedAt: TemplateRef<unknown>;
  updatedBy: TemplateRef<unknown>;
  status: TemplateRef<unknown>;
  action: TemplateRef<unknown>;
}

export const GOODS_ATTRIBUTE_LIST_COLUMNS = (
  templates: GoodsAttributeColumnTemplates,
  translate?: TranslateService,
): ColumnDefinition[][] => [
  [
    {
      header: translate ? translate.instant('goodsAttribute.column.code') : 'Mã thuộc tính',
      field: 'attributeCode',
      isShowSort: true,
      customTemplate: templates.code,
      index: 1,
    },
    {
      header: translate ? translate.instant('goodsAttribute.column.name') : 'Tên thuộc tính',
      field: 'attributeName',
      isShowSort: true,
      index: 2,
    },
    {
      header: translate ? translate.instant('goodsAttribute.column.dataType') : 'Kiểu dữ liệu',
      field: 'dataType',
      isShowSort: true,
      customTemplate: templates.dataType,
      index: 3,
    },
    {
      header: translate ? translate.instant('goodsAttribute.column.goodsCategory') : 'Loại hàng hóa áp dụng',
      field: 'goodsCategoryName',
      isShowSort: true,
      customTemplate: templates.goodsCategory,
      index: 4,
    },
    {
      header: translate ? translate.instant('goodsAttribute.column.updatedAt') : 'Ngày cập nhật',
      field: 'updatedAt',
      isShowSort: true,
      width: '140px',
      customTemplate: templates.updatedAt,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 5,
    },
    {
      header: translate ? translate.instant('goodsAttribute.column.updatedBy') : 'Người cập nhật',
      field: 'updatedBy',
      width: '140px',
      customTemplate: templates.updatedBy,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 6,
    },
    {
      // md 20/10: Trạng thái CHỈ hiện ở cột danh sách (không có trên form, không có trong lọc nâng cao).
      header: translate ? translate.instant('common.status') : 'Trạng thái',
      field: 'status',
      width: '140px',
      isShowSort: true,
      customTemplate: templates.status,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 7,
    },
    {
      header: translate ? translate.instant('goodsAttribute.column.action') : 'Thao tác',
      field: 'action',
      width: '120px',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: templates.action,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 8,
    },
  ],
];
