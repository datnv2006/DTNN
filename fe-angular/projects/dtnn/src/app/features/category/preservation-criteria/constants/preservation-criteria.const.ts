export const PRESERVATION_CRITERIA_REQUEST_ID = {
    SEARCH: 'PRESERVATION_CRITERIA_SEARCH',
    CREATE: 'PRESERVATION_CRITERIA_CREATE',
    UPDATE: 'PRESERVATION_CRITERIA_UPDATE',
    DELETE: 'PRESERVATION_CRITERIA_DELETE',
    BY_TYPE_ACTIVE: 'PRESERVATION_CRITERIA_BY_TYPE_ACTIVE',
    IMPORT: 'PRESERVATION_CRITERIA_IMPORT',
    EXPORT: 'PRESERVATION_CRITERIA_EXPORT',
    EXPORT_TEMPLATE: 'PRESERVATION_CRITERIA_EXPORT_TEMPLATE',
    DOMAIN_OPTIONS: 'PRESERVATION_CRITERIA_DOMAIN_OPTIONS',
    REGULATION_PREVIEW: 'PRESERVATION_CRITERIA_REGULATION_PREVIEW',
} as const;

export const PRESERVATION_CRITERIA_STATUS = { ACTIVE: 1, INACTIVE: 0 } as const;

/** Danh mục dùng chung (AP_DOMAIN.TYPE): Loại kiểm tra theo chi_tieu_so_bq.md, Loại chỉ tiêu theo DB (md gọi INDICATOR). */
export const PRESERVATION_CRITERIA_DOMAIN_TYPE = {
  CHECK_TYPE: 'STORAGE_CHECK',
  INDICATOR_TYPE: 'INDICATOR_TYPE',
  /** Đơn vị đo — danh mục dùng chung UNIT, lưu TÊN đơn vị (chi_tieu_so_bq.md). */
  UNIT: 'UNIT',
} as const;

/** Mặc định 6 bản ghi/trang (chi_tieu_so_bq.md, prototype). */
export const PRESERVATION_CRITERIA_DEFAULT_PAGE_SIZE = 6;
export const PRESERVATION_CRITERIA_PAGE_SIZE_OPTIONS = [
  { value: 6, label: '6' },
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];

export const PRESERVATION_CRITERIA_DEFAULT_SORT = { sortField: 'createdAt', sortDirection: 'DESC' } as const;
export const PRESERVATION_CRITERIA_TIE_BREAK_SORT = { field: 'id', direction: 'DESC' } as const;

export const PRESERVATION_CRITERIA_MAX_LENGTH = {
  maChiTieu: 50,
  tenChiTieu: 100,
  donViDo: 50,
  moTa: 1000,
  giaTriCell: 100,
  search: 500,
} as const;

/** Kiểu dữ liệu chỉ tiêu — danh sách hệ thống cố định (7 giá trị theo đặc tả) */
export const PRESERVATION_CRITERIA_DATA_TYPE_OPTIONS: { value: string; label: string }[] = [
  { value: 'So', label: 'Số' },
  { value: 'Chu', label: 'Chuỗi' },
  { value: 'Ngay', label: 'Ngày' },
  { value: 'Bool', label: 'Có/Không' },
  { value: 'Dropdown', label: 'Danh sách (chọn 1)' },
  { value: 'Multiselect', label: 'Danh sách (chọn nhiều)' },
  { value: 'Checklist', label: 'Checklistbox' },
];

/** Các kiểu dữ liệu cần hiện bảng Giá trị */
export const PRESERVATION_CRITERIA_VALUELIST_TYPES = ['Dropdown', 'Multiselect', 'Checklist'];

export function isValuelistType(value?: string | null): boolean {
  return !!value && PRESERVATION_CRITERIA_VALUELIST_TYPES.includes(value);
}

/** Trạng thái hiệu lực — danh sách hệ thống cố định, không load động */
export const PRESERVATION_CRITERIA_STATUS_OPTIONS: { value: number; label: string }[] = [
  { value: PRESERVATION_CRITERIA_STATUS.ACTIVE, label: 'Hiệu lực' },
  { value: PRESERVATION_CRITERIA_STATUS.INACTIVE, label: 'Hết hiệu lực' },
];

export function getDataTypeLabel(value?: string | null): string {
  return PRESERVATION_CRITERIA_DATA_TYPE_OPTIONS.find((o) => o.value === value)?.label ?? (value ?? '');
}
