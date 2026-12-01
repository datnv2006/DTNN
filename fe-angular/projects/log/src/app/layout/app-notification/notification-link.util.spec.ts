import type { Route, Router } from '@angular/router';
import { isOwnRoute, isSafeRelativeLink, resolveNotificationLink } from './notification-link.util';

const config: Route[] = [
  { path: 'auth', children: [] },
  {
    path: '',
    children: [
      { path: 'report', children: [] },
      { path: 'document-dynamic', children: [] },
      { path: '', redirectTo: 'workflow/process-list', pathMatch: 'full' },
    ],
  },
  { path: '**', redirectTo: '' },
];
const router = { config } as unknown as Router;

describe('notification-link.util', () => {
  describe('resolveNotificationLink', () => {
    it('đường dẫn tương đối giữ nguyên', () => {
      expect(resolveNotificationLink('/report/viewer/BC_X?instanceId=45')).toBe('/report/viewer/BC_X?instanceId=45');
    });

    it('URL tuyệt đối cùng origin đổi về đường dẫn tương đối', () => {
      expect(resolveNotificationLink(`${location.origin}/document-dynamic/import/1?mode=view`)).toBe(
        '/document-dynamic/import/1?mode=view',
      );
    });

    it('URL http(s) khác origin (app WEB khác domain) giữ nguyên', () => {
      expect(resolveNotificationLink('https://kho.dtnn.vn/app/document-dynamic/1')).toBe(
        'https://kho.dtnn.vn/app/document-dynamic/1',
      );
    });

    for (const link of [
      '//evil.com',
      'javascript:alert(1)',
      'dtnn://doc/1',
      'https://u:p@evil.com/x',
      'https://a.vn/\\x',
      'https://a.vn/ x',
      '',
      null,
      undefined,
    ]) {
      it(`từ chối ${JSON.stringify(link)}`, () => {
        expect(resolveNotificationLink(link)).toBeNull();
      });
    }
  });

  describe('isSafeRelativeLink', () => {
    it('nhận đường dẫn tương đối', () => {
      expect(isSafeRelativeLink('/document-dynamic/import/123')).toBeTrue();
      expect(isSafeRelativeLink('/report/viewer/BC_X?instanceId=45')).toBeTrue();
    });

    for (const link of ['//evil.com', 'http://x', 'javascript:x', '/a\\b', '/\t/evil.com', '/\n/x', '/ x', '', null, undefined]) {
      it(`từ chối ${JSON.stringify(link)}`, () => {
        expect(isSafeRelativeLink(link)).toBeFalse();
      });
    }
  });

  describe('isOwnRoute', () => {
    it('route cấp 1 của app (kể cả nằm trong layout path rỗng)', () => {
      expect(isOwnRoute('/report/viewer/BC_X?instanceId=45', router)).toBeTrue();
      expect(isOwnRoute('/document-dynamic/import/123', router)).toBeTrue();
      expect(isOwnRoute('/auth#x', router)).toBeTrue();
    });

    it('đoạn lạ ⇒ app khác cùng domain', () => {
      expect(isOwnRoute('/notify/template', router)).toBeFalse();
    });

    it('gốc "/" và route ** không tính là route của app', () => {
      expect(isOwnRoute('/', router)).toBeFalse();
      expect(isOwnRoute('/?a=1', router)).toBeFalse();
    });
  });
});
