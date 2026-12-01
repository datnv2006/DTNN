import type { StatusType } from '@cdtnn-core/ui';
import type { QualityApprovalStatus, QualityOption } from '../dto/quality-common.dto';

/** Trạng thái hiệu lực của bản ghi danh mục (cột `STATUS`, 1/0). */
export const QUALITY_STATUS = { ACTIVE: 1, INACTIVE: 0 } as const;

export const QUALITY_STATUS_OPTIONS: QualityOption<number>[] = [
  { value: QUALITY_STATUS.ACTIVE, label: 'Hiệu lực' },
  { value: QUALITY_STATUS.INACTIVE, label: 'Hết hiệu lực' },
];

export const QUALITY_DEFAULT_PAGE_SIZE = 10;

export const QUALITY_PAGE_SIZE_OPTIONS: QualityOption<number>[] = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
  { value: 100, label: '100' },
];

/**
 * Sắp xếp mặc định — bản ghi mới nhất lên đầu.
 *
 * KHÔNG khai sort phá hòa ở FE: khóa chính mỗi bảng một tên (`criteriaSetId`, `bookId`,
 * `docHeaderId`, `documentId`…), gửi `id` lên thì Spring Data ném
 * `No property 'id' found for type ...`. Backend tự nối khóa chính của chính nó.
 */
export const QUALITY_DEFAULT_SORT = { sortField: 'createdAt', sortDirection: 'DESC' } as const;

/**
 * Nhóm bộ chỉ tiêu (`QUALITY_CRITERIA_SET.CRITERIA_GROUP`) — chỉ 2 giá trị, chốt 2026-09-12.
 *
 * Đây là thứ DUY NHẤT tách hai màn dùng chung bảng `QUALITY_CRITERIA_SET`: "Chỉ tiêu chất lượng"
 * (bộ chỉ tiêu của HÀNG) và "Chỉ tiêu kho" (bộ của KHO). Loại hàng cụ thể KHÔNG lặp ở cột này vì
 * đã có `GOODS_CATEGORY_ID`/`GOODS_ID`/`WAREHOUSE_TYPE_ID` riêng.
 *
 * ⚠️ Bộ mã cũ `LUONG_THUC | MUOI | VAT_TU` đã bị migrate về `HANG`
 * (`database/migrate-criteria-group-hang-260912.sql`) — gửi mã cũ lên thì bản ghi không hiện ở màn
 * nào, không có lỗi nào báo.
 */
export const QUALITY_CRITERIA_GROUP = {
  GOODS: 'HANG',
  WAREHOUSE: 'KHO',
} as const;

export type QualityCriteriaGroup = (typeof QUALITY_CRITERIA_GROUP)[keyof typeof QUALITY_CRITERIA_GROUP];

/**
 * Điều kiện áp dụng bộ chỉ tiêu (`APPLY_SCOPE`) — ô lọc "Điều kiện áp dụng" của prototype.
 */
export const QUALITY_APPLY_SCOPE_OPTIONS: QualityOption[] = [
  { value: 'NhapHang', label: 'Nhập hàng' },
  { value: 'XuatHang', label: 'Xuất hàng' },
];

export function getApplyScopeLabel(value?: string | null): string {
  return QUALITY_APPLY_SCOPE_OPTIONS.find((o) => o.value === value)?.label ?? (value ?? '');
}

/**
 * Trạng thái luồng duyệt hiển thị trên hàng tab của các màn chứng từ.
 *
 * 3 trạng thái Dự thảo/Chờ ký/Đã ký là đúng hàng tab prototype đang dùng
 * (`Quan-ly-kiem-tra-chat-luong/index.html:217-220`); 4 mã còn lại của `APPROVAL_STATUS` vẫn map
 * được nhãn để bảng không hiện mã trần khi dữ liệu đến từ luồng duyệt khác.
 */
export const QUALITY_APPROVAL_STATUS_LABELS: Record<QualityApprovalStatus, string> = {
  DuThao: 'Dự thảo',
  ChoKy: 'Chờ ký',
  DaKy: 'Đã ký',
  ChoDuyet: 'Chờ duyệt',
  DaDuyet: 'Đã duyệt',
  TuChoi: 'Từ chối',
  DaHuy: 'Đã hủy',
};

/** Hàng tab trạng thái dùng chung cho các màn chứng từ (`null` = Tất cả). */
export const QUALITY_STATUS_TABS: QualityOption<QualityApprovalStatus | null>[] = [
  { value: null, label: 'Tất cả' },
  { value: 'DuThao', label: 'Dự thảo' },
  { value: 'ChoKy', label: 'Chờ ký' },
  { value: 'DaKy', label: 'Đã ký' },
];

export function getApprovalStatusLabel(value?: string | null): string {
  if (!value) {
    return '';
  }
  return QUALITY_APPROVAL_STATUS_LABELS[value as QualityApprovalStatus] ?? value;
}

/**
 * Màu badge theo trạng thái — bảng màu chép y nguyên từ `APPROVAL_STATUS_BADGE` của phân hệ nhập
 * hàng để 3 phân hệ nhìn giống nhau. `features/import-goods` đã xoá 22/09 nên bảng này TỰ GIỮ,
 * không còn nguồn đối chiếu: sửa màu ở đây là sửa luôn chuẩn chung, không ai báo lệch.
 * `ChoKy` là trạng thái riêng của chứng từ chất lượng, xếp cùng màu chờ xử lý với `ChoDuyet`.
 */
export const QUALITY_APPROVAL_STATUS_BADGE: Readonly<Record<QualityApprovalStatus, StatusType>> = {
  DuThao: 'disabled',
  ChoKy: 'blue',
  ChoDuyet: 'blue',
  DaKy: 'active',
  DaDuyet: 'active',
  TuChoi: 'danger',
  DaHuy: 'danger',
};

export function approvalBadgeStatus(value?: string | null): StatusType {
  return QUALITY_APPROVAL_STATUS_BADGE[value as QualityApprovalStatus] ?? 'disabled';
}
