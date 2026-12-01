import type { RowActionMenuItem } from '@components/row-actions/row-actions.component';
import { DOCUMENT_APPROVAL_STATUS } from '@features/document-dynamic/pages/document-list/document-list.const';
import {
  type DocumentRowActionSet,
  getRowActionSet,
} from '@features/document-dynamic/pages/document-list/document-list-row-actions';

const DOWNLOAD_ITEM: RowActionMenuItem = {
  labelKey: 'documentList.rowAction.download',
  icon: 'pi pi-download',
  action: 'download',
};

/**
 * Bộ nút cho bản Đã hủy trên màn QLCL: CHỈ Xem (nút chuẩn) + In/Tải file — bỏ Nhân bản, Hủy.
 *
 * Từ MD 21/10/2026 (Tổng quan §1.3 "Bản ghi Đã hủy không hiện trên danh sách") màn QLCL gửi BE `excludeApprovalStatuses`
 * ({@link qualityExcludedApprovalStatuses}) nên bản Đã hủy thường KHÔNG còn nằm trong danh sách; bộ nút này là lớp dự
 * phòng cho những tab không loại trừ (Biên bản nghiệm thu bảo quản của "Quy trình kiểm tra kho" vẫn hiện bản Đã hủy,
 * chỉ Xem) — thay cho ghi chú "BA 14/10, câu 4" cũ (bản Đã hủy vẫn hiện), đã bị MD 21/10 thay thế.
 * Bộ HẰNG: `cdtnn-row-actions` dựng lại menu mỗi khi mảng đổi tham chiếu (xem document-list-row-actions.ts).
 * Riêng màn QLCL — màn chứng từ động dùng chung vẫn cho Nhân bản bản Đã hủy.
 */
const CANCELLED_SET: DocumentRowActionSet = {
  showEdit: false,
  showDelete: false,
  menuItems: [DOWNLOAD_ITEM],
  inlineKeys: [],
};
/** Nhãn menu ⋮ của Biên bản bàn giao hồ sơ / Phiếu kiểm tra chất lượng theo MD: "Gửi hồ sơ", "Tải xuống". */
const HANDOVER_LABELS: Readonly<Record<string, string>> = {
  submit: 'qualityDocTabs.rowAction.submit',
  download: 'qualityDocTabs.rowAction.download',
};
const QUALITY_ACTIONS = new Map<DocumentRowActionSet, Map<string, DocumentRowActionSet>>();

/**
 * Tab Vật tư - thiết bị: danh sách chỉ có Xem · Sửa · Xóa (Sửa/Xóa chỉ bản Dự thảo) và menu ⋮ chỉ có "Tải xuống"; Gửi duyệt, Phê duyệt,
 * Từ chối, Hủy văn bản làm ở màn Xem chi tiết (md 02–08 "Nút thao tác theo trạng thái dòng").
 */
export const QUALITY_DOWNLOAD_ONLY_DOC_CODES: readonly string[] = [
  'BBKTKT',
  'BBKTSL',
  'BBKTNQ',
  'BBLDVH',
  'BBLM_VT',
  'BBBGM_VT',
  'BBTGN_VT',
  'BBKTCTCL',
];

/**
 * Phiếu kiểm tra chất lượng (Lương thực, Muối): Xem · Sửa · Xóa hiện thẳng, menu ⋮ chỉ có Tải xuống · Gửi duyệt · Phê duyệt · Từ chối
 * (md 02-phieu-kiem-tra-chat-luong) — không Nhân bản, Hủy: cùng bộ nút của Biên bản bàn giao hồ sơ (`HANDOVER`) nên dùng lại bộ đó.
 */
export const QUALITY_HANDOVER_STYLE_DOC_CODES: readonly string[] = ['PKTCL'];

const DOWNLOAD_ONLY_DRAFT: DocumentRowActionSet = {
  showEdit: true,
  showDelete: true,
  menuItems: [DOWNLOAD_ITEM],
  inlineKeys: [],
};
const DOWNLOAD_ONLY_OTHER: DocumentRowActionSet = {
  showEdit: false,
  showDelete: false,
  menuItems: [DOWNLOAD_ITEM],
  inlineKeys: [],
};
/**
 * Nút của cột Thao tác màn tab QLCL: bộ dùng chung của màn chứng từ động, trừ bản Đã hủy. `cancelLocked` (BE): biên bản thuộc
 * nhánh nhập đã Kết thúc ⇒ không Hủy văn bản (quy-uoc-ql-nk.md §4).
 */
export function getQualityRowActionSet(
  status?: string | null,
  canSign?: boolean | null,
  requireApproval = true,
  allowCancelWhilePending = false,
  kind?: 'HANDOVER' | 'LAB' | null,
  docCode?: string | null,
  cancelLocked = false,
): DocumentRowActionSet {
  if (status === DOCUMENT_APPROVAL_STATUS.cancelled) {
    return CANCELLED_SET;
  }
  if (docCode && QUALITY_DOWNLOAD_ONLY_DOC_CODES.includes(docCode)) {
    return !status || status === DOCUMENT_APPROVAL_STATUS.draft ? DOWNLOAD_ONLY_DRAFT : DOWNLOAD_ONLY_OTHER;
  }
  const base = getRowActionSet(status, canSign, requireApproval, allowCancelWhilePending, false, true, cancelLocked);
  const effectiveKind = kind ?? (docCode && QUALITY_HANDOVER_STYLE_DOC_CODES.includes(docCode) ? 'HANDOVER' : null);
  if (!effectiveKind) {
    return base;
  }
  let cached = QUALITY_ACTIONS.get(base);
  if (!cached) {
    cached = new Map();
    QUALITY_ACTIONS.set(base, cached);
  }
  let result = cached.get(effectiveKind);
  if (!result) {
    // Phiếu kiểm nghiệm (LAB, DTNN_2026_PM-757): menu ⋮ như bàn giao hồ sơ — Tải xuống · Gửi duyệt · Phê duyệt · Từ chối;
    // chỉ đổi nhãn "Tải xuống", Gửi duyệt giữ nhãn chung (không phải "Gửi hồ sơ").
    const allowed = ['download', 'submit', 'approve', 'reject'];
    const labels: Readonly<Record<string, string>> = effectiveKind === 'HANDOVER' ? HANDOVER_LABELS : { download: HANDOVER_LABELS['download'] };
    result = {
      ...base,
      showEdit: base.showEdit && (!status || status === DOCUMENT_APPROVAL_STATUS.draft),
      showDelete: base.showDelete && (!status || status === DOCUMENT_APPROVAL_STATUS.draft),
      menuItems: base.menuItems
        .filter((item) => allowed.includes(item.action))
        .map((item) => (labels[item.action] ? { ...item, labelKey: labels[item.action] } : item)),
      inlineKeys: [],
    };
    cached.set(effectiveKind, result);
  }
  return result;
}
