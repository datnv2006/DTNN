export interface GoodsAttributeValue {
  id?: number;
  attributeId?: number;
  valueCode: string;
  valueLabel: string;
  sortOrder?: number;
  status?: number;
}

export interface GoodsAttributeAttachment {
  fileId?: number;
  documentId?: number;
  name: string;
  size?: number;
  url?: string;
  key?: string;
  contentType?: string;
  /** Cột "Nội dung" của bảng File đính kèm — BE lưu DOCUMENT.DESCRIPTION. */
  content?: string;
  file?: File;
}

export interface GoodsAttribute {
  id?: number;
  attributeCode: string;
  attributeName: string;
  dataType: string;
  measureUnit?: string;
  goodsCategoryId?: number | null;
  goodsCategoryCode?: string;
  goodsCategoryName?: string;
  /** Tên hàng áp dụng (`GOODS_ID`), cascade theo loại hàng; `null` = Tất cả. `goodsName` chỉ để hiển thị. */
  goodsId?: number | null;
  goodsName?: string;
  /** Quy cách/chủng loại (hàng cấp 3, `parentId` = `goodsId`); `null` = Tất cả. `specGoodsName` chỉ để hiển thị. */
  specGoodsId?: number | null;
  specGoodsName?: string;
  description?: string;
  isRequired?: number | boolean;
  isSystem?: number | boolean;
  status?: number;
  fileDinhKem?: GoodsAttributeAttachment[];
  values?: GoodsAttributeValue[];
  createdAt?: string;
  createdBy?: string;
  updatedAt?: string;
  updatedBy?: string;

  // Aliases for backward compatibility
  maThuocTinh?: string;
  tenThuocTinh?: string;
  kieuDuLieu?: string;
  donViDo?: string;
  loaiHangApDung?: string;
  trangThaiHl?: number | string;
  moTa?: string;
  batBuoc?: boolean;
  thuocTinhHeThong?: boolean;
  giaTri?: GoodsAttributeValue[];
}

export interface GoodsAttributeSearchCriteria {
  quickSearch?: string;
  attributeCode?: string;
  attributeName?: string;
  dataType?: string;
  goodsCategoryId?: number | null;
  // Aliases
  maThuocTinh?: string;
  tenThuocTinh?: string;
  kieuDuLieu?: string;
  loaiHangApDung?: string;
}

export interface GoodsAttributeSearchParams extends GoodsAttributeSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

export interface GoodsAttributePageResponse {
  content: GoodsAttribute[];
  totalElements: number;
  totalPages?: number;
  size?: number;
  number?: number;
}

export type GoodsAttributeDialogMode = 'add' | 'edit' | 'view' | 'copy';

export interface GoodsAttributeFormDialogData {
  mode: GoodsAttributeDialogMode;
  editData?: GoodsAttribute;
}
