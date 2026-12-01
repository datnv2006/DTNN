import { TemplateRef } from '@angular/core';
import { ColumnDefinition } from '@cdtnn-core/ui';

export const DOCUMENT_LIST_PAGE_SIZE_OPTIONS: { value: number; label: string }[] = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

/**
 * Danh sách Quyết định xuất hàng (quyet-dinh-xuat-giao-nhiem-vu.md §4.1): phân trang 5 / 10 / 20 / 50, mặc định 10 — chiều nhập và
 * các chứng từ khác giữ {@link DOCUMENT_LIST_PAGE_SIZE_OPTIONS}.
 */
export const DECISION_EXPORT_PAGE_SIZE_OPTIONS: { value: number; label: string }[] = [
  { value: 5, label: '5' },
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];

/** Trích yếu của danh sách Quyết định xuất: tối đa 30 ký tự kèm "…", rê chuột hiện đủ (md §4.1). */
export const DECISION_EXPORT_ABSTRACT_MAX_CHARS = 30;

/** Trích yếu của danh sách Báo cáo kết quả xuất hàng: tối đa 40 ký tự kèm "…", rê chuột hiện đủ (bao-cao-ket-qua.md). */
export const REPORT_EXPORT_ABSTRACT_MAX_CHARS = 40;

/** Bộ chọn số dòng / trang của danh sách: Quyết định xuất hàng dùng 5/10/20/50, còn lại giữ bộ chung. */
export function pageSizeOptionsFor(
  direction: string,
  docGroup: string | null | undefined,
): { value: number; label: string }[] {
  return direction === 'export' && isDecisionGroup(docGroup) ? DECISION_EXPORT_PAGE_SIZE_OPTIONS : DOCUMENT_LIST_PAGE_SIZE_OPTIONS;
}

/**
 * Số ký tự tối đa của ô danh sách (`null` = không cắt). Chỉ cột Trích yếu của chiều xuất: Quyết định 30 ký tự, Báo cáo kết quả
 * (BCKQ) 40 ký tự.
 */
export function cellMaxCharsFor(
  direction: string,
  docGroup: string | null | undefined,
  fieldKey: string,
  docCode?: string | null,
): number | null {
  if (direction !== 'export' || fieldKey.toUpperCase() !== 'ABSTRACT') {
    return null;
  }
  if (isDecisionGroup(docGroup)) {
    return DECISION_EXPORT_ABSTRACT_MAX_CHARS;
  }
  return (docCode ?? '').trim().toUpperCase() === 'BCKQ' ? REPORT_EXPORT_ABSTRACT_MAX_CHARS : null;
}

/** Cắt chữ dài quá `max` ký tự thành `max` ký tự + "…"; `truncated` cho biết có bị cắt (để bật tooltip đủ chữ). */
export function truncateCell(text: string, max: number | null): { text: string; truncated: boolean } {
  if (max === null || text.length <= max) {
    return { text, truncated: false };
  }
  return { text: `${text.slice(0, max).trimEnd()}…`, truncated: true };
}

function isDecisionGroup(docGroup: string | null | undefined): boolean {
  return (docGroup ?? '').trim().toUpperCase() === DECISION_DOC_GROUP;
}

/** Chứng từ xuất hàng có cột "Tổng SL" mà tiêu đề kèm đơn vị theo loại hàng (lenh-xuat-kho.md §Danh sách). */
const TOTAL_QTY_UNIT_DOC_CODES: ReadonlySet<string> = new Set(['LXK', 'PXK', 'BBGN_X']);

/**
 * Tiêu đề cột Tổng SL: *Tổng SL (Kg)* với Lương thực · Muối, *Tổng SL (Chiếc)* với Vật tư. Chỉ LXK / PXK / BBGN_X của chiều xuất;
 * nhãn đã có ngoặc đơn vị (vd PHH cấu hình sẵn "Tổng SL (Kg)") hoặc cột khác thì giữ nguyên.
 */
export function listColumnHeader(
  direction: string,
  docCode: string | null | undefined,
  fieldKey: string,
  label: string,
  goodsGroup: string | null | undefined,
): string {
  if (
    direction !== 'export' ||
    fieldKey.toUpperCase() !== 'TOTAL_QTY' ||
    !TOTAL_QTY_UNIT_DOC_CODES.has((docCode ?? '').trim().toUpperCase()) ||
    label.includes('(')
  ) {
    return label;
  }
  const unit = (goodsGroup ?? '').trim().toUpperCase() === 'VT' ? 'Chiếc' : 'Kg';
  return `${label} (${unit})`;
}

/**
 * Danh sách xuất hàng có ô chọn nhiều dòng để xóa (md: LXK, Bảng kê cân hàng, Biên bản giao nhận, Biên bản xác định hao - dôi,
 * Báo cáo kết quả). Ô chọn chỉ mở cho bản Dự thảo — BE chỉ cho xóa bản Dự thảo.
 */
const BULK_DELETE_EXPORT_DOC_CODES: ReadonlySet<string> = new Set(['LXK', 'BKCH_X', 'BBGN_X', 'BBHD', 'BCKQ']);

export function canBulkDeleteInList(direction: string, docCode: string | null | undefined): boolean {
  return direction === 'export' && BULK_DELETE_EXPORT_DOC_CODES.has((docCode ?? '').trim().toUpperCase());
}

/** Dòng tích chọn được: Dự thảo (trạng thái rỗng coi như Dự thảo, cùng luật Sửa / Xóa của cột Thao tác). */
export function isBulkDeletableStatus(approvalStatus: string | null | undefined): boolean {
  return !approvalStatus || approvalStatus === DOCUMENT_APPROVAL_STATUS.draft;
}

/**
 * Chứng từ xuất hàng có dải tab trạng thái (Tất cả · Dự thảo · Chờ duyệt · Đã duyệt · Từ chối, mỗi tab kèm số đếm) khi
 * danh sách mở ĐỘC LẬP. Mở trong quy trình thì ẩn (thanh lọc chung thay thế). Bảng kê cân hàng và Quyết định không có tab.
 */
const STATUS_TAB_EXPORT_DOC_CODES: ReadonlySet<string> = new Set(['LXK', 'PXK', 'PHH', 'BBGN_X', 'BBHD', 'BCKQ', 'BBTK']);

export interface StatusTab {
  /** `ALL` hoặc mã trạng thái duyệt. */
  key: string;
  label: string;
}

/** Thứ tự tab theo md; bản Đã hủy chỉ nằm trong Tất cả nên không có tab riêng. */
export const STATUS_TABS: readonly StatusTab[] = [
  { key: 'ALL', label: 'Tất cả' },
  { key: 'DuThao', label: 'Dự thảo' },
  { key: 'ChoDuyet', label: 'Chờ duyệt' },
  { key: 'DaDuyet', label: 'Đã duyệt' },
  { key: 'TuChoi', label: 'Từ chối' },
];

/**
 * Ô danh sách trống thì hiện giá trị của khoá khác (md): Biên bản xác định hao - dôi để trống Ngày lập (chưa chặn lưu) thì
 * danh sách hiện Ngày kết thúc xuất (bien-ban-hao-doi.md:130). `null` = không có khoá dự phòng.
 */
export function listCellFallbackKey(docCode: string | null | undefined, fieldKey: string): string | null {
  return (docCode ?? '').trim().toUpperCase() === 'BBHD' && fieldKey.toUpperCase() === 'DOC_DATE' ? 'EXPORT_END_DATE' : null;
}

export function statusTabsEnabled(direction: string, docCode: string | null | undefined, inProcess: boolean): boolean {
  return direction === 'export' && !inProcess && STATUS_TAB_EXPORT_DOC_CODES.has((docCode ?? '').trim().toUpperCase());
}

/** Mã trạng thái duyệt — khớp `DOC_HEADER.APPROVAL_STATUS` của config-engine-service. */
export const DOCUMENT_APPROVAL_STATUS = {
  draft: 'DuThao',
  pending: 'ChoDuyet',
  approved: 'DaDuyet',
  rejected: 'TuChoi',
  cancelled: 'DaHuy',
} as const;

/** `DOC_TYPE.DOC_GROUP` của Quyết định (Quyết định xuất hàng, nhập hàng…). */
export const DECISION_DOC_GROUP = 'DECISION';

/**
 * Nút Thêm mới của màn danh sách. Nhập hàng ở chế độ Tra cứu không có (chứng từ lập từ cây tiến trình). Xuất hàng có, TRỪ
 * Quyết định: do cấp trên ban hành, nhập từ Quản lý văn bản, không tạo ở đây (0-thiet-ke-tong-quan.md §4.3).
 */
export function canCreateInList(direction: string, docGroup: string | null | undefined): boolean {
  if (direction === 'import') {
    return false;
  }
  return (docGroup ?? '').trim().toUpperCase() !== DECISION_DOC_GROUP;
}

/** Trạng thái thực hiện của Quyết định — BE suy ra (`executionStatus`), không sửa tay. */
export const DOCUMENT_EXECUTION_STATUS = {
  notStarted: 'ChuaThucHien',
  inProgress: 'DangThucHien',
  completed: 'HoanThanh',
} as const;

export const DOCUMENT_EXECUTION_STATUS_LABELS: Record<string, string> = {
  [DOCUMENT_EXECUTION_STATUS.notStarted]: 'Chưa thực hiện',
  [DOCUMENT_EXECUTION_STATUS.inProgress]: 'Đang thực hiện',
  [DOCUMENT_EXECUTION_STATUS.completed]: 'Hoàn thành',
};

export const DOCUMENT_APPROVAL_STATUS_OPTIONS: { label: string; value: string }[] = [
  { label: 'Tất cả trạng thái', value: '' },
  { label: 'Dự thảo', value: DOCUMENT_APPROVAL_STATUS.draft },
  { label: 'Chờ duyệt', value: DOCUMENT_APPROVAL_STATUS.pending },
  { label: 'Đã duyệt', value: DOCUMENT_APPROVAL_STATUS.approved },
  { label: 'Từ chối', value: DOCUMENT_APPROVAL_STATUS.rejected },
  { label: 'Đã hủy', value: DOCUMENT_APPROVAL_STATUS.cancelled },
];

/** Số năm liệt kê ở bộ lọc Năm (năm hiện tại và các năm liền trước). */
const DOCUMENT_YEAR_COUNT = 4;

/** Bộ lọc Năm sinh theo năm hiện tại (mới nhất trước), không khai cứng danh sách năm. */
export const documentYearOptions = (now: Date = new Date()): { label: string; value: number | string }[] => [
  { label: 'Tất cả các năm', value: '' },
  ...Array.from({ length: DOCUMENT_YEAR_COUNT }, (_, i) => {
    const year = now.getFullYear() - i;
    return { label: String(year), value: year };
  }),
];

export const DOCUMENT_YEAR_OPTIONS: { label: string; value: number | string }[] = documentYearOptions();

/**
 * Khoá trạng thái mà màn danh sách đã tự vẽ ở cột Trạng thái (huy hiệu: Trạng thái thực hiện nếu chứng từ có theo dõi,
 * không thì trạng thái duyệt). Cột cấu hình `DOC_TYPE_LIST_COL` trỏ vào các khoá này chỉ in được giá trị thô (`DuThao`)
 * và lặp lại cột Trạng thái nên bị bỏ khi dựng cột.
 */
const STATUS_LIST_COL_KEYS = new Set(['APPROVAL_STATUS', 'EXECUTION_STATUS']);

export function isStatusListCol(fieldKey: string | null | undefined): boolean {
  return STATUS_LIST_COL_KEYS.has(String(fieldKey ?? '').trim().toUpperCase());
}

/**
 * Cột *Ngày xử lý* (khoá ảo `PROCESSED_AT`, BE tính lúc đọc: Đã duyệt = ngày ký số · Từ chối = ngày từ chối · Đã hủy = ngày hủy)
 * — quy-uoc-ql-nk.md §Danh sách: đặt **ngay sau Trạng thái**, chung cho danh sách chứng từ **nhập hàng**. Loại chứng từ dùng chung
 * 2 chiều (vd Báo cáo kết quả) cấu hình cột này thì danh sách xuất bỏ đi.
 */
export const PROCESSED_AT_LIST_COL_KEY = 'PROCESSED_AT';

export function isProcessedAtListCol(fieldKey: string | null | undefined): boolean {
  return String(fieldKey ?? '').trim().toUpperCase() === PROCESSED_AT_LIST_COL_KEY;
}

/** Cột Trạng thái + Thao tác — dùng chung cho bộ cột mặc định và bộ cột theo cấu hình DOC_TYPE_LIST_COL. */
export const DOCUMENT_LIST_TAIL_COLUMNS = (
  statusTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
  statusHeader: string,
  startIndex: number,
): ColumnDefinition[] => [
  {
    header: statusHeader,
    field: 'approvalStatus',
    width: '150px',
    tdClassName: 'text-center',
    thClassName: 'text-center',
    customTemplate: statusTemplate,
    index: startIndex,
  },
  {
    header: 'common.action',
    field: '',
    width: '120px',
    isFrozen: true,
    alignFrozen: 'right',
    customTemplate: actionTemplate,
    index: startIndex + 1,
  },
];

export const DOCUMENT_LIST_COLUMNS = (
  docNoTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  dateTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
      header: 'Số chứng từ / biên bản',
      field: 'docNo',
      width: '180px',
      isShowSort: true,
      customTemplate: docNoTemplate,
      index: 1,
    },
    {
      header: 'Loại biểu mẫu / chứng từ',
      field: 'docTypeName',
      width: '260px',
      isShowSort: true,
      index: 2,
    },
    {
      header: 'Năm KH',
      field: 'planYear',
      width: '100px',
      tdClassName: 'text-center',
      thClassName: 'text-center',
      isShowSort: true,
      index: 3,
    },
    {
      header: 'Trích yếu',
      field: 'abstractText',
      width: '240px',
      index: 4,
    },
    {
      header: 'Ngày lập',
      field: 'createdAt',
      width: '130px',
      tdClassName: 'text-center',
      thClassName: 'text-center',
      customTemplate: dateTemplate,
      index: 5,
    },
    ...DOCUMENT_LIST_TAIL_COLUMNS(statusTemplate, actionTemplate, 'Trạng thái', 6),
  ],
];
