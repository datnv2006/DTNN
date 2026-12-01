import type { DocumentManagementSource, NhapXuat, TrangThaiThucHien } from '../constants/document-management.const';

/**
 * Một dòng của danh sách văn bản (quyết định/công văn nhập `QDNH` + quyết định xuất `QDXH`). Ngày dạng `yyyy-MM-dd`
 * (chuẩn API, xem `utils/format-date.ts`). `loaiHang` / `hinhThuc` là MÃ danh mục — dùng `facade.labelOf*` để hiện tên.
 * Lập / sửa / xem chi tiết là form chứng từ động nên không có DTO ghi ở đây.
 */
export interface DocumentManagement {
  /** `DOC_HEADER_ID` — cũng là id mở form động. */
  id: number;
  docTypeCode: string;
  nhapXuat: NhapXuat;
  /** `GOODS_CATEGORY.CATEGORY_CODE`; trống ở bản ghi tạo trước khi hệ thống lưu loại hàng. */
  loaiHang?: string | null;
  hinhThuc?: string | null;
  /** Loại văn bản (Loại quyết định của `QDNH`); `QDXH` không có. */
  loaiQd?: string | null;
  documentNo?: string | null;
  capThucHien?: string | null;
  ngayBanHanh?: string | null;
  donViBanHanh?: string | null;
  trichYeu?: string | null;
  soVbCanCu?: string | null;
  capVbCanCu?: string | null;
  ngayVbCanCu?: string | null;
  /** Mã trạng thái duyệt: 5 mã cố định hoặc mã Hết hiệu lực khai ở `AP_DOMAIN APPROVE_STATUS`. */
  trangThai: string;
  trangThaiThucHien: TrangThaiThucHien;
  /** Lý do từ chối/hủy. */
  lyDo?: string | null;
  source: DocumentManagementSource;
  ngayDuyet?: string | null;
}

export interface DocumentManagementSearchCriteria {
  /** Tìm nhanh theo Số văn bản hoặc Trích yếu. */
  keyword?: string;
  nhapXuat?: NhapXuat | null;
  loaiHang?: string | null;
  hinhThuc?: string | null;
  documentNo?: string;
  /** `yyyy-MM-dd`. */
  ngayTu?: string | null;
  ngayDen?: string | null;
  donViBanHanh?: string | null;
  trangThai?: string | null;
}

export interface DocumentManagementPage {
  content: DocumentManagement[];
  totalElements: number;
}

export type DocumentManagementDetailMode = 'add' | 'edit' | 'view';
