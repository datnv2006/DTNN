import { DOCUMENT_APPROVAL_STATUS } from '@features/document-dynamic/pages/document-list/document-list.const';
import { getRowActionSet } from '@features/document-dynamic/pages/document-list/document-list-row-actions';
import { getQualityRowActionSet } from './quality-doc-row-actions';

describe('quality-doc-row-actions — nút trên dòng của màn tab QLCL', () => {
  it('Phiếu kiểm nghiệm: menu dòng Tải xuống + Gửi duyệt (dự thảo), sửa/xóa bản dự thảo (PM-757)', () => {
    const draft = getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.draft, false, true, false, 'LAB');
    expect(draft.menuItems.map((item) => item.action)).toEqual(
      getRowActionSet(DOCUMENT_APPROVAL_STATUS.draft, false, true, false, false, true)
        .menuItems.map((item) => item.action)
        .filter((action) => ['download', 'submit', 'approve', 'reject'].includes(action)),
    );
    expect(draft.menuItems.find((item) => item.action === 'download')?.labelKey).toBe('qualityDocTabs.rowAction.download');
    expect(draft.menuItems.find((item) => item.action === 'submit')?.labelKey).not.toBe('qualityDocTabs.rowAction.submit');
    expect(draft.showEdit).toBeTrue();
    expect(draft.showDelete).toBeTrue();
    const rejected = getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.rejected, false, true, false, 'LAB');
    expect(rejected.showEdit).toBeFalse();
    expect(rejected.showDelete).toBeFalse();
    expect(getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.draft, false, true, false, 'LAB')).toBe(draft);
  });

  it('Biên bản bàn giao không có nhân bản/hủy trong menu dòng', () => {
    for (const status of [DOCUMENT_APPROVAL_STATUS.draft, DOCUMENT_APPROVAL_STATUS.approved]) {
      const set = getQualityRowActionSet(status, true, true, false, 'HANDOVER');
      expect(set.menuItems.some((item) => ['clone', 'cancel'].includes(item.action))).toBeFalse();
    }
  });
  it('Đã hủy: chỉ Xem (nút chuẩn) + Tải file; không Sửa, Xóa, Nhân bản, Hủy', () => {
    const set = getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.cancelled);

    expect(set.showEdit).toBe(false);
    expect(set.showDelete).toBe(false);
    expect(set.inlineKeys).toEqual([]);
    expect(set.menuItems.map((item) => item.action)).toEqual(['download']);
  });

  it('Đã hủy: luôn một bộ hằng cùng tham chiếu (cdtnn-row-actions dựng lại menu khi mảng đổi tham chiếu)', () => {
    const first = getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.cancelled);
    const second = getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.cancelled, true, true, true);

    expect(second).toBe(first);
    expect(second.menuItems).toBe(first.menuItems);
  });

  it('Mục Tải file của Đã hủy giống hệt mục Tải file của menu chung (nhãn i18n, icon)', () => {
    const [download] = getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.cancelled).menuItems;
    const shared = getRowActionSet(DOCUMENT_APPROVAL_STATUS.draft).menuItems.find((item) => item.action === 'download');
    if (!shared) {
      throw new Error('menu chung thiếu mục Tải file');
    }

    expect(download).toEqual(shared);
  });

  it('Trạng thái khác Đã hủy: giữ nguyên bộ nút dùng chung của màn chứng từ động', () => {
    for (const status of [
      DOCUMENT_APPROVAL_STATUS.draft,
      DOCUMENT_APPROVAL_STATUS.pending,
      DOCUMENT_APPROVAL_STATUS.approved,
      DOCUMENT_APPROVAL_STATUS.rejected,
    ]) {
      expect(getQualityRowActionSet(status, true, true, false)).toBe(getRowActionSet(status, true, true, false));
    }
  });

  it('Tham số canSign / requireApproval / allowCancelWhilePending được chuyển cho bộ dùng chung', () => {
    expect(getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.pending, false, true, true)).toBe(
      getRowActionSet(DOCUMENT_APPROVAL_STATUS.pending, false, true, true),
    );
    expect(getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.draft, false, false)).toBe(
      getRowActionSet(DOCUMENT_APPROVAL_STATUS.draft, false, false),
    );
    expect(getQualityRowActionSet(null).showDelete).toBe(true);
  });

  describe('tab Vật tư - thiết bị (md 02–08)', () => {
    const downloadOnly = ['BBKTKT', 'BBKTSL', 'BBKTNQ', 'BBLDVH', 'BBLM_VT', 'BBBGM_VT', 'BBTGN_VT', 'BBKTCTCL'];

    it('menu ⋮ chỉ có "Tải xuống" ở mọi trạng thái, không Gửi duyệt / Phê duyệt / Từ chối / Hủy / Nhân bản', () => {
      for (const code of downloadOnly) {
        for (const status of [
          DOCUMENT_APPROVAL_STATUS.draft,
          DOCUMENT_APPROVAL_STATUS.pending,
          DOCUMENT_APPROVAL_STATUS.approved,
          DOCUMENT_APPROVAL_STATUS.rejected,
        ]) {
          const set = getQualityRowActionSet(status, true, true, true, null, code);
          expect(set.menuItems.map((item) => item.action)).toEqual(['download']);
          expect(set.inlineKeys).toEqual([]);
        }
      }
    });

    it('Sửa, Xóa chỉ bản Dự thảo (hoặc chưa có trạng thái)', () => {
      const draft = getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.draft, false, true, false, null, 'BBLM_VT');
      expect(draft.showEdit).toBeTrue();
      expect(draft.showDelete).toBeTrue();
      expect(getQualityRowActionSet(null, false, true, false, null, 'BBLM_VT')).toBe(draft);
      for (const status of [DOCUMENT_APPROVAL_STATUS.pending, DOCUMENT_APPROVAL_STATUS.approved, DOCUMENT_APPROVAL_STATUS.rejected]) {
        const set = getQualityRowActionSet(status, true, true, false, null, 'BBLM_VT');
        expect(set.showEdit).toBeFalse();
        expect(set.showDelete).toBeFalse();
      }
    });

    it('Biên bản đối chiếu các chỉ tiêu chất lượng (md 08): Sửa, Xóa chỉ bản Dự thảo, menu ⋮ chỉ có Tải xuống', () => {
      const draft = getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.draft, false, true, false, null, 'BBKTCTCL');
      expect(draft.showEdit).toBeTrue();
      expect(draft.showDelete).toBeTrue();
      expect(draft.menuItems.map((item) => item.action)).toEqual(['download']);
      const approved = getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.approved, true, true, false, null, 'BBKTCTCL');
      expect(approved.showEdit).toBeFalse();
      expect(approved.showDelete).toBeFalse();
      expect(approved.menuItems.map((item) => item.action)).toEqual(['download']);
    });

    it('bộ nút là hằng cùng tham chiếu (cdtnn-row-actions dựng lại menu khi mảng đổi tham chiếu)', () => {
      const a = getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.approved, true, true, false, null, 'BBKTNQ');
      const b = getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.pending, false, true, true, null, 'BBLDVH');
      expect(a).toBe(b);
      expect(a.menuItems).toBe(b.menuItems);
    });

    it('tab khác (Lương thực, Muối…) giữ bộ nút cũ', () => {
      const set = getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.draft, true, true, false, null, 'BBLM');
      expect(set).toBe(getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.draft, true, true, false, null));
      expect(set.menuItems.some((item) => item.action === 'submit')).toBeTrue();
    });
  });

  describe('Phiếu kiểm tra chất lượng (md 02)', () => {
    it('menu ⋮ chỉ có Tải xuống · Gửi duyệt · Phê duyệt · Từ chối — không Nhân bản, Hủy', () => {
      for (const status of [
        DOCUMENT_APPROVAL_STATUS.draft,
        DOCUMENT_APPROVAL_STATUS.pending,
        DOCUMENT_APPROVAL_STATUS.approved,
      ]) {
        const set = getQualityRowActionSet(status, true, true, true, null, 'PKTCL');
        expect(set.menuItems.every((item) => ['download', 'submit', 'approve', 'reject'].includes(item.action))).toBeTrue();
        expect(set.menuItems.some((item) => ['clone', 'cancel'].includes(item.action))).toBeFalse();
        expect(set.menuItems.some((item) => item.action === 'download')).toBeTrue();
      }
      const draft = getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.draft, true, true, false, null, 'PKTCL');
      expect(draft.menuItems.map((item) => item.action)).toEqual(['submit', 'download']);
      expect(draft.showEdit).toBeTrue();
      expect(draft.showDelete).toBeTrue();
      const pending = getQualityRowActionSet(DOCUMENT_APPROVAL_STATUS.pending, true, true, false, null, 'PKTCL');
      expect(pending.menuItems.map((item) => item.action)).toEqual(['approve', 'reject', 'download']);
      expect(pending.showEdit).toBeFalse();
    });
  });
});
