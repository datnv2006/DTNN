/**
 * Hằng số màn **Quản lý văn bản** (`/document-management`).
 *
 * Đặc tả: `business/docs/nhap-hang/quan-ly-van-ban.md`. Màn gồm danh sách (đọc `QDNH` + `QDXH`) và trang Thêm mới / Sửa / Xem
 * gồm 3 ô cố định + form chứng từ động — mọi luật nhập liệu (trường, bắt buộc, phụ thuộc Hình thức…) nằm ở cấu hình chứng từ
 * trên server, không lặp lại ở đây.
 */

export type NhapXuat = 'nhap' | 'xuat';

export const NHAP_XUAT = { NHAP: 'nhap', XUAT: 'xuat' } as const;

/**
 * Form động theo chiều (lead chốt): Nhập → cấu hình `QDNH` (Quyết định/công văn nhập hàng), Xuất → `QDXH` (Quyết định xuất
 * hàng). Đổi Nhập/Xuất là đổi loại chứng từ được gen, không phải ẩn/hiện trường.
 */
export const DOC_TYPE_CODE_BY_NHAP_XUAT: Record<NhapXuat, string> = { nhap: 'QDNH', xuat: 'QDXH' };

/**
 * Mục menu theo chiều. Server tra quy trình duyệt theo `menu × loại hàng × hình thức` (`MENU_ITEM_PROCESS`) lúc tạo chứng từ,
 * nên 3 ô trên đầu form cộng mã menu này chính là ngữ cảnh mà vùng chip của màn quy trình vẫn cấp.
 */
export const MENU_CODE_BY_NHAP_XUAT: Record<NhapXuat, string> = { nhap: 'NHAP_HANG_QT', xuat: 'XUAT_HANG_QT' };

/** Khoá DOC_ATTR lưu mã loại hàng của chứng từ (xem `AppConstants.GOODS_CATEGORY_ATTR_KEY` ở backend). */
export const GOODS_CATEGORY_ATTR_KEY = 'GOODS_CATEGORY_CODE';

/** Trạng thái phê duyệt — do hệ thống QLVB trả về (trừ Dự thảo + Chờ duyệt do hệ này đặt). */
export const DOCUMENT_MANAGEMENT_STATUS = {
  DU_THAO: 'DuThao',
  CHO_DUYET: 'ChoDuyet',
  DA_DUYET: 'DaDuyet',
  TU_CHOI: 'TuChoi',
  DA_HUY: 'DaHuy',
} as const;
export type TrangThaiPheDuyet = (typeof DOCUMENT_MANAGEMENT_STATUS)[keyof typeof DOCUMENT_MANAGEMENT_STATUS];

/** Trạng thái thực hiện — do tiến độ nhập hàng cập nhật, KHÔNG nhập tay. */
export const DOCUMENT_MANAGEMENT_EXEC_STATUS = {
  CHUA: 'ChuaThucHien',
  DANG: 'DangThucHien',
  HOAN_THANH: 'HoanThanh',
} as const;
export type TrangThaiThucHien = (typeof DOCUMENT_MANAGEMENT_EXEC_STATUS)[keyof typeof DOCUMENT_MANAGEMENT_EXEC_STATUS];

/** Loại badge của `cmmStatusBadge`. */
export type DocumentManagementBadge = 'active' | 'disabled' | 'danger' | 'blue';

/**
 * Danh mục trạng thái duyệt (`AP_DOMAIN TYPE=APPROVE_STATUS`, cùng nguồn với BE `DocApprovalStatusCatalog`). Ngoài 5 mã ở
 * trên còn có mã mang vai trò *Hết hiệu lực* (văn bản đã bị văn bản khác thay thế) — mã do danh mục khai, không khai cứng ở đây.
 */
export const APPROVAL_STATUS_DOMAIN_TYPE = 'APPROVE_STATUS';

export const DOCUMENT_MANAGEMENT_STATUS_META: Record<
  TrangThaiPheDuyet,
  { labelKey: string; badge: DocumentManagementBadge }
> = {
  DuThao: { labelKey: 'documentManagement.status.duThao', badge: 'disabled' },
  ChoDuyet: { labelKey: 'documentManagement.status.choDuyet', badge: 'blue' },
  DaDuyet: { labelKey: 'documentManagement.status.daDuyet', badge: 'active' },
  TuChoi: { labelKey: 'documentManagement.status.tuChoi', badge: 'danger' },
  DaHuy: { labelKey: 'documentManagement.status.daHuy', badge: 'disabled' },
};

export const DOCUMENT_MANAGEMENT_EXEC_STATUS_META: Record<
  TrangThaiThucHien,
  { labelKey: string; badge: DocumentManagementBadge }
> = {
  ChuaThucHien: { labelKey: 'documentManagement.execStatus.chua', badge: 'disabled' },
  DangThucHien: { labelKey: 'documentManagement.execStatus.dang', badge: 'blue' },
  HoanThanh: { labelKey: 'documentManagement.execStatus.hoanThanh', badge: 'active' },
};

export const DOCUMENT_MANAGEMENT_SOURCE = { KE_HOACH: 'ke-hoach', SOAN_THAO: 'soan-thao' } as const;
export type DocumentManagementSource = (typeof DOCUMENT_MANAGEMENT_SOURCE)[keyof typeof DOCUMENT_MANAGEMENT_SOURCE];

export interface DocumentManagementOption {
  label: string;
  value: string;
}

// ─── Phân trang / giới hạn ───────────────────────────────────────────────────────────────────

export const DOCUMENT_MANAGEMENT_DEFAULT_PAGE_SIZE = 10;

export const DOCUMENT_MANAGEMENT_PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];

export const DOCUMENT_MANAGEMENT_MAX_LENGTH = {
  search: 500,
  documentNo: 100,
} as const;
