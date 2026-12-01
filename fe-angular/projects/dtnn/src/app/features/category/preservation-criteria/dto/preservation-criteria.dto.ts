export interface PreservationCriteriaValue {
  id?: number;
  maGiaTri: string;
  giaTri: string;
  sortOrder?: number;
}

export interface PreservationCriteria {
  id: number;
  maChiTieu: string;
  tenChiTieu: string;
  loaiHang?: string;
  tenHang?: string;
  goodsCategoryId?: number;
  goodsId?: number;
  /** Mã Loại chỉ tiêu (AP_DOMAIN INDICATOR_TYPE) và tên hiển thị. */
  loaiChiTieu?: string;
  tenLoaiChiTieu?: string;
  /** Mã Loại kiểm tra (AP_DOMAIN STORAGE_CHECK) và tên hiển thị. */
  loaiKiemTra?: string;
  tenLoaiKiemTra?: string;
  /** "Số/Ký hiệu — Tên văn bản" — TỰ ĐIỀN theo hàng, backend gán. */
  qcvnTcvn?: string;
  regulationTypeId?: number;
  kieuDuLieu: string;
  giaTri?: PreservationCriteriaValue[];
  donViDo?: string;
  ngayCapNhat?: string; // listOnly, audit — DD/MM/YYYY HH:mm:ss, chỉ hiện cột danh sách
  nguoiCapNhat?: string; // listOnly, audit — chỉ hiện cột danh sách
  trangThaiHl: number; // 1 = Hiệu lực, 0 = Hết hiệu lực
  moTa?: string;
  batBuoc?: boolean;
  chiTieuHeThong?: boolean;
}

export interface PreservationCriteriaPageResponse {
  content: PreservationCriteria[];
  totalElements: number;
  totalPages: number;
  pageSize: number;
}

export interface PreservationCriteriaRequest {
  id?: number;
  maChiTieu: string;
  tenChiTieu: string;
  loaiHang?: string;
  tenHang?: string;
  goodsCategoryId?: number;
  goodsId?: number;
  loaiChiTieu?: string;
  loaiKiemTra?: string;
  kieuDuLieu: string;
  giaTri?: PreservationCriteriaValue[];
  donViDo?: string;
  trangThaiHl: number;
  moTa?: string;
  batBuoc?: boolean;
  chiTieuHeThong?: boolean;
}

// Tìm nhanh + lọc nâng cao
export interface PreservationCriteriaSearchCriteria {
  keyword?: string | null; // lọc theo maChiTieu + tenChiTieu
  loaiHang?: string | null;
  tenHang?: string | null;
  loaiChiTieu?: string | null;
  loaiKiemTra?: string | null;
  kieuDuLieu?: string | null;
  trangThaiHl?: number | null;
}

export interface PreservationCriteriaSearchParams extends PreservationCriteriaSearchCriteria {
  page: number;
  pageSize: number;
  sortField?: string;
  sortDirection?: string;
}

/** Một Loại hàng và các Tên hàng trực tiếp của nó — dữ liệu cây Loại hàng → Tên hàng bên trái danh sách. */
export interface PreservationCriteriaTreeNode {
  name: string;
  goods: string[];
}

/** Node đang chọn ở cây (cũng là Loại hàng / Tên hàng của bộ lọc nâng cao). `tenHang` null = chọn nguyên Loại hàng. */
export interface PreservationCriteriaTreePick {
  loaiHang: string | null;
  tenHang: string | null;
}

export type PreservationCriteriaDialogMode = 'add' | 'edit';

export interface PreservationCriteriaFormDialogData {
  mode: PreservationCriteriaDialogMode;
  editData?: PreservationCriteria;
}

export interface PreservationCriteriaDialogResult {
  record?: PreservationCriteria;
  savedMode?: PreservationCriteriaDialogMode;
}

// ---------------------------------------------------------------------------
// Wire contract với Backend (category-service) — field tiếng Anh, khớp
// PreservationCriteriaDto/PreservationCriteriaValueDto phía Java. Service sẽ
// alias 2 chiều sang các interface tiếng Việt ở trên (giống cách
// goods-attribute.service.ts đang làm với GoodsAttribute).
// ---------------------------------------------------------------------------

export interface PreservationCriteriaApiValue {
  id?: number;
  criteriaId?: number;
  valueCode: string;
  valueLabel: string;
  sortOrder?: number;
  status?: number;
}

export interface PreservationCriteriaApiItem {
  id: number;
  criteriaCode: string;
  criteriaName: string;
  goodsCategoryId?: number;
  goodsId?: number;
  goodsClassName?: string;
  goodsName?: string;
  checkType?: string;
  checkTypeName?: string;
  indicatorType?: string;
  indicatorTypeName?: string;
  regulationTypeId?: number;
  regulationName?: string;
  dataType: string;
  measureUnit?: string;
  description?: string;
  isRequired?: number;
  isSystem?: number;
  status: number;
  values?: PreservationCriteriaApiValue[];
  createdAt?: string;
  createdBy?: string;
  updatedAt?: string;
  updatedBy?: string;
}

export interface PreservationCriteriaApiPageResponse {
  content: PreservationCriteriaApiItem[];
  totalElements: number;
  totalPages: number;
  pageSize: number;
}

export interface PreservationCriteriaApiRequest {
  id?: number;
  criteriaCode: string;
  criteriaName: string;
  goodsCategoryId?: number;
  goodsId?: number;
  goodsClassName?: string;
  goodsName?: string;
  checkType?: string;
  indicatorType?: string;
  dataType: string;
  measureUnit?: string;
  description?: string;
  isRequired?: number;
  isSystem?: number;
  status: number;
  values?: { valueCode: string; valueLabel: string; sortOrder?: number }[];
}
