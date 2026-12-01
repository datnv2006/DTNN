import type { GoodsComponentType } from '../constants/goods-component.const';

export interface GoodsComponent {
  id: number;
  componentType: GoodsComponentType;
  goodsId: number;
  /** Chỉ đọc — backend điền kèm. */
  goodsCode?: string;
  goodsName?: string;
  code: string;
  name: string;
  /** 1 = Hiệu lực, 0 = Hết hiệu lực. */
  status: number;
  createdBy?: string;
  createdAt?: string;
  updatedBy?: string;
  updatedAt?: string;
}

/** Nút cây hàng hóa vật tư: loại hàng nhóm VT (CATEGORY) hoặc hàng hóa (GOODS). */
export interface GoodsComponentTreeNode {
  id: number;
  nodeType: 'CATEGORY' | 'GOODS';
  code: string;
  name: string;
  /** Số bản ghi của tab hiện tại thuộc nút (tính cả nút con). 0 = không hiện số. */
  count: number;
  children: GoodsComponentTreeNode[];
}

/** Nút đang chọn trên cây. */
export interface GoodsComponentSelection {
  nodeType: 'CATEGORY' | 'GOODS';
  id: number;
  code: string;
  name: string;
}

export interface GoodsComponentAdvancedFilter {
  status?: number | null;
  updatedFrom?: Date | null;
  updatedTo?: Date | null;
}

export interface GoodsComponentSearchCriteria extends GoodsComponentAdvancedFilter {
  keyword?: string | null;
}

export interface GoodsComponentSearchParams extends GoodsComponentSearchCriteria {
  componentType: GoodsComponentType;
  goodsId?: number | null;
  goodsCategoryId?: number | null;
  page: number;
  pageSize: number;
}

export interface GoodsComponentPageResponse {
  content: GoodsComponent[];
  totalElements: number;
  totalPages?: number;
}

/** Thêm mới / cập nhật: chỉ `name` được sửa khi cập nhật (mã, loại, hàng hóa bị khóa). */
export interface GoodsComponentRequest {
  id?: number;
  componentType: GoodsComponentType;
  goodsId: number;
  code: string;
  name: string;
}

export interface GoodsComponentImportResult {
  totalRows: number;
  successRows: number;
  errorRows: number;
  errors: string[];
}

export type GoodsComponentDialogMode = 'add' | 'edit' | 'view';

export interface GoodsComponentFormDialogData {
  mode: GoodsComponentDialogMode;
  componentType: GoodsComponentType;
  /** Nút cây đang chọn — dùng khi thêm mới. */
  selection?: GoodsComponentSelection | null;
  editData?: GoodsComponent;
}

export interface GoodsComponentFormDialogResult {
  savedMode: 'add' | 'edit';
}

export interface GoodsComponentImportDialogData {
  componentType: GoodsComponentType;
}
