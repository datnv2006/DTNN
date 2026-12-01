import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

/** Mọi cột đều rộng như nhau (prototype: 160px) — bảng rộng nên cuộn ngang, cột Thao tác ghim phải. */
const COL_WIDTH = '160px';

/**
 * Thứ tự cột bám prototype `dm-to-chuc-giam-dinh` / doc `danh_muc_TCGD.md` §3.1:
 * Mã (MST) · Tên · Tên viết tắt · Loại tổ chức · Người đại diện · CCCD · Tỉnh/TP · Phường/Xã · SĐT · Email ·
 * Số văn bản/GCN · Ngày hiệu lực · Ngày hết hiệu lực · Ngày thành lập · Ngày cập nhật · Người cập nhật · Trạng thái · Thao tác.
 */
export const INSPECTION_ORG_LIST_COLUMNS = (templates: {
  code: TemplateRef<unknown>;
  text: TemplateRef<unknown>;
  orgType: TemplateRef<unknown>;
  date: TemplateRef<unknown>;
  status: TemplateRef<unknown>;
  action: TemplateRef<unknown>;
}): ColumnDefinition[][] => {
  const text = (field: string, header: string): ColumnDefinition => ({
    header: `inspectionOrg.field.${header}`,
    field,
    isShowSort: true,
    customTemplate: templates.text,
    width: COL_WIDTH,
  });
  const date = (field: string, header: string): ColumnDefinition => ({
    header: `inspectionOrg.field.${header}`,
    field,
    isShowSort: true,
    customTemplate: templates.date,
    tdClassName: 'text-center',
    thClassName: 'text-center',
    width: COL_WIDTH,
  });

  const columns: ColumnDefinition[] = [
    {
      header: 'inspectionOrg.field.taxCode',
      field: 'taxCode',
      isShowSort: true,
      customTemplate: templates.code,
      width: COL_WIDTH,
    },
    text('name', 'name'),
    text('shortName', 'shortName'),
    {
      // Sắp xếp theo loại tổ chức không có nghĩa (nhiều giá trị, nằm ở bảng con) nên không bật sort.
      header: 'inspectionOrg.field.orgType',
      field: 'orgTypes',
      customTemplate: templates.orgType,
      width: COL_WIDTH,
    },
    text('representative', 'representative'),
    text('representativeIdNo', 'representativeIdNo'),
    text('province', 'province'),
    text('ward', 'ward'),
    text('phone', 'phone'),
    text('email', 'email'),
    text('registrationNo', 'registrationNo'),
    date('registrationEffectiveDate', 'registrationEffectiveDate'),
    date('registrationExpiryDate', 'registrationExpiryDate'),
    date('foundedDate', 'foundedDate'),
    date('updatedAt', 'updatedAt'),
    text('updatedBy', 'updatedBy'),
    {
      header: 'common.status',
      field: 'status',
      isShowSort: true,
      customTemplate: templates.status,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      width: COL_WIDTH,
    },
    {
      header: 'common.action',
      field: '',
      width: '150px',
      customTemplate: templates.action,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      isFrozen: true,
    },
  ];

  return [columns.map((c, i) => ({ ...c, index: i + 1 }))];
};
