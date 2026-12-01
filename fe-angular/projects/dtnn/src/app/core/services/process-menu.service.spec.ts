import { TestBed } from '@angular/core/testing';
import type { MenuItem } from '@features/menu-item/dto/menu-item.dto';
import { of } from 'rxjs';
import { AppHttpApiService } from '../http-api.service';
import { ProcessMenuService } from './process-menu.service';
import { ProcessOptionService } from './process-option.service';

const item = (code: string, moduleCode: string, extra: Partial<MenuItem> = {}): MenuItem =>
  ({ id: 0, code, label: code, moduleCode, sortOrder: 0, status: 1, ...extra }) as MenuItem;
const proc = (status = 1) => ({ processKey: 'K', status }) as NonNullable<MenuItem['procs']>[number];

describe('ProcessMenuService.defaultMenuCode (route cũ không mang mã menu)', () => {
  const setup = (tree: MenuItem[], directions: Record<string, 'IMPORT' | 'EXPORT' | null>): ProcessMenuService => {
    TestBed.configureTestingModule({
      providers: [
        { provide: AppHttpApiService, useValue: { get: () => of(tree) } },
        { provide: ProcessOptionService, useValue: { moduleDirection: (m: string) => of(directions[m] ?? null) } },
      ],
    });
    return TestBed.inject(ProcessMenuService);
  };
  const run = (service: ProcessMenuService, direction: 'IMPORT' | 'EXPORT'): string | null => {
    let got: string | null | undefined;
    service.defaultMenuCode(direction).subscribe((c) => (got = c));
    return got as string | null;
  };

  it('lấy lá đầu tiên theo thứ tự cây có quy trình hiệu lực và phân hệ đúng chiều (chiều từ AP_DOMAIN)', () => {
    const tree = [
      item('NHOM_A', 'MOD_A', {
        children: [
          item('A_AN', 'MOD_A', { status: 0, procs: [proc()] }), // mục ẩn
          item('A_NGUNG', 'MOD_A', { procs: [proc(0)] }), // chỉ có tổ hợp ngừng dùng
          item('A_1', 'MOD_A', { procs: [proc()] }),
        ],
      }),
      item('B_1', 'MOD_B', { procs: [proc()] }),
    ];
    const service = setup(tree, { MOD_A: 'IMPORT', MOD_B: 'EXPORT' });
    expect(run(service, 'IMPORT')).toBe('A_1');
    expect(run(service, 'EXPORT')).toBe('B_1');
  });

  it('không có mục nào đúng chiều, hoặc cây rỗng ⇒ null', () => {
    expect(run(setup([item('C_1', 'MOD_C', { procs: [proc()] })], { MOD_C: null }), 'IMPORT')).toBeNull();
    TestBed.resetTestingModule();
    expect(run(setup([], {}), 'EXPORT')).toBeNull();
  });
});
