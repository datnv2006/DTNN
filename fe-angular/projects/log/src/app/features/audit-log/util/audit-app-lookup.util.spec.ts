import type { AuditClientApp } from '../../audit-client-app/dto/audit-client-app.dto';
import { AUDIT_APP_EMPTY_LABEL, resolveAppName, toAppFilterOptions } from './audit-app-lookup.util';

const app = (appCode: string, appName: string, status = 1): AuditClientApp => ({
  id: 1,
  appCode,
  appName,
  description: null,
  status,
});

describe('audit-app-lookup.util', () => {
  const apps = [app('FPT', 'Dịch vụ nội bộ DTNN'), app('OLD_APP', 'App cũ', 0)];

  it('resolveAppName: có trong danh mục → appName (kể cả app ngừng dùng)', () => {
    expect(resolveAppName(apps, 'FPT')).toBe('Dịch vụ nội bộ DTNN');
    expect(resolveAppName(apps, 'OLD_APP')).toBe('App cũ');
  });

  it('resolveAppName: mã lạ hoặc danh mục chưa nạp → hiện nguyên mã', () => {
    expect(resolveAppName(apps, 'UNKNOWN')).toBe('UNKNOWN');
    expect(resolveAppName([], 'FPT')).toBe('FPT');
  });

  it('resolveAppName: null/rỗng → dấu gạch', () => {
    expect(resolveAppName(apps, null)).toBe(AUDIT_APP_EMPTY_LABEL);
    expect(resolveAppName(apps, undefined)).toBe('—');
    expect(resolveAppName(apps, '')).toBe('—');
  });

  it('toAppFilterOptions: nhãn "appCode - appName", gồm app ngừng dùng', () => {
    expect(toAppFilterOptions(apps)).toEqual([
      { label: 'FPT - Dịch vụ nội bộ DTNN', value: 'FPT' },
      { label: 'OLD_APP - App cũ', value: 'OLD_APP' },
    ]);
  });
});
