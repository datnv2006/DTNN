import type { TemplateRef } from '@angular/core';
import type { ColumnDefinition } from '@cdtnn-core/ui';

export interface PreservationLotColumnTemplates {
  text: TemplateRef<unknown>;
  qty: TemplateRef<unknown>;
  importDate: TemplateRef<unknown>;
  docCount: TemplateRef<unknown>;
  action: TemplateRef<unknown>;
}

/**
 * 10 cột bảng Lô hàng lưu kho (Bảng cấp 1) theo đặc tả tra-cuu-nhat-ky-bao-quan.md:133-143:
 * STT · Điểm kho · Nhà kho · Ngăn/Lô · Loại hàng · Tên hàng hóa · Số lượng · Ngày nhập kho · Tổng số BB/phiếu · Thao tác.
 */
export const PRESERVATION_LOT_LIST_COLUMNS = (templates: PreservationLotColumnTemplates): ColumnDefinition[][] => [
  [
    {
      header: 'qualityPreservationDiary.lotTable.colSite',
      field: 'siteName',
      width: '180px',
      customTemplate: templates.text,
      index: 1,
    },
    {
      header: 'qualityPreservationDiary.lotTable.colBuilding',
      field: 'buildingName',
      width: '120px',
      customTemplate: templates.text,
      index: 2,
    },
    {
      header: 'qualityPreservationDiary.lotTable.colLot',
      field: 'lotName',
      width: '110px',
      customTemplate: templates.text,
      index: 3,
    },
    {
      header: 'qualityPreservationDiary.lotTable.colGoodsCategory',
      field: 'goodsCategoryName',
      width: '130px',
      customTemplate: templates.text,
      index: 4,
    },
    {
      header: 'qualityPreservationDiary.lotTable.colGoodsName',
      field: 'goodsName',
      width: '180px',
      customTemplate: templates.text,
      index: 5,
    },
    {
      header: 'qualityPreservationDiary.lotTable.colQty',
      field: 'qty',
      width: '120px',
      customTemplate: templates.qty,
      tdClassName: 'text-right',
      thClassName: 'text-right',
      index: 6,
    },
    {
      header: 'qualityPreservationDiary.lotTable.colImportDate',
      field: 'importDate',
      width: '130px',
      customTemplate: templates.importDate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 7,
    },
    {
      header: 'qualityPreservationDiary.lotTable.colTotalDocs',
      field: 'totalDocCount',
      width: '140px',
      customTemplate: templates.docCount,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 8,
    },
    {
      header: 'qualityPreservationDiary.lotTable.colAction',
      field: 'action',
      width: '170px',
      customTemplate: templates.action,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 9,
    },
  ],
];

/**
 * 8 cột bảng Lịch sử biên bản/phiếu (Bảng cấp 2) theo đặc tả tra-cuu-nhat-ky-bao-quan.md:163-170:
 * STT · Loại kiểm tra · Loại biên bản/phiếu · Số biên bản/phiếu · Ngày lập · Người lập · Trạng thái · Thao tác.
 */
export const PRESERVATION_HISTORY_COLUMNS: ColumnDefinition[][] = [
  [
    {
      header: 'qualityPreservationDiary.historyTable.colStt',
      field: 'stt',
      width: '60px',
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 1,
    },
    {
      header: 'qualityPreservationDiary.historyTable.colInspectionKind',
      field: 'inspectionKind',
      width: '180px',
      index: 2,
    },
    {
      header: 'qualityPreservationDiary.historyTable.colDocType',
      field: 'docType',
      width: '220px',
      index: 3,
    },
    {
      header: 'qualityPreservationDiary.historyTable.colDocNo',
      field: 'docNo',
      width: '180px',
      index: 4,
    },
    {
      header: 'qualityPreservationDiary.historyTable.colDocDate',
      field: 'docDate',
      width: '120px',
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 5,
    },
    {
      header: 'qualityPreservationDiary.historyTable.colCreator',
      field: 'creator',
      width: '160px',
      index: 6,
    },
    {
      header: 'qualityPreservationDiary.historyTable.colStatus',
      field: 'approvalStatus',
      width: '120px',
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 7,
    },
    {
      header: 'qualityPreservationDiary.historyTable.colAction',
      field: 'action',
      width: '110px',
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 8,
    },
  ],
];

