export const GOODS_COMPONENT_REQUEST_ID = {
  TREE: 'GOODS_COMPONENT_TREE',
  SEARCH: 'GOODS_COMPONENT_SEARCH',
  CREATE: 'GOODS_COMPONENT_CREATE',
  UPDATE: 'GOODS_COMPONENT_UPDATE',
  DELETE: 'GOODS_COMPONENT_DELETE',
  IMPORT_TEMPLATE: 'GOODS_COMPONENT_IMPORT_TEMPLATE',
  IMPORT: 'GOODS_COMPONENT_IMPORT',
} as const;

/** Loại bản ghi — khớp `GOODS_COMPONENT.COMPONENT_TYPE` ở backend. Nhãn lấy từ i18n `goodsComponent.type.<TYPE>`. */
export type GoodsComponentType = 'ACCESSORY' | 'PART';

/** Thứ tự tab: Phụ kiện trước, Bộ phận sau. */
export const GOODS_COMPONENT_TYPES: ReadonlyArray<GoodsComponentType> = ['ACCESSORY', 'PART'];

/** Tên file mẫu tải về theo loại (backend cũng đặt cùng tên). */
export const GOODS_COMPONENT_TEMPLATE_FILE: Record<GoodsComponentType, string> = {
  ACCESSORY: 'Mau-nhap-phu-kien.xlsx',
  PART: 'Mau-nhap-bo-phan.xlsx',
};

export const GOODS_COMPONENT_STATUS = {
  ACTIVE: 1,
  INACTIVE: 0,
} as const;

/**
 * Giá trị của option "Tất cả" ở ô Trạng thái. Không dùng `null`: ô chọn coi `null` là chưa chọn nên
 * vẽ chữ kiểu placeholder (xám nhạt), khác hai lựa chọn còn lại. Khi tìm kiếm đổi lại thành "không lọc".
 */
export const GOODS_COMPONENT_STATUS_ALL = -1;

export const GOODS_COMPONENT_DEFAULT_PAGE_SIZE = 10;

export const GOODS_COMPONENT_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

export const GOODS_COMPONENT_MAX_LENGTH = {
  code: 50,
  name: 200,
  search: 100,
} as const;
