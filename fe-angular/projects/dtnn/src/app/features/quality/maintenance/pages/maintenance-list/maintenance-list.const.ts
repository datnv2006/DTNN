import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';
import type { MaintenanceTabKey } from '../../dto/maintenance.dto';

/** Các template cột dùng chung giữa 3 tab. */
export interface MaintenanceColumnTemplates {
  link: TemplateRef<unknown>;
  text: TemplateRef<unknown>;
  date: TemplateRef<unknown>;
  warrantyState: TemplateRef<unknown>;
  daysLeft: TemplateRef<unknown>;
  status: TemplateRef<unknown>;
  action: TemplateRef<unknown>;
  /** Tiêu đề cột Hành động — icon ⚙ như prototype. */
  actionHeader: TemplateRef<unknown>;
  /** STT tự dựng: cột Hành động phải đứng TRƯỚC STT mà STT sẵn có của bảng luôn nằm đầu. */
  rowNo: TemplateRef<unknown>;
  /** Tab Bảo hành: Tên hàng dạng `tên - năm SX - xuất xứ`, là link mở chi tiết (chế độ Xem). */
  goodsLink: TemplateRef<unknown>;
  /** Tab Bảo hành: trạng thái bảo hành 2 mức Còn / Hết hạn. */
  coverage: TemplateRef<unknown>;
  /** Tab Bảo hành: cột Thao tác CUỐI bảng — icon Xem · Cập nhật · Xóa + ⋮ Tải xuống. */
  trailingAction: TemplateRef<unknown>;
  /** Tab Bảo dưỡng: Chu kỳ BD format `N tháng/lần`. */
  cycle?: TemplateRef<unknown>;
}

/**
 * Thứ tự cột của prototype (`script.js` renderTableHead/renderTable): Chọn · Hành động (⚙ / ⋮) · STT ·
 * cột nghiệp vụ. quy-tac-chung.md: phân hệ chất lượng tạm GIỮ cột Hành động ở ĐẦU bảng.
 * Chọn dòng do bảng tự vẽ; `isShowOrder` phải tắt để STT không chen lên trước cột Hành động.
 */
const withLeadingColumns = (templates: MaintenanceColumnTemplates, cols: ColumnDefinition[]): ColumnDefinition[] =>
  [
    {
      header: '',
      field: '',
      width: '56px',
      headerTemplate: templates.actionHeader,
      customTemplate: templates.action,
      tdClassName: 'text-center',
      thClassName: 'text-center',
    },
    {
      header: 'common.order',
      field: '',
      width: '64px',
      customTemplate: templates.rowNo,
      tdClassName: 'text-center',
      thClassName: 'text-center',
    },
    ...cols,
  ].map((col, i) => ({ ...col, index: i + 1 }));

/**
 * Cột bảng theo TAB — bám `TAB_CONFIG` của prototype
 * (`QL-chat-luong/Quan-ly-bao-hanh-bao-duong/script.js:15`); riêng tab Tra cứu dùng bộ 16 cột của
 * bảng "Danh sách thiết bị" (`#tcbhTable`) chứ không phải bộ cột rút gọn.
 *
 * Tab Bảo dưỡng đặc tả bao-duong-vt-tb.md (30/09): 8 cột chuẩn:
 * STT · Loại VTTB · Tên hàng (link Xem) · Chu kỳ BD · Ngày BD gần nhất · Ngày BD kế tiếp · Trạng thái · Thao tác (cuối bảng).
 */
export const MAINTENANCE_LIST_COLUMNS = (
  templates: MaintenanceColumnTemplates,
  tab: MaintenanceTabKey,
): ColumnDefinition[][] => {
  if (tab === 'bao-duong') {
    return [
      [
        {
          header: 'common.order',
          field: '',
          width: '64px',
          customTemplate: templates.rowNo,
          tdClassName: 'text-center',
          thClassName: 'text-center',
        },
        {
          header: 'qualityMaintenance.column.goodsCategory',
          field: 'goodsCategoryName',
          width: '200px',
          customTemplate: templates.text,
        },
        {
          header: 'qualityMaintenance.column.goodsName',
          field: 'goodsName',
          width: '300px',
          customTemplate: templates.goodsLink,
        },
        {
          header: 'qualityMaintenance.column.maintenanceCycle',
          field: 'maintenanceCycleMonths',
          width: '140px',
          customTemplate: templates.cycle ?? templates.text,
          tdClassName: 'text-center',
          thClassName: 'text-center',
        },
        {
          header: 'qualityMaintenance.column.lastMaintenanceDate',
          field: 'lastMaintenanceDate',
          width: '160px',
          customTemplate: templates.date,
          tdClassName: 'text-center',
          thClassName: 'text-center',
        },
        {
          header: 'qualityMaintenance.column.nextMaintenanceDate',
          field: 'nextMaintenanceDate',
          width: '160px',
          customTemplate: templates.date,
          tdClassName: 'text-center',
          thClassName: 'text-center',
        },
        {
          header: 'common.status',
          field: 'approvalStatus',
          width: '130px',
          customTemplate: templates.status,
          tdClassName: 'text-center',
          thClassName: 'text-center',
        },
        {
          header: 'common.action',
          field: '',
          width: '150px',
          customTemplate: templates.trailingAction,
          tdClassName: 'text-center',
          thClassName: 'text-center',
        },
      ].map((col, i) => ({ ...col, index: i + 1 })),
    ];
  }

  if (tab === 'tra-cuu-bh') {
    return [
      [
        { header: 'qualityMaintenance.column.goodsCategory', field: 'goodsCategoryName', width: '150px', index: 1 },
        { header: 'qualityMaintenance.column.goodsName', field: 'goodsName', width: '200px', index: 2 },
        { header: 'qualityMaintenance.column.serialNo', field: 'serialNo', width: '130px', index: 3 },
        { header: 'qualityMaintenance.column.siteName', field: 'siteName', width: '150px', index: 4 },
        { header: 'qualityMaintenance.column.binName', field: 'binName', width: '120px', index: 5 },
        {
          header: 'qualityMaintenance.column.importDate',
          field: 'importDate',
          width: '120px',
          customTemplate: templates.date,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 6,
        },
        {
          header: 'qualityMaintenance.column.warrantyStartDate',
          field: 'warrantyStartDate',
          width: '140px',
          customTemplate: templates.date,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 7,
        },
        {
          header: 'qualityMaintenance.column.warrantyEndDate',
          field: 'warrantyEndDate',
          width: '130px',
          customTemplate: templates.date,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 8,
        },
        {
          header: 'qualityMaintenance.column.warrantyMonths',
          field: 'warrantyMonths',
          width: '120px',
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 9,
        },
        {
          // Tính ở FE theo ngày xem — xem `warrantyDaysLeft`.
          header: 'qualityMaintenance.column.daysLeft',
          field: 'warrantyEndDate',
          width: '130px',
          customTemplate: templates.daysLeft,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 10,
        },
        { header: 'qualityMaintenance.column.partnerOrg', field: 'partnerOrg', width: '180px', index: 11 },
        { header: 'qualityMaintenance.column.managingOrg', field: 'managingOrg', width: '150px', index: 12 },
        { header: 'qualityMaintenance.column.providerOrg', field: 'providerOrg', width: '180px', index: 13 },
        {
          header: 'qualityMaintenance.column.lastServiceDate',
          field: 'serviceToDate',
          width: '150px',
          customTemplate: templates.date,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 14,
        },
        {
          header: 'qualityMaintenance.column.serviceCount',
          field: 'serviceCount',
          width: '110px',
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 15,
        },
        {
          header: 'qualityMaintenance.column.warrantyState',
          field: 'warrantyState',
          width: '140px',
          customTemplate: templates.warrantyState,
          tdClassName: 'text-center',
          thClassName: 'text-center',
          index: 16,
        },
      ],
    ];
  }

  // Mặc định: tab Bảo hành — đặc tả bao-hanh-vt-tb.md (BA gửi 30/09) "Cột bảng danh sách":
  // (chọn) · STT · Loại VTTB · Tên hàng · Trạng thái bảo hành · Trạng thái · Thao tác (CUỐI bảng).
  return [
    [
      {
        header: 'common.order',
        field: '',
        width: '64px',
        customTemplate: templates.rowNo,
        tdClassName: 'text-center',
        thClassName: 'text-center',
      },
      {
        header: 'qualityMaintenance.column.goodsCategory',
        field: 'goodsCategoryName',
        width: '200px',
        customTemplate: templates.text,
      },
      {
        header: 'qualityMaintenance.column.goodsName',
        field: 'goodsName',
        width: '300px',
        customTemplate: templates.goodsLink,
      },
      {
        header: 'qualityMaintenance.column.warrantyState',
        field: 'warrantyState',
        width: '170px',
        customTemplate: templates.coverage,
        tdClassName: 'text-center',
        thClassName: 'text-center',
      },
      {
        header: 'common.status',
        field: 'approvalStatus',
        width: '130px',
        customTemplate: templates.status,
        tdClassName: 'text-center',
        thClassName: 'text-center',
      },
      {
        header: 'common.action',
        field: '',
        width: '150px',
        customTemplate: templates.trailingAction,
        tdClassName: 'text-center',
        thClassName: 'text-center',
      },
    ].map((col, i) => ({ ...col, index: i + 1 })),
  ];
};

/** Cột lưới "Lịch sử bảo hành / sửa chữa" bung inline dưới bảng. */
export const MAINTENANCE_SERVICE_LOG_COLUMNS = (dateTemplate: TemplateRef<unknown>): ColumnDefinition[][] => [
  [
    {
      header: 'qualityMaintenance.column.serviceDate',
      field: 'serviceFromDate',
      width: '140px',
      customTemplate: dateTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 1,
    },
    { header: 'qualityMaintenance.column.serviceContent', field: 'resultDesc', width: '320px', index: 2 },
    { header: 'qualityMaintenance.column.performedBy', field: 'providerOrg', width: '200px', index: 3 },
    { header: 'qualityMaintenance.column.acceptanceResult', field: 'acceptanceResult', width: '200px', index: 4 },
    { header: 'qualityMaintenance.column.note', field: 'note', width: '200px', index: 5 },
  ],
];
