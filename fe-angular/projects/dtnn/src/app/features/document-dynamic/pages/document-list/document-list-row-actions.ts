import type { RowActionMenuItem } from '@components/row-actions/row-actions.component';
import type { DocumentRowAction } from '../../services/document-list-actions.service';
import { accessTokenUsername } from '../../utils/quality-document-policy.util';
import { DOCUMENT_APPROVAL_STATUS } from './document-list.const';

let lastToken: string | null | undefined;
let lastUsername: string | null = null;

/** Tên đăng nhập từ access token, nhớ theo token — cột Thao tác gọi lại mỗi lượt vẽ, không giải mã lại mỗi dòng. */
export function currentUsername(token: string | null | undefined): string | null {
  if (token !== lastToken) {
    lastToken = token;
    lastUsername = accessTokenUsername(token);
  }
  return lastUsername;
}

/**
 * BA chốt vòng 8 Q8: bản Đã duyệt chiều nhập chỉ một người được Hủy (BE `cancelUser`) ⇒ người khác không thấy nút Hủy.
 * `cancelUser` rỗng = không giới hạn; không đọc được người đăng nhập thì không ẩn (BE vẫn chặn khi bấm).
 */
export function cancelReservedForOther(cancelUser: string | null | undefined, username: string | null | undefined): boolean {
  const owner = cancelUser?.trim().toLowerCase();
  const me = username?.trim().toLowerCase();
  return !!owner && !!me && owner !== me;
}

/** Nút của cột Thao tác cho một dòng, suy ra từ trạng thái duyệt. */
export interface DocumentRowActionSet {
  showEdit: boolean;
  showDelete: boolean;
  /** Thao tác phụ nằm trong menu ⋮ (Xem · Sửa · Xóa là nút chuẩn của `cdtnn-row-actions`). */
  menuItems: RowActionMenuItem[];
  /** `action` của mục menu được kéo ra hiện thẳng cạnh nút chuẩn. */
  inlineKeys: string[];
}

const MENU_ITEM: Record<DocumentRowAction, RowActionMenuItem> = {
  submit: { labelKey: 'documentList.rowAction.submit', icon: 'pi pi-send', action: 'submit' },
  approve: { labelKey: 'documentList.rowAction.approve', icon: 'pi pi-check', action: 'approve' },
  reject: { labelKey: 'documentList.rowAction.reject', icon: 'pi pi-ban', action: 'reject' },
  cancel: { labelKey: 'documentList.rowAction.cancel', icon: 'pi pi-times-circle', action: 'cancel' },
  clone: { labelKey: 'documentList.rowAction.clone', icon: 'pi pi-copy', action: 'clone' },
  download: { labelKey: 'documentList.rowAction.download', icon: 'pi pi-download', action: 'download' },
};

// Mỗi trạng thái một bộ HẰNG: `cdtnn-row-actions` dựng lại menu mỗi khi mảng đổi tham chiếu, nên không
// được tạo mảng mới trong lúc render (lỗi phải bấm 2 lần mới chọn được mục ⋮ — row-actions.component.ts).
const DRAFT_SET: DocumentRowActionSet = {
  showEdit: true,
  showDelete: true,
  menuItems: [MENU_ITEM.submit, MENU_ITEM.clone, MENU_ITEM.download],
  inlineKeys: [],
};

// Loại chứng từ không trình ký (REQUIRE_APPROVAL=0): không Gửi duyệt — cùng luật màn chi tiết.
const DRAFT_NO_APPROVAL_SET: DocumentRowActionSet = {
  showEdit: true,
  showDelete: true,
  menuItems: [MENU_ITEM.clone, MENU_ITEM.download],
  inlineKeys: [],
};

// Nút chuẩn chỉ còn "Xem" nên còn chỗ cho 2 nút kéo ra: Phê duyệt · Từ chối đứng trước (quy-uoc-ql-nk.md).
const PENDING_SET: DocumentRowActionSet = {
  showEdit: false,
  showDelete: false,
  menuItems: [MENU_ITEM.approve, MENU_ITEM.reject, MENU_ITEM.clone, MENU_ITEM.download],
  inlineKeys: ['approve', 'reject'],
};

// Chờ duyệt, loại chứng từ cho Hủy văn bản cả khi Chờ duyệt (xuất hàng, QLCL — BE `allowCancelWhilePending`).
const PENDING_CANCEL_SET: DocumentRowActionSet = {
  showEdit: false,
  showDelete: false,
  menuItems: [MENU_ITEM.approve, MENU_ITEM.reject, MENU_ITEM.clone, MENU_ITEM.download, MENU_ITEM.cancel],
  inlineKeys: ['approve', 'reject'],
};

// Chờ duyệt nhưng người xem KHÔNG phải người được giao bước đang chờ (`canSign` của BE): không Phê duyệt/Từ chối.
const PENDING_VIEW_SET: DocumentRowActionSet = {
  showEdit: false,
  showDelete: false,
  menuItems: [MENU_ITEM.clone, MENU_ITEM.download],
  inlineKeys: [],
};

const PENDING_VIEW_CANCEL_SET: DocumentRowActionSet = {
  showEdit: false,
  showDelete: false,
  menuItems: [MENU_ITEM.clone, MENU_ITEM.download, MENU_ITEM.cancel],
  inlineKeys: [],
};

const APPROVED_SET: DocumentRowActionSet = {
  showEdit: false,
  showDelete: false,
  menuItems: [MENU_ITEM.clone, MENU_ITEM.download, MENU_ITEM.cancel],
  inlineKeys: [],
};

// Sửa bản Từ chối còn tuỳ loại chứng từ (DocTypePolicyService) — `canEditRow` của danh sách ẩn Sửa với bản Từ chối.
const REJECTED_SET: DocumentRowActionSet = {
  showEdit: true,
  showDelete: false,
  menuItems: [MENU_ITEM.clone, MENU_ITEM.download],
  inlineKeys: [],
};

const READ_ONLY_SET: DocumentRowActionSet = {
  showEdit: false,
  showDelete: false,
  menuItems: [MENU_ITEM.clone, MENU_ITEM.download],
  inlineKeys: [],
};

const VIEW_ONLY_SET: DocumentRowActionSet = { showEdit: false, showDelete: false, menuItems: [], inlineKeys: [] };

/**
 * Quyết định chiều nhập (có Trạng thái thực hiện) không trình ký: Sửa/Xóa theo Trạng thái thực hiện, trạng thái duyệt
 * chỉ chặn bản Chờ duyệt / Đã hủy — cùng luật BE `requireApprovalStatusForChange` (qd-nhap-hang.md § Điều kiện được sửa).
 */
export function isImportDecisionApprovalOpen(status?: string | null): boolean {
  return (
    !status ||
    status === DOCUMENT_APPROVAL_STATUS.draft ||
    status === DOCUMENT_APPROVAL_STATUS.rejected ||
    status === DOCUMENT_APPROVAL_STATUS.approved
  );
}

// Bộ nút đã bỏ một mục menu, giữ nguyên tham chiếu theo bộ gốc (cùng lý do hằng số ở trên).
const WITHOUT_ACTION = new Map<DocumentRowAction, Map<DocumentRowActionSet, DocumentRowActionSet>>();

function without(set: DocumentRowActionSet, action: DocumentRowAction): DocumentRowActionSet {
  if (!set.menuItems.some((item) => item.action === action)) {
    return set;
  }
  let cache = WITHOUT_ACTION.get(action);
  if (!cache) {
    cache = new Map();
    WITHOUT_ACTION.set(action, cache);
  }
  let result = cache.get(set);
  if (!result) {
    result = { ...set, menuItems: set.menuItems.filter((item) => item.action !== action) };
    cache.set(set, result);
  }
  return result;
}

/**
 * Nút trên dòng theo trạng thái. Chờ duyệt: Phê duyệt · Từ chối chỉ hiện khi `canSign` (BE: người xem là người được
 * giao bước đang chờ) — BE vẫn chặn nếu bấm sai người. Trạng thái rỗng coi như Dự thảo (cùng luật Sửa/Xóa cũ của danh sách).
 *
 * @param requireApproval        `DOC_TYPE.REQUIRE_APPROVAL` của loại đang mở; false ⇒ không Gửi duyệt / Phê duyệt / Từ chối / Hủy
 * @param allowCancelWhilePending bản Chờ duyệt được Hủy văn bản (BE `allowCancelWhilePending` của dòng)
 * @param allowClone             false ⇒ bỏ Nhân bản (chứng từ xuất hàng: md xuất hàng bỏ Nhân bản 22/10, chiều nhập vẫn có)
 * @param cancelLocked           nhánh của chứng từ đã Kết thúc nhập hàng (BE `cancelLocked`) ⇒ bỏ Hủy văn bản (quy-uoc-ql-nk.md §4)
 */
export function getRowActionSet(
  status?: string | null,
  canSign?: boolean | null,
  requireApproval = true,
  allowCancelWhilePending = false,
  readOnlyRecord = false,
  allowClone = true,
  cancelLocked = false,
): DocumentRowActionSet {
  let set = baseRowActionSet(status, canSign, requireApproval, allowCancelWhilePending, readOnlyRecord);
  if (!allowClone) {
    set = without(set, 'clone');
  }
  return cancelLocked ? without(set, 'cancel') : set;
}

function baseRowActionSet(
  status: string | null | undefined,
  canSign: boolean | null | undefined,
  requireApproval: boolean,
  allowCancelWhilePending: boolean,
  readOnlyRecord: boolean,
): DocumentRowActionSet {
  if (readOnlyRecord) {
    return VIEW_ONLY_SET;
  }
  if (!status || status === DOCUMENT_APPROVAL_STATUS.draft) {
    return requireApproval ? DRAFT_SET : DRAFT_NO_APPROVAL_SET;
  }
  if (!requireApproval && (status === DOCUMENT_APPROVAL_STATUS.pending || status === DOCUMENT_APPROVAL_STATUS.approved)) {
    return READ_ONLY_SET;
  }
  switch (status) {
    case DOCUMENT_APPROVAL_STATUS.pending:
      if (allowCancelWhilePending) {
        return canSign ? PENDING_CANCEL_SET : PENDING_VIEW_CANCEL_SET;
      }
      return canSign ? PENDING_SET : PENDING_VIEW_SET;
    case DOCUMENT_APPROVAL_STATUS.approved:
      return APPROVED_SET;
    case DOCUMENT_APPROVAL_STATUS.rejected:
      return REJECTED_SET;
    default:
      // Đã hủy và mã lạ (dữ liệu cũ): chỉ xem, nhân bản, tải file.
      return READ_ONLY_SET;
  }
}
