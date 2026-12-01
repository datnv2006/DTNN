import { TestBed } from '@angular/core/testing';
import { ProcessMenuService } from '@core/services/process-menu.service';
import {
  type ProcessDirection,
  type ProcessGroupOption,
  type ProcessOption,
  ProcessOptionService,
} from '@core/services/process-option.service';
import type { MenuItem, MenuItemProcess } from '@features/menu-item/dto/menu-item.dto';
import { type Observable, of, Subject } from 'rxjs';
import { DocumentDynamicService } from './document-dynamic.service';
import { ProcessContextStore } from './process-context.store';

const opt = (value: string, label: string, hint?: string): ProcessOption => ({
  value,
  label,
  ...(hint ? { hint } : {}),
});

const GROUPS: ProcessGroupOption[] = [
  { value: 'G1', label: 'Nhóm 1', categoryCodes: ['C1'] },
  { value: 'G2', label: 'Nhóm 2', categoryCodes: ['C2', 'C3'] },
];

const proc = (categoryCode: string | null, method: string | null, processKey: string): MenuItemProcess => ({
  menuCode: 'MENU_T',
  categoryCode: categoryCode ?? undefined,
  method: method ?? undefined,
  processKey,
  status: 1,
  sortOrder: 1,
});

const menu = (procs: MenuItemProcess[], moduleCode = 'MOD_OUT'): MenuItem => ({
  id: 1,
  code: 'MENU_T',
  label: 'MENU_T',
  moduleCode,
  sortOrder: 1,
  status: 1,
  procs,
});

class FakeOptions {
  direction: ProcessDirection | null = 'EXPORT';
  groups: ProcessGroupOption[] = GROUPS;
  methodCalls: Array<[string | null | undefined, string | null | undefined]> = [];
  methodsByGroup: Record<string, ProcessOption[]> = {
    G1: [opt('M_A', 'Hình thức A'), opt('M_B', 'Hình thức B', '(lý do 1, lý do 2)')],
    G2: [opt('M_A', 'Hình thức A')],
  };
  pending?: Observable<ProcessOption[]>;

  moduleDirection(): Observable<ProcessDirection | null> {
    return of(this.direction);
  }
  goodsGroups(): Observable<ProcessGroupOption[]> {
    return of(this.groups);
  }
  methodOptions(menuCode?: string | null, groupCode?: string | null): Observable<ProcessOption[]> {
    this.methodCalls.push([menuCode, groupCode]);
    return this.pending ?? of(this.methodsByGroup[groupCode ?? ''] ?? []);
  }
}

describe('ProcessContextStore — ngữ cảnh theo mã menu (AP_DOMAIN)', () => {
  let store: ProcessContextStore;
  let options: FakeOptions;

  const setup = (item: MenuItem | null): void => {
    TestBed.resetTestingModule();
    options = new FakeOptions();
    TestBed.configureTestingModule({
      providers: [
        ProcessContextStore,
        { provide: ProcessOptionService, useValue: options },
        { provide: ProcessMenuService, useValue: { load: () => of(item ? [item] : []), findByCode: () => item } },
        { provide: DocumentDynamicService, useValue: { getFlowDefinition: () => of(null) } },
      ],
    });
    store = TestBed.inject(ProcessContextStore);
  };

  it('chiều lấy từ AP_DOMAIN MODULE_CODE (không suy theo mã phân hệ)', () => {
    setup(menu([proc('G1', 'M_A', 'P1')], 'MOD_BAT_KY'));
    store.init('MENU_T');
    expect(store.direction()).toBe('export');

    setup(menu([proc('G1', 'M_A', 'P1')], 'MOD_BAT_KY'));
    options.direction = 'IMPORT';
    store.init('MENU_T');
    expect(store.direction()).toBe('import');

    setup(menu([proc('G1', 'M_A', 'P1')], 'MOD_BAT_KY'));
    options.direction = null;
    store.init('MENU_T');
    expect(store.direction()).toBeNull();
  });

  it('nạp nhóm hàng + hình thức theo MÃ MENU, chọn mặc định cặp đã có quy trình', () => {
    setup(menu([proc('G2', 'M_A', 'P2')]));
    store.init('MENU_T');
    expect(store.showGoods()).toBeTrue();
    expect(store.showMethod()).toBeTrue();
    expect(store.selectedGoods()).toBe('G2');
    expect(store.selectedMethod()).toBe('M_A');
    expect(store.selectedProc()?.processKey).toBe('P2');
    expect(options.methodCalls).toEqual([['MENU_T', 'G2']]);
  });

  it('selectedCategoryCodes = VALUE của nhóm đang chọn, đổi nhóm là đổi theo', () => {
    setup(menu([proc('G1', 'M_A', 'P1'), proc('G2', 'M_A', 'P2')]));
    store.init('MENU_T');
    expect(store.selectedCategoryCodes()).toEqual(['C1']);
    store.selectGoods('G2');
    expect(store.selectedCategoryCodes()).toEqual(['C2', 'C3']);
    store.selectGoods(null);
    expect(store.selectedCategoryCodes()).toEqual([]);
  });

  it('chú giải hover = DESCRIPTION của chính hình thức; hình thức không có thì không có', () => {
    setup(menu([proc('G1', 'M_A', 'P1')]));
    store.init('MENU_T');
    expect(store.methodHints()).toEqual({ M_B: '(lý do 1, lý do 2)' });
  });

  it('preset là mã GOODS_CATEGORY cũ (?goods=C3) thì quy về nhóm chứa nó', () => {
    setup(menu([proc('G1', 'M_A', 'P1'), proc('G2', 'M_A', 'P2')]));
    store.init('MENU_T', { goods: 'C3' });
    expect(store.selectedGoods()).toBe('G2');
  });

  it('preset hình thức hợp lệ được giữ, không có trong bộ thì bỏ', () => {
    setup(menu([proc('G1', 'M_A', 'P1'), proc('G1', 'M_B', 'P1B')]));
    store.init('MENU_T', { goods: 'G1', method: 'M_B' });
    expect(store.selectedProc()?.processKey).toBe('P1B');
    store.init('MENU_T', { goods: 'G1', method: 'KHONG_CO' });
    expect(store.selectedMethod()).toBe('M_A');
  });

  it('chưa khai nhóm hàng ⇒ ẩn ô Loại hàng, trục = null, khớp dòng NULL × hình thức', () => {
    setup(menu([proc(null, null, 'P_NULL')]));
    options.groups = [];
    store.init('MENU_T');
    expect(store.showGoods()).toBeFalse();
    expect(store.showMethod()).toBeFalse();
    expect(store.selectedGoods()).toBeNull();
    expect(store.selectedMethod()).toBeNull();
    expect(store.selectedProc()?.processKey).toBe('P_NULL');
    expect(store.warning()).not.toContain('CATEGORY_CODE'); // chỉ còn cảnh báo BPMN (fake chưa deploy)
  });

  it('có nhóm nhưng nhóm chưa khai hình thức ⇒ ẩn ô Hình thức, cảnh báo nêu đúng TYPE thiếu', () => {
    setup(menu([proc('G1', 'M_A', 'P1')]));
    options.methodsByGroup['G2'] = [];
    store.init('MENU_T');
    store.selectGoods('G2');
    expect(store.showMethod()).toBeFalse();
    expect(store.warning()).toContain('MENU_T_METHOD_G2');
  });

  it('chưa khai nhóm và chưa map quy trình NULL ⇒ cảnh báo nêu TYPE MENU_T_CATEGORY_CODE', () => {
    setup(menu([proc('G1', 'M_A', 'P1')]));
    options.groups = [];
    store.init('MENU_T');
    expect(store.selectedProc()).toBeNull();
    expect(store.warning()).toContain('MENU_T_CATEGORY_CODE');
  });

  it('cặp chưa map quy trình ⇒ cảnh báo tên mục menu', () => {
    setup(menu([proc('G1', 'M_A', 'P1')]));
    store.init('MENU_T');
    store.selectGoods('G2');
    expect(store.warning()).toContain('G2 × M_A');
    expect(store.warning()).toContain('MENU_T');
  });

  it('không tìm thấy mục menu ⇒ cảnh báo, không nạp lựa chọn', () => {
    setup(null);
    store.init('MENU_T');
    expect(store.menuItem()).toBeNull();
    expect(store.warning()).toContain('MENU_T');
    expect(options.methodCalls).toEqual([]);
  });

  it('Hình thức xếp theo SORT_ORDER của tổ hợp, mặc định chọn hình thức đầu (Nhập theo kế hoạch)', () => {
    setup(
      menu([
        { ...proc('G1', 'M_B', 'P_B'), sortOrder: 1 },
        { ...proc('G1', 'M_A', 'P_A'), sortOrder: 2 },
      ]),
    );
    store.init('MENU_T');
    expect(store.selectedGoods()).toBe('G1');
    expect(store.methodOptions().map((m) => m.value)).toEqual(['M_B', 'M_A']);
    expect(store.selectedMethod()).toBe('M_B');
    expect(store.selectedProc()?.processKey).toBe('P_B');
  });

  it('kết quả hình thức về muộn của nhóm cũ bị bỏ, không đè nhóm mới', () => {
    setup(menu([proc('G1', 'M_A', 'P1'), proc('G2', 'M_A', 'P2')]));
    store.init('MENU_T');
    const late = new Subject<ProcessOption[]>();
    options.pending = late;
    store.selectGoods('G1');
    options.pending = undefined;
    store.selectGoods('G2');
    late.next([opt('M_CU', 'Hình thức cũ')]);
    expect(store.methodOptions().map((m) => m.value)).toEqual(['M_A']);
    expect(store.selectedGoods()).toBe('G2');
  });
});
