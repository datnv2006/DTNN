import type { MyWorkItem } from '../dto/my-work.dto';
import { myWorkBadges, myWorkLink, relativeTime } from './my-work.util';

describe('my-work.util', () => {
  describe('myWorkLink', () => {
    it('chứng từ xuất mở màn chứng từ chiều export', () => {
      const item: MyWorkItem = { ownerTable: 'DOC_HEADER', ownerId: 535, direction: 'EXPORT' };
      expect(myWorkLink(item)).toEqual({ commands: ['/document-dynamic', 'export', '535'] });
    });

    it('chứng từ mang mã loại chứng từ ⇒ link có ?docCode= để màn chứng từ mở đúng form', () => {
      const item: MyWorkItem = { ownerTable: 'DOC_HEADER', ownerId: 1681, direction: 'IMPORT', docTypeCode: 'PNK' };
      expect(myWorkLink(item)).toEqual({ commands: ['/document-dynamic', 'import', '1681'], queryParams: { docCode: 'PNK' } });
    });

    it('chứng từ NONE / thiếu chiều rơi về import', () => {
      expect(myWorkLink({ ownerTable: 'DOC_HEADER', ownerId: 1, direction: 'NONE' })?.commands[1]).toBe('import');
      expect(myWorkLink({ ownerTable: 'DOC_HEADER', ownerId: 1 })?.commands[1]).toBe('import');
    });

    it('báo cáo mở viewer theo mã cấu hình + instanceId', () => {
      const item: MyWorkItem = { ownerTable: 'REPORT_INSTANCE', ownerId: 12, reportConfigCode: 'BC_CL' };
      expect(myWorkLink(item)).toEqual({ commands: ['/report/viewer', 'BC_CL'], queryParams: { instanceId: 12 } });
    });

    it('báo cáo thiếu mã cấu hình thì không có link', () => {
      expect(myWorkLink({ ownerTable: 'REPORT_INSTANCE', ownerId: 12 })).toBeNull();
    });
  });

  describe('myWorkBadges', () => {
    const now = new Date(2026, 9, 12, 13, 0, 0);
    const base: MyWorkItem = { ownerTable: 'DOC_HEADER', ownerId: 1 };

    it('chờ duyệt: quá hạn ưu tiên hơn sắp hết hạn, luôn kèm Chờ duyệt', () => {
      const overdue = myWorkBadges({ ...base, dueDate: '2026-10-11T08:00:00', dueSoon: true }, true, now);
      expect(overdue.map((b) => b.key)).toEqual(['myWork.badgeOverdue', 'myWork.badgePending']);
      const soon = myWorkBadges({ ...base, dueDate: '2026-10-12T20:00:00', dueSoon: true }, true, now);
      expect(soon.map((b) => b.key)).toEqual(['myWork.badgeDueSoon', 'myWork.badgePending']);
      expect(myWorkBadges(base, true, now)).toEqual([{ status: 'blue', key: 'myWork.badgePending' }]);
    });

    it('đã thực hiện: Từ chối đỏ, còn lại Đã ký xanh lá', () => {
      expect(myWorkBadges({ ...base, signResult: 'REJECTED' }, false, now)).toEqual([
        { status: 'danger', key: 'myWork.badgeRejected' },
      ]);
      expect(myWorkBadges({ ...base, signResult: 'SIGNED' }, false, now)).toEqual([
        { status: 'active', key: 'myWork.badgeSigned' },
      ]);
    });
  });

  describe('relativeTime', () => {
    const now = new Date(2026, 9, 12, 13, 0, 0);

    it('chia theo phút / giờ / ngày', () => {
      expect(relativeTime('2026-10-12T12:59:30', now)).toEqual({ key: 'myWork.time.justNow', count: 0 });
      expect(relativeTime('2026-10-12T12:15:00', now)).toEqual({ key: 'myWork.time.minutes', count: 45 });
      expect(relativeTime('2026-10-12T08:00:00', now)).toEqual({ key: 'myWork.time.hours', count: 5 });
      expect(relativeTime('2026-10-09T13:00:00', now)).toEqual({ key: 'myWork.time.days', count: 3 });
    });

    it('thiếu / hỏng thì null', () => {
      expect(relativeTime(null, now)).toBeNull();
      expect(relativeTime('khong-phai-ngay', now)).toBeNull();
    });
  });
});
