import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

export interface DocumentManagementListTemplates {
  nhapXuat: TemplateRef<unknown>;
  loaiHang: TemplateRef<unknown>;
  hinhThuc: TemplateRef<unknown>;
  documentNo: TemplateRef<unknown>;
  date: TemplateRef<unknown>;
  status: TemplateRef<unknown>;
  execStatus: TemplateRef<unknown>;
  lyDo: TemplateRef<unknown>;
  action: TemplateRef<unknown>;
}

/** 16 cột + Thao tác, theo đặc tả `quan-ly-van-ban.md` (STT do `cdtnn-table` tự thêm). */
export const DOCUMENT_MANAGEMENT_LIST_COLUMNS = (tpl: DocumentManagementListTemplates): ColumnDefinition[][] => [
  [
    {
      header: 'documentManagement.column.nhapXuat',
      field: 'nhapXuat',
      width: '110px',
      customTemplate: tpl.nhapXuat,
      index: 1,
    },
    {
      header: 'documentManagement.column.loaiHang',
      field: 'loaiHang',
      width: '110px',
      customTemplate: tpl.loaiHang,
      index: 2,
    },
    {
      header: 'documentManagement.column.hinhThuc',
      field: 'hinhThuc',
      width: '200px',
      customTemplate: tpl.hinhThuc,
      index: 3,
    },
    { header: 'documentManagement.column.documentType', field: 'loaiQd', width: '220px', index: 4 },
    {
      header: 'documentManagement.column.documentNo',
      field: 'documentNo',
      width: '170px',
      customTemplate: tpl.documentNo,
      index: 5,
    },
    { header: 'documentManagement.column.capThucHien', field: 'capThucHien', width: '110px', index: 6 },
    {
      header: 'documentManagement.column.ngayBanHanh',
      field: 'ngayBanHanh',
      width: '120px',
      customTemplate: tpl.date,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 7,
    },
    { header: 'documentManagement.column.donViBanHanh', field: 'donViBanHanh', width: '220px', index: 8 },
    { header: 'documentManagement.column.trichYeu', field: 'trichYeu', width: '280px', index: 9 },
    { header: 'documentManagement.column.soVbCanCu', field: 'soVbCanCu', width: '160px', index: 10 },
    { header: 'documentManagement.column.capVbCanCu', field: 'capVbCanCu', width: '120px', index: 11 },
    {
      header: 'documentManagement.column.ngayVbCanCu',
      field: 'ngayVbCanCu',
      width: '140px',
      customTemplate: tpl.date,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 12,
    },
    {
      header: 'documentManagement.column.trangThai',
      field: 'trangThai',
      width: '130px',
      customTemplate: tpl.status,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 13,
    },
    {
      header: 'documentManagement.column.trangThaiThucHien',
      field: 'trangThaiThucHien',
      width: '150px',
      customTemplate: tpl.execStatus,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 14,
    },
    { header: 'documentManagement.column.lyDo', field: 'lyDo', width: '240px', customTemplate: tpl.lyDo, index: 15 },
    {
      header: 'common.action',
      field: '',
      width: '120px',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: tpl.action,
      index: 16,
    },
  ],
];
