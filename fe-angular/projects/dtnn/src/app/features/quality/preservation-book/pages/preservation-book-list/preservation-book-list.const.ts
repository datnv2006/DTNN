import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

export interface PreservationBookColumnTemplates {
  /** "Số sổ" — link mở màn xem chi tiết đầy đủ M05-HD. */
  bookLink: TemplateRef<unknown>;
  qty: TemplateRef<unknown>;
  importPeriod: TemplateRef<unknown>;
  text: TemplateRef<unknown>;
  logStatus: TemplateRef<unknown>;
  status: TemplateRef<unknown>;
  action: TemplateRef<unknown>;
}

/**
 * Cột bảng Sổ theo dõi bảo quản — đúng thứ tự đặc tả `So-bao-quan.md` 30/09, mục "Vùng danh sách":
 * Số sổ · Điểm kho dự trữ · Kho · Lô · Ngăn · Loại hàng · Tên hàng · Số lượng · Thời gian nhập ·
 * Phương thức bảo quản · Họ và tên thủ kho · Trạng thái sổ · Trạng thái · Thao tác (⋮, cuối bảng).
 *
 * Cột gộp "Số lô/ngăn/kho" cũ đã TÁCH thành 3 cột Kho · Lô · Ngăn; panel nhật ký giờ mở bằng cách
 * bấm vào DÒNG (trừ ô chọn / link Số sổ / cột Thao tác), không còn link riêng.
 */
export const PRESERVATION_BOOK_LIST_COLUMNS = (
  templates: PreservationBookColumnTemplates,
): ColumnDefinition[][] => [
  [
    {
      header: 'qualityPreservationBook.column.bookNo',
      field: 'bookNo',
      isShowSort: true,
      width: '210px',
      customTemplate: templates.bookLink,
      index: 1,
    },
    { header: 'qualityPreservationBook.column.siteName', field: 'siteName', width: '170px', customTemplate: templates.text, index: 2 },
    { header: 'qualityPreservationBook.column.buildingName', field: 'buildingName', width: '130px', customTemplate: templates.text, index: 3 },
    { header: 'qualityPreservationBook.column.lotName', field: 'lotName', width: '110px', customTemplate: templates.text, index: 4 },
    { header: 'qualityPreservationBook.column.compartmentName', field: 'compartmentName', width: '110px', customTemplate: templates.text, index: 5 },
    {
      header: 'qualityPreservationBook.column.goodsCategoryName',
      field: 'goodsCategoryName',
      width: '130px',
      customTemplate: templates.text,
      index: 6,
    },
    { header: 'qualityPreservationBook.column.goodsName', field: 'goodsName', width: '180px', customTemplate: templates.text, index: 7 },
    {
      header: 'qualityPreservationBook.column.qty',
      field: 'qty',
      width: '130px',
      customTemplate: templates.qty,
      tdClassName: 'text-right',
      thClassName: 'text-right',
      index: 8,
    },
    {
      header: 'qualityPreservationBook.column.importPeriod',
      field: 'importFromDate',
      width: '220px',
      customTemplate: templates.importPeriod,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 9,
    },
    {
      header: 'qualityPreservationBook.column.preservationMethod',
      field: 'preservationMethod',
      width: '170px',
      customTemplate: templates.text,
      index: 10,
    },
    {
      header: 'qualityPreservationBook.column.keeper',
      field: 'keeper',
      width: '170px',
      customTemplate: templates.text,
      index: 11,
    },
    {
      header: 'qualityPreservationBook.column.logStatus',
      field: 'logStatus',
      width: '120px',
      customTemplate: templates.logStatus,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 12,
    },
    {
      header: 'common.status',
      field: 'approvalStatus',
      width: '130px',
      customTemplate: templates.status,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 13,
    },
    {
      header: 'common.action',
      field: '',
      width: '90px',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: templates.action,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 14,
    },
  ],
];

/**
 * Cột lưới "Nhật ký theo dõi bảo quản" bung inline dưới bảng sổ (đặc tả 12/10): STT · Ngày kiểm
 * tra · Loại kiểm tra · Người thực hiện · Nội dung kiểm tra · Ghi chú & Cảnh báo · Trạng thái (Đã duyệt /
 * Đã hủy) · Lý do hủy · Thao tác.
 *
 * Cột Thao tác CHỈ có icon "Xem chi tiết" từng lần ghi — không sửa/xóa/ký ở panel danh sách.
 */
export const PRESERVATION_LOG_COLUMNS = (templates: {
  date: TemplateRef<unknown>;
  checkType: TemplateRef<unknown>;
  performer: TemplateRef<unknown>;
  content: TemplateRef<unknown>;
  result: TemplateRef<unknown>;
  incident: TemplateRef<unknown>;
  incidentStatus: TemplateRef<unknown>;
  incidentScope: TemplateRef<unknown>;
  text: TemplateRef<unknown>;
  rowStatus: TemplateRef<unknown>;
  cancelReason: TemplateRef<unknown>;
  action: TemplateRef<unknown>;
}): ColumnDefinition[][] => {
  // Thứ tự cột theo đặc tả 21/10 (STT do bảng tự đánh): Ngày kiểm tra · Loại kiểm tra · Người thực hiện · Nội dung kiểm
  // tra · Kết quả kiểm tra · Xử lý sự cố · Trạng thái xử lý · Phạm vi xử lý · Ghi chú & Cảnh báo · Trạng thái · Lý do hủy
  // · Thao tác.
  const center = { tdClassName: 'text-center', thClassName: 'text-center' };
  const columns: ColumnDefinition[] = [
    { header: 'qualityPreservationBook.column.logDate', field: 'logDate', width: '160px', customTemplate: templates.date, ...center },
    { header: 'qualityPreservationBook.column.checkType', field: 'checkType', width: '130px', customTemplate: templates.checkType },
    { header: 'qualityPreservationBook.column.performer', field: 'performer', width: '190px', customTemplate: templates.performer },
    { header: 'qualityPreservationBook.column.logContent', field: 'items', width: '240px', customTemplate: templates.content },
    { header: 'qualityPreservationBook.column.checkResult', field: 'result', width: '130px', customTemplate: templates.result, ...center },
    { header: 'qualityPreservationBook.column.incident', field: 'hasIncident', width: '110px', customTemplate: templates.incident, ...center },
    { header: 'qualityPreservationBook.column.incidentStatus', field: 'incidentStatus', width: '130px', customTemplate: templates.incidentStatus, ...center },
    { header: 'qualityPreservationBook.column.incidentScope', field: 'incidentScope', width: '190px', customTemplate: templates.incidentScope },
    { header: 'qualityPreservationBook.column.logResult', field: 'note', width: '220px', customTemplate: templates.text },
    { header: 'qualityPreservationBook.column.logRowStatus', field: 'status', width: '120px', customTemplate: templates.rowStatus, ...center },
    { header: 'qualityPreservationBook.column.cancelReason', field: 'cancelReason', width: '200px', customTemplate: templates.cancelReason },
    { header: 'common.action', field: '', width: '110px', customTemplate: templates.action, ...center },
  ];
  // cdtnn-table chỉ vẽ ô thân bảng cho cột có `index` (core `computedColumn`) — thiếu là dòng rỗng.
  return [columns.map((column, i) => ({ ...column, index: i + 1 }))];
};
