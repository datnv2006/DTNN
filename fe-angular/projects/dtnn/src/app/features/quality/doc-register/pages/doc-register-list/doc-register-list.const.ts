import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

export interface DocRegisterColumnTemplates {
  /** Chữ thuần, rỗng hiện `—`. */
  text: TemplateRef<unknown>;
  /** Loại chứng từ: hiện TÊN, cột sắp xếp theo MÃ (backend chỉ sắp xếp được `docTypeCode`). */
  docType: TemplateRef<unknown>;
  /** Số chứng thư / Số phiếu — link mở popup Xem. */
  docNoLink: TemplateRef<unknown>;
  date: TemplateRef<unknown>;
  dateTime: TemplateRef<unknown>;
  /** Thời gian giám định: gộp Ngày nhận – Ngày trả. */
  physPeriod: TemplateRef<unknown>;
  /** Chỉ tiêu ATTP: gộp Ngày nhận – Ngày trả. */
  foodSafetyPeriod: TemplateRef<unknown>;
  attachments: TemplateRef<unknown>;
  status: TemplateRef<unknown>;
  action: TemplateRef<unknown>;
}

/**
 * Cột lưới Quản lý chứng thư — ĐÚNG thứ tự md `6-Quan-ly-chung-thu.md` dòng 39-56:
 * STT · Số hợp đồng · Loại chứng từ · Số chứng thư / Số phiếu · Ngày cấp · Chi cục DTNN khu vực · Điểm kho ·
 * Tên hàng hóa · Nhà cung cấp · Tổ chức giám định · Thời gian giám định · Chỉ tiêu ATTP · Gói thầu ·
 * File tài liệu đính kèm · Người tạo · Ngày tạo · Trạng thái · Thao tác (cột cuối). STT do bảng tự sinh.
 *
 * Chỉ bật sắp xếp ở cột backend sắp xếp được (`DocRegisterServiceImpl.SORT_FIELDS`): số hợp đồng, loại chứng từ, số
 * chứng thư, ngày cấp, tổ chức giám định, gói thầu, người tạo, ngày tạo, trạng thái. Cột lấy từ bảng khác (Chi cục, Điểm
 * kho, Tên hàng, Nhà cung cấp) hoặc gộp từ nhiều trường (hai cột khoảng ngày, số tài liệu) không sắp xếp được — bật sort
 * ở đó chỉ cho nút bấm không có tác dụng.
 */
export const DOC_REGISTER_LIST_COLUMNS = (templates: DocRegisterColumnTemplates): ColumnDefinition[][] => [
  [
    {
      header: 'qualityDocRegister.field.contractNo',
      field: 'contractNo',
      isShowSort: true,
      width: '200px',
      customTemplate: templates.text,
      index: 1,
    },
    {
      header: 'qualityDocRegister.field.docType',
      field: 'docTypeCode',
      isShowSort: true,
      width: '190px',
      customTemplate: templates.docType,
      index: 2,
    },
    {
      header: 'qualityDocRegister.field.docNo',
      field: 'docNo',
      isShowSort: true,
      width: '210px',
      customTemplate: templates.docNoLink,
      index: 3,
    },
    {
      header: 'qualityDocRegister.field.docDate',
      field: 'docDate',
      isShowSort: true,
      width: '120px',
      customTemplate: templates.date,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 4,
    },
    {
      header: 'qualityDocRegister.field.orgUnit',
      field: 'orgUnitName',
      width: '240px',
      customTemplate: templates.text,
      index: 5,
    },
    {
      header: 'qualityDocRegister.field.warehouse',
      field: 'warehouseLabel',
      width: '210px',
      customTemplate: templates.text,
      index: 6,
    },
    {
      header: 'qualityDocRegister.field.goods',
      field: 'goodsName',
      width: '180px',
      customTemplate: templates.text,
      index: 7,
    },
    {
      header: 'qualityDocRegister.field.supplier',
      field: 'supplierName',
      width: '230px',
      customTemplate: templates.text,
      index: 8,
    },
    {
      header: 'qualityDocRegister.field.inspectionOrg',
      field: 'inspectionOrg',
      isShowSort: true,
      width: '270px',
      customTemplate: templates.text,
      index: 9,
    },
    {
      header: 'qualityDocRegister.column.physPeriod',
      field: 'physSampleDate',
      width: '230px',
      customTemplate: templates.physPeriod,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      showTooltip: false,
      index: 10,
    },
    {
      header: 'qualityDocRegister.column.foodSafetyPeriod',
      field: 'foodSafetySampleDate',
      width: '230px',
      customTemplate: templates.foodSafetyPeriod,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      showTooltip: false,
      index: 11,
    },
    {
      header: 'qualityDocRegister.field.bidPackage',
      field: 'bidPackage',
      isShowSort: true,
      width: '140px',
      customTemplate: templates.text,
      index: 12,
    },
    {
      header: 'qualityDocRegister.column.attachments',
      field: 'attachmentCount',
      width: '170px',
      customTemplate: templates.attachments,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 13,
    },
    {
      header: 'common.createdBy',
      field: 'createdBy',
      isShowSort: true,
      width: '160px',
      customTemplate: templates.text,
      index: 14,
    },
    {
      header: 'common.createdDate',
      field: 'createdAt',
      isShowSort: true,
      width: '170px',
      customTemplate: templates.dateTime,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 15,
    },
    {
      header: 'common.status',
      field: 'status',
      isShowSort: true,
      width: '140px',
      customTemplate: templates.status,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 16,
    },
    {
      header: 'common.action',
      field: '',
      width: '130px',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: templates.action,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 17,
    },
  ],
];
