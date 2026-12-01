import type { QualityOption } from '../../shared/dto/quality-common.dto';
import type { PreservationContractOption } from '../dto/preservation-book.dto';

export const PRESERVATION_BOOK_REQUEST_ID = {
  SEARCH: 'QUALITY_PRESERVATION_BOOK_SEARCH',
  BY_ID: 'QUALITY_PRESERVATION_BOOK_BY_ID',
  CREATE: 'QUALITY_PRESERVATION_BOOK_CREATE',
  UPDATE: 'QUALITY_PRESERVATION_BOOK_UPDATE',
  DELETE: 'QUALITY_PRESERVATION_BOOK_DELETE',
  LOGS: 'QUALITY_PRESERVATION_BOOK_LOGS',
  ADD_LOG: 'QUALITY_PRESERVATION_BOOK_ADD_LOG',
  CRITERIA: 'QUALITY_PRESERVATION_BOOK_CRITERIA',
  CLOSE: 'QUALITY_PRESERVATION_BOOK_CLOSE',
  REOPEN: 'QUALITY_PRESERVATION_BOOK_REOPEN',
  SUBMIT: 'QUALITY_PRESERVATION_BOOK_SUBMIT',
  APPROVE: 'QUALITY_PRESERVATION_BOOK_APPROVE',
  REJECT: 'QUALITY_PRESERVATION_BOOK_REJECT',
  STOCK_INFO: 'QUALITY_PRESERVATION_BOOK_STOCK_INFO',
  EXPORT: 'QUALITY_PRESERVATION_BOOK_EXPORT',
  CONTRACTS: 'QUALITY_PRESERVATION_BOOK_CONTRACTS',
  CANCEL_LOG: 'QUALITY_PRESERVATION_BOOK_CANCEL_LOG',
  SAVE_INCIDENT: 'QUALITY_PRESERVATION_BOOK_SAVE_INCIDENT',
  UPLOAD_INCIDENT_FILE: 'QUALITY_PRESERVATION_BOOK_UPLOAD_INCIDENT_FILE',
  CLUSTERS: 'QUALITY_PRESERVATION_BOOK_CLUSTERS',
  SIGN_LOG: 'QUALITY_PRESERVATION_BOOK_SIGN_LOG',
  RENDER: 'QUALITY_PRESERVATION_BOOK_RENDER',
  UPLOAD_DOCUMENT: 'QUALITY_PRESERVATION_BOOK_UPLOAD_DOCUMENT',
  SIGNER_PLAN: 'QUALITY_PRESERVATION_BOOK_SIGNER_PLAN',
  SAVE_SIGNERS: 'QUALITY_PRESERVATION_BOOK_SAVE_SIGNERS',
} as const;

/** Giới hạn độ dài — bám đúng DDL `PRESERVATION_BOOK` / `PRESERVATION_LOG`. */
export const PRESERVATION_BOOK_MAX_LENGTH = {
  bookNo: 50,
  keeper: 150,
  uom: 30,
  qualitySpec: 500,
  preservationMethod: 255,
  note: 1000,
  logContent: 500,
  logPerformer: 100,
  logPerformerPosition: 150,
  logNote: 1000,
  logMeasuredValue: 255,
  /** Ô lọc "Số lượng" (chữ, khớp chứa) — đủ cho số dài nhất kèm dấu ngăn nghìn / thập phân. */
  qtyFilter: 30,
  logFailReason: 1000,
  search: 500,
} as const;

/**
 * Ô lọc "Trạng thái" của màn này — 5 trạng thái của sổ theo md (dòng 17): Dự thảo / Chờ duyệt / Đã duyệt / Từ chối / Đã hủy.
 *
 * Đây là danh sách DỰ PHÒNG khi danh mục dùng chung `APPSTATUS` chưa khai hoặc lỗi mạng — nguồn chính là danh mục, xem
 * {@link toStatusOptions}.
 *
 * KHÔNG dùng `QUALITY_STATUS_TABS` dùng chung: hàng tab đó là Tất cả / Dự thảo / **Chờ ký** /
 * **Đã ký** — hai trạng thái sổ bảo quản không bao giờ có (luồng của sổ là Dự thảo → Chờ duyệt →
 * Đã duyệt / Từ chối, xem chú thích cột `PRESERVATION_BOOK.APPROVAL_STATUS`). Để nguyên hàng tab
 * cũ thì bấm "Chờ ký"/"Đã ký" luôn ra bảng rỗng mà người dùng không hiểu vì sao.
 */
export const PRESERVATION_BOOK_STATUS_OPTIONS: QualityOption<string>[] = [
  { value: 'DuThao', label: 'Dự thảo' },
  { value: 'ChoDuyet', label: 'Chờ duyệt' },
  { value: 'DaDuyet', label: 'Đã duyệt' },
  { value: 'TuChoi', label: 'Từ chối' },
  { value: 'DaHuy', label: 'Đã hủy' },
];

/** Danh mục dùng chung cấp nhãn cho ô lọc "Trạng thái" (md dòng 17: "Lấy từ danh mục dùng chung APPSTATUS"). */
export const PRESERVATION_BOOK_STATUS_DOMAIN = 'APPSTATUS';

/**
 * Mã `APPSTATUS` (mã số) ứng với từng trạng thái duyệt của sổ — cùng ánh xạ báo cáo hợp đồng gạo
 * (`APPROVAL_STATUS_DOMAIN_CODE`): danh mục dùng mã số 0..4, còn backend sổ trả mã chữ nên phải đổi qua bảng này.
 */
const STATUS_DOMAIN_CODE: Readonly<Record<string, string>> = {
  DuThao: '0',
  ChoDuyet: '1',
  TuChoi: '2',
  DaDuyet: '3',
  DaHuy: '4',
};

/**
 * Lựa chọn của ô lọc "Trạng thái" từ danh mục `APPSTATUS`: giá trị là mã trạng thái của SỔ (backend lọc theo mã đó),
 * nhãn lấy từ danh mục; thứ tự theo md. Danh mục rỗng/lỗi hoặc thiếu một mã thì mã đó dùng nhãn dự phòng — ô lọc luôn đủ
 * 5 trạng thái. Mã lạ trong danh mục (vd "Chờ ký") bị bỏ qua vì sổ không bao giờ có trạng thái đó.
 */
export function toStatusOptions(domainOptions: QualityOption<string>[]): QualityOption<string>[] {
  return PRESERVATION_BOOK_STATUS_OPTIONS.map((fallback) => {
    const row = domainOptions.find(
      (option) => option.value === STATUS_DOMAIN_CODE[fallback.value] || option.value === fallback.value,
    );
    const label = QLCL_STATUS_LABEL[fallback.value] ?? ((row?.label ?? '').trim() || fallback.label);
    return { value: fallback.value, label };
  });
}

/**
 * Nhãn QLCL khác nhãn danh mục: APPSTATUS mã 4 ghi "Hủy" (đúng md Báo cáo — `Mo_ta_chung_bao_cao.md`), còn md QLCL gọi là
 * "Đã hủy" (`0-Thiet-ke-tong-quan.md`, So-bao-quan.md dòng 17; tester 26/10). Không sửa tên trong danh mục vì màn Báo cáo dùng chung.
 */
const QLCL_STATUS_LABEL: Readonly<Record<string, string>> = { DaHuy: 'Đã hủy' };

/**
 * Nút nào bật theo trạng thái duyệt của sổ.
 *
 * **Từ chối = CHỈ ĐƯỢC XEM.** Đặc tả `So-bao-quan.md` cập nhật 2026-09-16 chốt rõ
 * "Sửa: Chỉ Dự thảo (Từ chối KHÔNG cho sửa)" và "Từ chối KHÔNG cho sửa/xóa" — BA áp quy tắc này
 * cho cả 10 biên bản QLCL trong đợt bàn giao 16/09. Bản đặc tả trước đó tự mâu thuẫn (mục danh
 * sách cho sửa, mục chi tiết không) và code từng chọn bản CHO SỬA; nay theo bản đã chốt, giống
 * màn Bảo hành VTTB. Sổ bị từ chối KHÔNG còn thao tác nào ngoài Xem: bảng nút của đặc tả ghi
 * "Từ chối chỉ được Xem (ẩn Gửi duyệt/Xóa/Nhân bản/Chỉnh sửa)", và hàng Nhân bản cũng chỉ liệt kê
 * Dự thảo / Chờ duyệt / Đã duyệt. Muốn lập lại thì phải Thêm mới một sổ khác.
 *
 * Backend chặn cùng bộ quy tắc (`requireDraft` trong `PreservationBookServiceImpl`): ẩn nút trên
 * UI không ngăn được request gọi thẳng endpoint.
 */
export const PRESERVATION_BOOK_PERMISSION = {
  canEdit: (status?: string | null): boolean => (status ?? 'DuThao') === 'DuThao',
  canSubmit: (status?: string | null): boolean => (status ?? 'DuThao') === 'DuThao',
  canApprove: (status?: string | null): boolean => status === 'ChoDuyet',
  /** Hiện Phê duyệt / Từ chối: Chờ duyệt VÀ người đăng nhập đang được giao bước ký (`canSign` từ backend). */
  canDecide: (status?: string | null, canSign?: boolean | null): boolean =>
    status === 'ChoDuyet' && canSign === true,
  canDelete: (status?: string | null): boolean => (status ?? 'DuThao') === 'DuThao',
} as const;

/**
 * 4 vai trò trên bảng ký của mẫu in M05-HD, theo đúng thứ tự đặc tả.
 *
 * Chỉ là NHÃN của bản in: hệ thống chưa có hạ tầng chữ ký số nên không ô nào mang dữ liệu người
 * ký — xem chú thích ở `preservation-book-print-dialog.component.ts`.
 */
export const PRESERVATION_BOOK_SIGN_ROLES: readonly string[] = [
  'THỦ KHO',
  'TRƯỞNG ĐIỂM KHO',
  'TRƯỞNG PHÒNG KTBQ',
  'CHI CỤC TRƯỞNG',
];

/** Logo Dự trữ Nhà nước trên trang bìa bản in (ảnh lấy từ prototype `shared/logo-dtnn.png`). */
export const PRESERVATION_BOOK_LOGO_SRC = 'images/brand/logo-dtnn.png';

/**
 * Header trang bìa bản in M05-HD — VIẾT HOA, vd "CHI CỤC DỰ TRỮ NHÀ NƯỚC KHU VỰC III".
 *
 * Tên Chi cục lấy theo cây kho; tên đã có chữ "Chi cục" thì giữ nguyên, chỉ có "Khu vực …" thì ghép
 * thêm tiền tố. Chưa biết Chi cục (sổ chưa gắn kho) thì để chỗ trống "……" như mẫu giấy.
 */
export function preservationBookOrgHeader(branchName?: string | null): string {
  const name = (branchName ?? '').trim();
  if (!name) {
    return 'CHI CỤC DỰ TRỮ NHÀ NƯỚC KHU VỰC ……';
  }
  const upper = name.toLocaleUpperCase('vi');
  return upper.startsWith('CHI CỤC') ? upper : `CHI CỤC DỰ TRỮ NHÀ NƯỚC ${upper}`;
}

/**
 * Thanh chọn CỤM "Loại hàng" của màn danh sách (đặc tả 30/09) — 3 nút tách riêng, mặc định Lương thực.
 *
 * Cụm lấy theo `GOODS_CATEGORY` (anh Hà 05/10). Danh mục loại hàng không có cột cụm nên gán ở Danh mục
 * dùng chung `PRESERVATION_CLUSTER` (CODE = mã loại hàng, VALUE = mã cụm). Loại hàng chưa gán thì xếp
 * theo TÊN (bỏ dấu): chứa "muoi" → Muối; "luong thuc"/"gao"/"thoc" → Lương thực; còn lại → Vật tư.
 */
export type PreservationCluster = 'LUONG_THUC' | 'MUOI' | 'VAT_TU';

export const PRESERVATION_CLUSTERS: { key: PreservationCluster; labelKey: string }[] = [
  { key: 'LUONG_THUC', labelKey: 'qualityPreservationBook.cluster.food' },
  { key: 'MUOI', labelKey: 'qualityPreservationBook.cluster.salt' },
  { key: 'VAT_TU', labelKey: 'qualityPreservationBook.cluster.equipment' },
];

export const stripAccents = (value?: string | null): string =>
  (value ?? '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replaceAll('đ', 'd')
    .replaceAll('Đ', 'D')
    .toLowerCase()
    .trim();

/** Danh mục dùng chung gán loại hàng vào cụm (CODE = `GOODS_CATEGORY.CATEGORY_CODE`, VALUE = cụm). */
export const PRESERVATION_CLUSTER_DOMAIN = 'PRESERVATION_CLUSTER';

const CLUSTER_KEYS = new Set<string>(PRESERVATION_CLUSTERS.map((cluster) => cluster.key));

/** Loại hàng phục vụ thanh cụm — cần cả mã để tra bảng gán. */
export interface PreservationCategoryRef {
  id: number;
  code?: string | null;
  name?: string | null;
}

/** Cụm của một loại hàng: bảng gán `PRESERVATION_CLUSTER` trước, chưa gán thì xếp theo tên. */
export function clusterOfCategory(
  categoryName?: string | null,
  categoryCode?: string | null,
  assignments?: ReadonlyMap<string, string> | null,
): PreservationCluster {
  const assigned = categoryCode ? assignments?.get(categoryCode.trim().toUpperCase()) : undefined;
  if (assigned && CLUSTER_KEYS.has(assigned)) {
    return assigned as PreservationCluster;
  }
  const name = stripAccents(categoryName);
  if (name.includes('muoi')) {
    return 'MUOI';
  }
  if (name.includes('luong thuc') || name.includes('gao') || name.includes('thoc')) {
    return 'LUONG_THUC';
  }
  return 'VAT_TU';
}

/** Trạng thái sổ — mã `AP_DOMAIN TYPE=LOG_STATUS` theo thiết kế DB (hanx chốt 30/09). */
export const PRESERVATION_LOG_STATUS_OPTIONS: QualityOption<string>[] = [
  { value: 'chua-mo', label: 'Chưa mở' },
  { value: 'da-mo', label: 'Đã mở' },
  { value: 'da-dong', label: 'Đã đóng' },
];

export function getLogStatusLabel(value?: string | null): string {
  return PRESERVATION_LOG_STATUS_OPTIONS.find((option) => option.value === value)?.label ?? '';
}

/**
 * Loại kiểm tra — Danh mục dùng chung `STORAGE_CHECK` (So-bao-quan.md dòng 101; anh Hà 05/10 "đổi theo
 * tài liệu"). Danh mục chỉ có 5 kỳ NGAY…NAM; "Đột xuất" KHÔNG có mã trong danh mục nên luôn nối thêm ở
 * FE (xem `withAdhocCheckType`). Danh sách dưới là DỰ PHÒNG khi danh mục chưa khai.
 */
export const PRESERVATION_CHECK_TYPE_DOMAIN = 'STORAGE_CHECK';

export const PRESERVATION_CHECK_TYPE_OPTIONS: QualityOption<string>[] = [
  { value: 'NGAY', label: 'Hàng ngày' },
  { value: 'TUAN', label: 'Hàng tuần' },
  { value: 'THANG', label: 'Hàng tháng' },
  { value: 'QUY', label: 'Hàng quý' },
  { value: 'NAM', label: 'Hàng năm' },
  { value: 'DOT_XUAT', label: 'Đột xuất' },
];

/** Nối "Đột xuất" vào danh sách nạp từ `STORAGE_CHECK` — kỳ này không có mã trong danh mục (đặc tả dòng 101). */
export function withAdhocCheckType(options: QualityOption<string>[]): QualityOption<string>[] {
  if (options.some((option) => option.value === 'DOT_XUAT')) {
    return options;
  }
  const adhoc = PRESERVATION_CHECK_TYPE_OPTIONS.find((option) => option.value === 'DOT_XUAT');
  return adhoc ? [...options, adhoc] : options;
}

/**
 * Xếp Loại kiểm tra theo thứ tự nghiệp vụ (ngày → tuần → tháng → quý → năm → đột xuất). Danh mục
 * dùng chung trả về theo thứ tự mã (DOT_XUAT, NAM, NGAY…) — đọc rất khó; mã lạ dồn xuống cuối.
 */
export function sortCheckTypes(options: QualityOption<string>[]): QualityOption<string>[] {
  const order = PRESERVATION_CHECK_TYPE_OPTIONS.map((option) => option.value);
  const rank = (value: string): number => {
    const index = order.indexOf(value);
    return index < 0 ? order.length : index;
  };
  return [...options].sort((a, b) => rank(a.value) - rank(b.value));
}

export function getCheckTypeLabel(value?: string | null): string {
  if (!value) {
    return '';
  }
  return PRESERVATION_CHECK_TYPE_OPTIONS.find((option) => option.value === value)?.label ?? value;
}

/**
 * Quyền theo TRẠNG THÁI SỔ (So-bao-quan.md).
 *
 * Đóng sổ khi đang Đã mở; Mở lại khi Đã đóng VÀ chưa có sổ hiệu lực khác cho cùng lô + mặt hàng (backend trả cờ
 * `reopenBlocked` — md dòng 49, 147 "ẩn nếu đã có sổ hiệu lực khác"). Thêm ghi chép CHỈ khi bìa Đã duyệt + sổ Đã mở (md
 * dòng 86: "Chỉ thêm ghi chép sau khi bìa sổ được duyệt"); ghi chép không sửa/xóa, chỉ Hủy bản ghi. Backend chặn cùng bộ
 * quy tắc.
 */
export const PRESERVATION_LOG_PERMISSION = {
  canClose: (row?: { logStatus?: string | null } | null): boolean => row?.logStatus === 'da-mo',
  canReopen: (row?: { logStatus?: string | null; reopenBlocked?: boolean | null } | null): boolean =>
    row?.logStatus === 'da-dong' && !row.reopenBlocked,
  canAddLog: (row?: { approvalStatus?: string | null; logStatus?: string | null } | null): boolean =>
    row?.approvalStatus === 'DaDuyet' && row.logStatus === 'da-mo',
} as const;

/** Khóa một lựa chọn ở ô Số hợp đồng: hợp đồng nhiều dòng hàng thì mỗi dòng một khóa. */
export function contractOptionKey(contractNo?: string | null, goodsId?: number | null): string {
  return `${(contractNo ?? '').trim()}|${goodsId ?? ''}`;
}

/** Dòng thô của API `GET /preservation-book/contracts` (`PreservationContractGoodsDto`). */
export interface ContractRow {
  contractNo?: string | null;
  contractDate?: string | null;
  summary?: string | null;
  goodsCategoryId?: number | null;
  goodsCategoryName?: string | null;
  goodsId?: number | null;
  goodsName?: string | null;
  manufactureYear?: number | null;
  origin?: string | null;
  cropSeason?: string | null;
  uom?: string | null;
}

/**
 * Dòng hàng hợp đồng → lựa chọn của ô Số hợp đồng. Nhãn "Số HĐ · Tên hàng" để phân biệt các dòng của cùng một hợp
 * đồng; trùng khóa (cùng HĐ + cùng hàng) chỉ giữ dòng đầu.
 *
 * Dòng CHƯA gắn mặt hàng (không có `goodsId`) thì khóa kèm TÊN trên hợp đồng: nếu chỉ dùng `<số HĐ>|` thì hợp đồng có
 * nhiều dòng chưa gắn chỉ còn dòng đầu chọn được (hợp đồng đồng bộ về chưa ánh xạ danh mục hàng — tester 16/10).
 */
export function toContractOptions(rows: ContractRow[]): PreservationContractOption[] {
  const seen = new Set<string>();
  const options: PreservationContractOption[] = [];
  for (const row of rows) {
    const contractNo = (row.contractNo ?? '').trim();
    const goodsName = (row.goodsName ?? '').trim();
    const key =
      row.goodsId == null && goodsName ? `${contractNo}|#${goodsName}` : contractOptionKey(contractNo, row.goodsId);
    if (!contractNo || seen.has(key)) {
      continue;
    }
    seen.add(key);
    options.push({
      key,
      label: goodsName ? `${contractNo} · ${goodsName}` : contractNo,
      contractNo,
      contractDate: row.contractDate ?? null,
      summary: row.summary ?? null,
      goodsCategoryId: row.goodsCategoryId ?? null,
      goodsCategoryName: (row.goodsCategoryName ?? '').trim() || null,
      goodsId: row.goodsId ?? null,
      goodsName: goodsName || null,
      manufactureYear: row.manufactureYear ?? null,
      origin: row.origin ?? null,
      cropSeason: row.cropSeason ?? null,
      uom: (row.uom ?? '').trim() || null,
    });
  }
  return options;
}

/**
 * Tên hàng của dòng hợp đồng trong danh mục Tên hàng (theo Loại hàng): khớp mã hàng trước, không có
 * thì khớp tên (bỏ hoa thường, khoảng trắng thừa). Dữ liệu đồng bộ có dòng chỉ mang tên hoặc mang mã
 * không có trong danh mục — trả null để form MỞ ô Tên hàng, tránh khóa một ô trống.
 */
export function resolveContractGoodsId(
  line: Pick<PreservationContractOption, 'goodsId' | 'goodsName'> | null | undefined,
  options: QualityOption<number>[],
): number | null {
  if (!line) {
    return null;
  }
  if (line.goodsId != null && options.some((option) => option.value === line.goodsId)) {
    return line.goodsId;
  }
  const name = normalizeGoodsName(line.goodsName);
  if (!name) {
    return null;
  }
  return options.find((option) => normalizeGoodsName(option.label) === name)?.value ?? null;
}

function normalizeGoodsName(value?: string | null): string {
  return (value ?? '').trim().replace(/\s+/g, ' ').toLocaleLowerCase('vi');
}

/**
 * Tỷ lệ tấm tách từ tên hàng hợp đồng (BA TuLV13 chốt 06/10): số đứng ngay sau chữ "tấm" và kết
 * thúc bằng "%", vd "Gạo hạt dài - tỷ lệ tấm 15% - …" → "15%". Không có cụm đó (Thóc, Muối, VTTB) →
 * null: ô vẫn hiện nhưng để trống và khóa.
 */
export function extractBrokenRatio(goodsName?: string | null): string | null {
  const name = (goodsName ?? '').normalize('NFC').toLocaleLowerCase('vi');
  const match = /tấm\s*(\d+(?:[.,]\d+)?)\s*%/.exec(name);
  return match ? `${match[1]}%` : null;
}

/**
 * Dòng hợp đồng của sổ: khớp đúng khóa (số HĐ + mã hàng); không có thì lấy dòng KHÔNG mã hàng của
 * cùng HĐ — người dùng tự chọn Tên hàng, khóa lưu lại mang mã hàng tự chọn đó.
 */
export function matchContractLine(
  options: PreservationContractOption[],
  key?: string | null,
): PreservationContractOption | null {
  if (!key) {
    return null;
  }
  const exact = options.find((option) => option.key === key);
  if (exact) {
    return exact;
  }
  const separator = key.lastIndexOf('|');
  if (separator < 0) {
    return null;
  }
  const contractNo = key.slice(0, separator);
  return options.find((option) => option.contractNo === contractNo && option.goodsId == null) ?? null;
}
