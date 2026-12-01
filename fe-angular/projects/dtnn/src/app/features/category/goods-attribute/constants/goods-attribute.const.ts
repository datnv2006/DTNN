/**
 * Bộ tuỳ chọn số bản ghi/trang — **hanx chốt 2026-09-23: chỉ 10 / 20 / 50**.
 *
 * ⚠️ LỆCH `Rule/frontend-angular.md` §11.6 ("**Bắt buộc** ... tuỳ chọn 5 / 10 / 20 / 50 / 100"),
 * lệch có chủ ý. Cùng đợt với `AP_DOMAIN_PAGE_SIZE_OPTIONS` — xem giải thích đầy đủ ở
 * `category/ap-domain/constants/ap-domain.const.ts`.
 */
export const GOODS_ATTRIBUTE_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];
export const GOODS_ATTRIBUTE_DEFAULT_PAGE_SIZE = 10;

export const GOODS_ATTRIBUTE_DEFAULT_SORT = {
  sortField: 'createdAt',
  sortDirection: 'DESC',
};

export const GOODS_ATTRIBUTE_REQUEST_ID = {
  SEARCH: 'GOODS_ATTRIBUTE_SEARCH',
  CREATE: 'GOODS_ATTRIBUTE_CREATE',
  UPDATE: 'GOODS_ATTRIBUTE_UPDATE',
  DELETE: 'GOODS_ATTRIBUTE_DELETE',
  IMPORT: 'GOODS_ATTRIBUTE_IMPORT',
  EXPORT: 'GOODS_ATTRIBUTE_EXPORT',
  TEMPLATE: 'GOODS_ATTRIBUTE_TEMPLATE',
  UPLOAD: 'GOODS_ATTRIBUTE_UPLOAD',
  DOWNLOAD: 'GOODS_ATTRIBUTE_DOWNLOAD',
  GOODS_OPTIONS: 'GOODS_ATTRIBUTE_GOODS_OPTIONS',
};

import { TranslateService } from '@ngx-translate/core';

export interface OptionItem<T = string | number> {
  label: string;
  value: T;
  /**
   * Nhãn riêng cho DROPDOWN (`optionLabel: 'displayLabel'`) — dạng `mã - tên`.
   * Tách khỏi `label` vì `label` còn được cột lưới dùng lại qua
   * `GoodsAttributeFacade.getGoodsCategoryLabel()`, mà cột lưới CHỈ hiện tên.
   * Luôn được điền (fallback về `label`) — bỏ trống là dropdown render ô rỗng.
   */
  displayLabel?: string;
  /** Tên gốc từ API (chưa qua i18n) — dùng cho so khớp nghiệp vụ, KHÔNG dùng để hiển thị. */
  rawName?: string;
}

/**
 * Ghép nhãn dropdown loại hàng hóa áp dụng theo cấu trúc `mã - tên`.
 * Thiếu một trong hai thì trả về vế còn lại, không để lòi dấu gạch cụt.
 */
export function buildGoodsCategoryDisplayLabel(code?: string | null, name?: string | null): string {
  const rawCode = (code || '').trim();
  const rawName = (name || '').trim();
  return rawCode && rawName ? `${rawCode} - ${rawName}` : rawName || rawCode;
}

/** Bảo đảm mọi option đều có `displayLabel` (nhánh fallback/i18n không tự có). */
export function ensureDisplayLabel<T>(options: OptionItem<T>[]): OptionItem<T>[] {
  return options.map((o) => (o.displayLabel ? o : { ...o, displayLabel: o.label }));
}

export const DATA_TYPE_OPTIONS: OptionItem[] = [
  { value: 'NUMBER', label: 'Số' },
  { value: 'TEXT', label: 'Chuỗi' },
  { value: 'DATE', label: 'Ngày' },
  { value: 'BOOL', label: 'Có/Không' },
  { value: 'DROPDOWN', label: 'Danh sách (chọn 1)' },
  { value: 'MULTISELECT', label: 'Danh sách (chọn nhiều)' },
  { value: 'CHECKLIST', label: 'Checklistbox' },
];

export function getDataTypeOptions(translate?: TranslateService): OptionItem[] {
  if (!translate) {
    return DATA_TYPE_OPTIONS;
  }
  return [
    { value: 'NUMBER', label: translate.instant('goodsAttribute.dataTypeOptions.so') || 'Số' },
    { value: 'TEXT', label: translate.instant('goodsAttribute.dataTypeOptions.chu') || 'Chuỗi' },
    { value: 'DATE', label: translate.instant('goodsAttribute.dataTypeOptions.ngay') || 'Ngày' },
    { value: 'BOOL', label: translate.instant('goodsAttribute.dataTypeOptions.bool') || 'Có/Không' },
    { value: 'DROPDOWN', label: translate.instant('goodsAttribute.dataTypeOptions.dropdown') || 'Danh sách (chọn 1)' },
    {
      value: 'MULTISELECT',
      label: translate.instant('goodsAttribute.dataTypeOptions.multiselect') || 'Danh sách (chọn nhiều)',
    },
    { value: 'CHECKLIST', label: translate.instant('goodsAttribute.dataTypeOptions.checklist') || 'Checklistbox' },
  ];
}

export const VALUELIST_DATA_TYPES = ['DROPDOWN', 'MULTISELECT', 'CHECKLIST', 'Dropdown', 'Multiselect', 'Checklist'];

/**
 * Chuẩn hoá trường MÃ: gộp khoảng trắng giữa, upper-case, chỉ nhận [A-Z0-9_-] (Rule §11.4).
 */
export const normalizeCode = (value?: string | null): string => (value ?? '').trim().toUpperCase();

export function normalizeDataType(val?: string | null): string {
  if (!val) {
    return 'TEXT';
  }
  const u = val.trim().toUpperCase();
  if (u === 'SO' || u === 'SỐ' || u === 'NUMBER') {
    return 'NUMBER';
  }
  if (u === 'CHU' || u === 'CHUỖI' || u === 'TEXT' || u === 'STRING') {
    return 'TEXT';
  }
  if (u === 'NGAY' || u === 'NGÀY' || u === 'DATE') {
    return 'DATE';
  }
  if (u === 'BOOL' || u === 'BOOLEAN' || u === 'CÓ/KHÔNG' || u === 'CO/KHONG') {
    return 'BOOL';
  }
  if (u.includes('DROPDOWN') || u.includes('CHỌN 1')) {
    return 'DROPDOWN';
  }
  if (u.includes('MULTISELECT') || u.includes('CHỌN NHIỀU')) {
    return 'MULTISELECT';
  }
  if (u.includes('CHECKLIST')) {
    return 'CHECKLIST';
  }
  return u;
}

export function isValuelistDataType(type?: string | null): boolean {
  if (!type) {
    return false;
  }
  const norm = normalizeDataType(type);
  return norm === 'DROPDOWN' || norm === 'MULTISELECT' || norm === 'CHECKLIST';
}

// Danh sách cứng dùng khi API lỗi/rỗng. Không có mã loại hàng hóa nên `displayLabel`
// do `ensureDisplayLabel()` điền bằng chính `label` — tránh dropdown render dòng trắng.
export const GOODS_CATEGORY_OPTIONS: OptionItem<number | null>[] = ensureDisplayLabel([
  { value: 0, label: 'Tất cả' },
  { value: 1, label: 'Lương thực' },
  { value: 2, label: 'Vật tư, thiết bị cứu hộ, cứu nạn' },
  { value: 3, label: 'Vật tư thông dụng động viên công nghiệp' },
  { value: 4, label: 'Muối trắng' },
]);

export function getGoodsCategoryOptions(translate?: TranslateService): OptionItem<number | null>[] {
  if (!translate) {
    return GOODS_CATEGORY_OPTIONS;
  }
  return ensureDisplayLabel([
    { value: 0, label: translate.instant('goodsAttribute.goodsCategoryOptions.all') || 'Tất cả' },
    { value: 1, label: translate.instant('goodsAttribute.goodsCategoryOptions.luongThuc') || 'Lương thực' },
    {
      value: 2,
      label: translate.instant('goodsAttribute.goodsCategoryOptions.vatTuCHCN') || 'Vật tư, thiết bị cứu hộ, cứu nạn',
    },
    {
      value: 3,
      label:
        translate.instant('goodsAttribute.goodsCategoryOptions.vatTuDVCN') || 'Vật tư thông dụng động viên công nghiệp',
    },
    { value: 4, label: translate.instant('goodsAttribute.goodsCategoryOptions.muoi') || 'Muối trắng' },
  ]);
}

/** Một dòng Danh mục hàng DTQG (mọi cấp) do `goods/search` trả về: cấp 2 = Tên hàng (`parentId` null), cấp 3 = Quy cách/chủng loại. */
export interface GoodsRow {
  id?: number;
  name?: string;
  parentId?: number | null;
}

function toGoodsOptions(rows: GoodsRow[]): OptionItem<number>[] {
  return rows
    .filter((g) => g.id != null && !!g.name?.trim())
    .map((g) => ({ value: g.id as number, label: (g.name as string).trim() }));
}

/** Tên hàng = các dòng KHÔNG có `parentId` (cấp 2), đứng sau lựa chọn **Tất cả** (value `0` → gửi `null`). */
export function buildGoodsNameOptions(rows: GoodsRow[], allLabel: string): OptionItem<number>[] {
  return [{ value: 0, label: allLabel }, ...toGoodsOptions(rows.filter((g) => g.parentId == null))];
}

/**
 * Quy cách/chủng loại = các dòng có `parentId` = Tên hàng đã chọn (cấp 3), đứng sau **Tất cả**.
 * Chưa chọn Tên hàng (hoặc "Tất cả") ⇒ chỉ còn **Tất cả** — backend chặn `spec.parentId != goodsId`.
 */
export function buildSpecOptions(
  rows: GoodsRow[],
  goodsId: number | null | undefined,
  allLabel: string,
): OptionItem<number>[] {
  const parent = Number(goodsId) || 0;
  const children = parent > 0 ? rows.filter((g) => g.parentId != null && Number(g.parentId) === parent) : [];
  return [{ value: 0, label: allLabel }, ...toGoodsOptions(children)];
}

/** Bỏ dấu tiếng Việt + hạ chữ thường (đ/Đ không tách được bằng NFD nên đổi riêng). */
export function normalizeVietnamese(text?: string | null): string {
  return (text ?? '')
    .toLowerCase()
    .normalize('NFD')
    .replaceAll(/[\u0300-\u036f]/g, '')
    .replaceAll('đ', 'd')
    .trim();
}

/**
 * Ô Quy cách/chủng loại CHỈ hiện khi Loại hàng hóa áp dụng là "Vật tư, thiết bị cứu hộ, cứu nạn"
 * hoặc "Vật tư thông dụng động viên công nghiệp" (danh-muc-thuoc-tinh-hh.md:51).
 *
 * ASSUMPTION: nhận diện theo TÊN loại hàng — bỏ dấu, chữ thường, bắt đầu bằng "vat tu". Không có
 * mã loại hàng nào ổn định để dựa vào vì mã loại hàng nay do server tự sinh (01, 02…). Hệ quả: đổi
 * tên hai loại này (hoặc thêm loại mới tên bắt đầu "Vật tư …") là phải rà lại hàm này.
 */
export function isSpecApplicableCategory(categoryName?: string | null): boolean {
  return normalizeVietnamese(categoryName).startsWith('vat tu');
}
