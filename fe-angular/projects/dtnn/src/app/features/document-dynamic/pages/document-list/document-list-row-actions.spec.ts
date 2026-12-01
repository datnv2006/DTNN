import { DOCUMENT_APPROVAL_STATUS } from './document-list.const';
import { cancelReservedForOther, currentUsername, getRowActionSet } from './document-list-row-actions';

const menuActionsOf = (status?: string | null, canSign?: boolean): string[] =>
  getRowActionSet(status, canSign).menuItems.map((item) => item.action);

describe('document-list-row-actions', () => {
  it('a read-only document exposes only View for every approval state', () => {
    for (const status of Object.values(DOCUMENT_APPROVAL_STATUS)) {
      const actions = getRowActionSet(status, true, false, true, true);
      expect(actions.showEdit).toBeFalse();
      expect(actions.showDelete).toBeFalse();
      expect(actions.menuItems).toEqual([]);
      expect(actions.inlineKeys).toEqual([]);
    }
  });
  it('Dự thảo: Sửa + Xóa hiện thẳng; menu ⋮ có Gửi duyệt, Nhân bản, Tải file', () => {
    const set = getRowActionSet(DOCUMENT_APPROVAL_STATUS.draft);

    expect(set.showEdit).toBe(true);
    expect(set.showDelete).toBe(true);
    expect(set.inlineKeys).toEqual([]);
    expect(menuActionsOf(DOCUMENT_APPROVAL_STATUS.draft)).toEqual(['submit', 'clone', 'download']);
  });

  it('Chờ duyệt + đúng người được giao (canSign): Phê duyệt + Từ chối kéo ra hiện thẳng, Nhân bản + Tải file trong menu', () => {
    const set = getRowActionSet(DOCUMENT_APPROVAL_STATUS.pending, true);

    expect(set.showEdit).toBe(false);
    expect(set.showDelete).toBe(false);
    expect(set.inlineKeys).toEqual(['approve', 'reject']);
    expect(menuActionsOf(DOCUMENT_APPROVAL_STATUS.pending, true)).toEqual(['approve', 'reject', 'clone', 'download']);
  });

  it('Chờ duyệt nhưng không phải người được giao: không Phê duyệt/Từ chối, chỉ Nhân bản + Tải file', () => {
    for (const canSign of [false, undefined]) {
      const set = getRowActionSet(DOCUMENT_APPROVAL_STATUS.pending, canSign);

      expect(set.showEdit).toBe(false);
      expect(set.showDelete).toBe(false);
      expect(set.inlineKeys).toEqual([]);
      expect(menuActionsOf(DOCUMENT_APPROVAL_STATUS.pending, canSign)).toEqual(['clone', 'download']);
    }
  });

  it('Đã duyệt: chỉ Xem; menu có Nhân bản, Tải file, Hủy', () => {
    const set = getRowActionSet(DOCUMENT_APPROVAL_STATUS.approved);

    expect(set.showEdit).toBe(false);
    expect(set.showDelete).toBe(false);
    expect(set.inlineKeys).toEqual([]);
    expect(menuActionsOf(DOCUMENT_APPROVAL_STATUS.approved)).toEqual(['clone', 'download', 'cancel']);
  });

  it('Từ chối: Sửa được (BE cho sửa lại rồi gửi duyệt), không Xóa; menu có Nhân bản, Tải file', () => {
    const set = getRowActionSet(DOCUMENT_APPROVAL_STATUS.rejected);

    expect(set.showEdit).toBe(true);
    expect(set.showDelete).toBe(false);
    expect(menuActionsOf(DOCUMENT_APPROVAL_STATUS.rejected)).toEqual(['clone', 'download']);
  });

  it('Đã hủy: chỉ Xem; menu có Nhân bản, Tải file', () => {
    const set = getRowActionSet(DOCUMENT_APPROVAL_STATUS.cancelled);

    expect(set.showEdit).toBe(false);
    expect(set.showDelete).toBe(false);
    expect(menuActionsOf(DOCUMENT_APPROVAL_STATUS.cancelled)).toEqual(['clone', 'download']);
  });

  it('trạng thái rỗng coi như Dự thảo — cùng luật Sửa/Xóa cũ của danh sách', () => {
    expect(getRowActionSet(undefined)).toBe(getRowActionSet(DOCUMENT_APPROVAL_STATUS.draft));
    expect(getRowActionSet(null)).toBe(getRowActionSet(DOCUMENT_APPROVAL_STATUS.draft));
    expect(getRowActionSet('')).toBe(getRowActionSet(DOCUMENT_APPROVAL_STATUS.draft));
  });

  it('mã trạng thái lạ (dữ liệu cũ) chỉ còn Xem + Nhân bản + Tải file, không Sửa/Xóa', () => {
    const set = getRowActionSet('MA_LA');

    expect(set.showEdit).toBe(false);
    expect(set.showDelete).toBe(false);
    expect(menuActionsOf('MA_LA')).toEqual(['clone', 'download']);
  });

  it('cùng một trạng thái trả về cùng tham chiếu mảng — RowActionsComponent chỉ dựng lại menu khi mảng đổi tham chiếu', () => {
    for (const status of Object.values(DOCUMENT_APPROVAL_STATUS)) {
      expect(getRowActionSet(status).menuItems).toBe(getRowActionSet(status).menuItems);
      expect(getRowActionSet(status).inlineKeys).toBe(getRowActionSet(status).inlineKeys);
    }
  });

  it('mọi mục menu đều có khoá i18n riêng của danh sách và icon', () => {
    for (const status of [...Object.values(DOCUMENT_APPROVAL_STATUS), 'MA_LA']) {
      for (const item of getRowActionSet(status).menuItems) {
        expect(item.labelKey).toBe(`documentList.rowAction.${item.action}`);
        expect(item.icon).toBeTruthy();
      }
    }
  });
});

describe('document-list-row-actions — chứng từ xuất hàng không có Nhân bản', () => {
  const STATUSES = [
    null,
    DOCUMENT_APPROVAL_STATUS.draft,
    DOCUMENT_APPROVAL_STATUS.pending,
    DOCUMENT_APPROVAL_STATUS.approved,
    DOCUMENT_APPROVAL_STATUS.rejected,
    DOCUMENT_APPROVAL_STATUS.cancelled,
  ];
  const actions = (set: ReturnType<typeof getRowActionSet>) => set.menuItems.map((item) => item.action);

  it('allowClone = false: mọi trạng thái bỏ Nhân bản, các nút còn lại giữ nguyên', () => {
    for (const status of STATUSES) {
      for (const canSign of [true, false]) {
        const full = getRowActionSet(status, canSign);
        const exported = getRowActionSet(status, canSign, true, false, false, false);

        expect(actions(exported)).withContext(`${status}/${canSign}`).not.toContain('clone');
        expect(actions(exported)).withContext(`${status}/${canSign}`).toEqual(actions(full).filter((a) => a !== 'clone'));
        expect(exported.showEdit).toBe(full.showEdit);
        expect(exported.showDelete).toBe(full.showDelete);
        expect(exported.inlineKeys).toEqual(full.inlineKeys);
      }
    }
  });

  it('chiều nhập (mặc định allowClone = true) không đổi: vẫn có Nhân bản', () => {
    expect(actions(getRowActionSet(DOCUMENT_APPROVAL_STATUS.draft, false))).toContain('clone');
    expect(actions(getRowActionSet(DOCUMENT_APPROVAL_STATUS.approved, false))).toContain('clone');
  });

  it('bộ đã bỏ Nhân bản vẫn giữ cùng tham chiếu mỗi lần gọi', () => {
    const a = getRowActionSet(DOCUMENT_APPROVAL_STATUS.approved, false, true, false, false, false);
    const b = getRowActionSet(DOCUMENT_APPROVAL_STATUS.approved, false, true, false, false, false);
    expect(a).toBe(b);
    expect(a.menuItems).toBe(b.menuItems);
  });
});

describe('document-list-row-actions — nhánh đã Kết thúc nhập hàng khoá Hủy (quy-uoc-ql-nk.md §4)', () => {
  const actions = (set: ReturnType<typeof getRowActionSet>): string[] => set.menuItems.map((item) => item.action);

  it('cancelLocked: Đã duyệt / Chờ duyệt (loại cho Hủy khi chờ) bỏ Hủy văn bản, giữ các nút khác', () => {
    const approved = getRowActionSet(DOCUMENT_APPROVAL_STATUS.approved, false, true, false, false, true, true);
    expect(actions(approved)).toEqual(['clone', 'download']);
    const pending = getRowActionSet(DOCUMENT_APPROVAL_STATUS.pending, true, true, true, false, true, true);
    expect(actions(pending)).toEqual(['approve', 'reject', 'clone', 'download']);
    expect(pending.inlineKeys).toEqual(['approve', 'reject']);
  });

  it('cancelLocked cộng bỏ Nhân bản (xuất) vẫn giữ tham chiếu; không khoá thì Hủy còn nguyên', () => {
    const a = getRowActionSet(DOCUMENT_APPROVAL_STATUS.approved, false, true, false, false, false, true);
    const b = getRowActionSet(DOCUMENT_APPROVAL_STATUS.approved, false, true, false, false, false, true);
    expect(actions(a)).toEqual(['download']);
    expect(a).toBe(b);
    expect(actions(getRowActionSet(DOCUMENT_APPROVAL_STATUS.approved, false))).toContain('cancel');
    // Bộ không có Hủy (Dự thảo) giữ chính bộ gốc
    expect(getRowActionSet(DOCUMENT_APPROVAL_STATUS.draft, false, true, false, false, true, true)).toBe(
      getRowActionSet(DOCUMENT_APPROVAL_STATUS.draft, false),
    );
  });
});

describe('document-list-row-actions — Hủy bản Đã duyệt chỉ người duyệt cuối (BA chốt vòng 8 Q8)', () => {
  it('cancelUser khác người đăng nhập ⇒ ẩn Hủy; trùng (không phân biệt hoa thường) hoặc rỗng ⇒ giữ', () => {
    expect(cancelReservedForOther('thuong_test', 'admin_dtnn')).toBeTrue();
    expect(cancelReservedForOther('Thuong_Test', 'thuong_test')).toBeFalse();
    expect(cancelReservedForOther(null, 'admin_dtnn')).toBeFalse();
    expect(cancelReservedForOther('  ', 'admin_dtnn')).toBeFalse();
  });

  it('không đọc được người đăng nhập ⇒ không ẩn (BE vẫn chặn)', () => {
    expect(cancelReservedForOther('thuong_test', null)).toBeFalse();
    expect(currentUsername('khong-phai-jwt')).toBeNull();
  });

  it('đọc preferred_username từ access token', () => {
    const payload = btoa(JSON.stringify({ preferred_username: 'thuong_test' })).replace(/=+$/, '');
    expect(currentUsername(`h.${payload}.s`)).toBe('thuong_test');
  });

  it('gộp vào cờ khoá Hủy của bộ nút: Đã duyệt mất Hủy, Nhân bản giữ', () => {
    const locked = getRowActionSet(DOCUMENT_APPROVAL_STATUS.approved, false, true, false, false, true, true);
    expect(locked.menuItems.map((i) => i.action)).toEqual(['clone', 'download']);
  });

  it('cloneLocked (loại một bản / nhánh chưa Từ chối / Đã hủy) ⇒ bỏ Nhân bản qua allowClone', () => {
    const set = getRowActionSet(DOCUMENT_APPROVAL_STATUS.approved, false, true, false, false, false, false);
    expect(set.menuItems.map((i) => i.action)).toEqual(['download', 'cancel']);
  });
});
