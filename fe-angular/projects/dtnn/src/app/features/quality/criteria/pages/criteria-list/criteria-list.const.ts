import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

/**
 * Cột bảng bộ chỉ tiêu — dựng theo đúng thứ tự header của prototype
 * (`QL-chat-luong/Quan-ly-chi-tieu-chat-luong/Danh-muc-chi-tieu-chat-luong/index.html`).
 *
 * Cờ `warehouseScope` chèn thêm cột **Hình thức bảo quản** ngay sau Tên hàng hóa — đúng vị trí
 * bản mockup Chỉ tiêu kho đang để. Một hàm dựng cột cho cả 2 màn thay vì 2 mảng gần giống nhau:
 * đổi nhãn/độ rộng một lần là cả hai màn cùng theo.
 */
export const QUALITY_CRITERIA_LIST_COLUMNS = (
  templates: {
    applyScope: TemplateRef<unknown>;
    date: TemplateRef<unknown>;
    methods: TemplateRef<unknown>;
    status: TemplateRef<unknown>;
    action: TemplateRef<unknown>;
    code: TemplateRef<unknown>;
  },
  warehouseScope: boolean,
): ColumnDefinition[][] => {
  const columns: ColumnDefinition[] = [
    {
      header: 'qualityCriteria.column.criteriaCode',
      field: 'criteriaCode',
      isShowSort: true,
      width: '150px',
      customTemplate: templates.code,
      index: 1,
    },
    {
      header: 'qualityCriteria.column.criteriaSetName',
      field: 'criteriaSetName',
      isShowSort: true,
      width: '240px',
      index: 2,
    },
    {
      header: 'qualityCriteria.column.goodsCategory',
      field: 'goodsCategoryName',
      width: '140px',
      index: 3,
    },
    {
      header: 'qualityCriteria.column.goodsName',
      field: 'goodsName',
      width: '160px',
      index: 4,
    },
  ];

  if (warehouseScope) {
    columns.push({
      header: 'qualityCriteria.column.preservationMethods',
      field: 'preservationMethods',
      width: '180px',
      customTemplate: templates.methods,
      index: 5,
    });
  }

  columns.push(
    {
      header: 'qualityCriteria.column.applyScope',
      field: 'applyScope',
      width: '140px',
      customTemplate: templates.applyScope,
      index: 6,
    },
    {
      header: 'qualityCriteria.column.effectiveDate',
      field: 'effectiveDate',
      width: '130px',
      customTemplate: templates.date,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 7,
    },
    {
      header: 'qualityCriteria.column.expiryDate',
      field: 'expiryDate',
      width: '140px',
      customTemplate: templates.date,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 8,
    },
    {
      header: 'qualityCriteria.column.legalDoc',
      field: 'legalDoc',
      width: '200px',
      index: 9,
    },
    {
      header: 'qualityCriteria.column.updatedBy',
      field: 'updatedBy',
      width: '130px',
      index: 10,
    },
    {
      header: 'common.status',
      field: 'status',
      width: '130px',
      customTemplate: templates.status,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 11,
    },
    {
      header: 'common.action',
      field: '',
      width: '120px',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: templates.action,
      index: 12,
    },
  );

  return [columns];
};

/**
 * Cột của lưới "Danh sách chỉ tiêu" — dùng chung cho panel bung inline dưới bảng master VÀ khối
 * chỉ tiêu ở trang Xem chi tiết (prototype dựng cùng một `buildChiTieuConTableHtml`).
 *
 * `readOnly` bỏ hẳn cột Thao tác: trang xem và bộ đã hết hiệu lực đều không cho sửa/xóa, để lại
 * cột trống chỉ tổ khiến người dùng bấm vào rồi không có gì xảy ra.
 */
export const QUALITY_CRITERIA_ITEM_COLUMNS = (
  templates: { action?: TemplateRef<unknown> },
  warehouseScope: boolean,
  readOnly = false,
): ColumnDefinition[][] => {
  const columns: ColumnDefinition[] = [
    { header: 'qualityCriteria.column.sectionTitle', field: 'sectionTitle', width: '180px', index: 1 },
    { header: 'qualityCriteria.column.itemCode', field: 'itemCode', width: '130px', index: 2 },
    { header: 'qualityCriteria.column.itemName', field: 'name', width: '260px', index: 3 },
    { header: 'qualityCriteria.column.requirement', field: 'requirement', width: '200px', index: 4 },
  ];

  // Chỉ tiêu kho không đo bằng đơn vị nên bỏ cột này, khớp form của prototype.
  if (!warehouseScope) {
    columns.push({ header: 'qualityCriteria.column.uom', field: 'uom', width: '90px', index: 5 });
  }

  // "Tiêu chuẩn áp dụng" chỉ nhập ở popup (lưu KHÓA REGULATION_TYPE_ID), KHÔNG hiển thị thành cột ở cả hai màn
  // (md Danh-muc-chi-tieu-kho.md 12/10 và Danh-muc-chi-tieu-chat-luong.md 21/10: "không hiển thị thành cột ở bảng").

  if (!readOnly && templates.action) {
    columns.push({
      header: 'common.action',
      field: '',
      width: '110px',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: templates.action,
      index: 7,
    });
  }

  return [columns];
};
