import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { provideCdtnnTheme } from '@cdtnn-core/theme';
import { TranslateModule, TranslateService } from '@ngx-translate/core';

import vi from '../../../../../public/translate/vi.json';
import type { WarehouseTreeNode } from '../../quality/shared/services/quality-option.service';
import type { WarehouseSignRoleRow } from './bpmn/sign-role-by-warehouse';
import { WarehouseSignRoleTableComponent } from './warehouse-sign-role-table.component';

describe('WarehouseSignRoleTableComponent', () => {
  let fixture: ComponentFixture<WarehouseSignRoleTableComponent>;
  let component: WarehouseSignRoleTableComponent;
  let emitted: WarehouseSignRoleRow[][];

  const tree: WarehouseTreeNode[] = [
    { id: 1, code: 'CUC', name: 'Cục', whLevel: 'DEPT', parentId: null, children: [
      { id: 2, code: 'CC1', name: 'Chi cục 1', whLevel: 'BRANCH', parentId: 1, children: [] },
    ] },
  ];

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [WarehouseSignRoleTableComponent, TranslateModule.forRoot()],
      providers: [provideNoopAnimations(), provideCdtnnTheme('dtnn_v1')],
    });
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('vi', vi);
    translate.use('vi');
    fixture = TestBed.createComponent(WarehouseSignRoleTableComponent);
    component = fixture.componentInstance;
    emitted = [];
    component.rowsChange.subscribe((r) => emitted.push(r));
    component.warehouseRoots = tree;
    component.roleOptions = [{ value: 'A', label: 'Vai A' }];
    component.scopeOptions = [{ value: '', label: '—' }];
  });

  const text = () => (fixture.nativeElement as HTMLElement).textContent ?? '';
  const rowEls = () => (fixture.nativeElement as HTMLElement).querySelectorAll('.wsr__row');

  it('thêm kho: dòng trống mới, phát mảng mới (không sửa mảng cũ)', () => {
    const original: WarehouseSignRoleRow[] = [{ warehouseId: 1, signRole: 'A', scopeLevel: '' }];
    component.rows = original;
    component.add();
    fixture.detectChanges();
    expect(emitted.at(-1)).toEqual([...original, { warehouseId: null, signRole: '', scopeLevel: '' }]);
    expect(original).toHaveSize(1);
    expect(rowEls()).toHaveSize(2);
  });

  it('xoá dòng đúng chỉ số', () => {
    component.rows = [
      { warehouseId: 1, signRole: 'A', scopeLevel: '' },
      { warehouseId: 2, signRole: 'A', scopeLevel: '' },
    ];
    component.remove(0);
    expect(emitted.at(-1)).toEqual([{ warehouseId: 2, signRole: 'A', scopeLevel: '' }]);
  });

  it('chọn kho trùng kho dòng khác ⇒ hiện lỗi "Kho đã được khai ở dòng khác"', () => {
    component.rows = [
      { warehouseId: 1, signRole: 'A', scopeLevel: '' },
      { warehouseId: null, signRole: 'A', scopeLevel: '' },
    ];
    component.setWarehouse(1, { id: 1, name: 'Cục', level: 'DEPT', path: 'Cục' });
    fixture.detectChanges();
    expect(component.errors()).toEqual([null, 'warehouseDuplicate']);
    expect(text()).toContain('Kho đã được khai ở dòng khác');
  });

  it('dòng mới thiếu kho + vai ⇒ báo kho bắt buộc; xoá chọn kho ⇒ warehouseId null', () => {
    component.rows = [{ warehouseId: 2, signRole: 'A', scopeLevel: '' }];
    component.setWarehouse(0, null);
    fixture.detectChanges();
    expect(emitted.at(-1)?.[0].warehouseId).toBeNull();
    expect(text()).toContain('Vui lòng chọn kho');
  });

  it('đổi vai ký / cấp chỉ đổi dòng đó', () => {
    component.rows = [{ warehouseId: 1, signRole: '', scopeLevel: '' }, { warehouseId: 2, signRole: 'A', scopeLevel: '' }];
    component.patch(0, { signRole: 'A', scopeLevel: 'BRANCH' });
    expect(emitted.at(-1)).toEqual([
      { warehouseId: 1, signRole: 'A', scopeLevel: 'BRANCH' },
      { warehouseId: 2, signRole: 'A', scopeLevel: '' },
    ]);
  });

  it('id không còn trong cây kho ⇒ cảnh báo, không ẩn dòng', () => {
    component.rows = [{ warehouseId: 999, signRole: 'A', scopeLevel: '' }];
    fixture.detectChanges();
    expect(text()).toContain('Kho #999 (không có trong danh mục)');
  });

  it('hiện gợi ý, và ở chế độ Xem không có nút Thêm/Xoá', () => {
    component.rows = [{ warehouseId: 2, signRole: 'A', scopeLevel: '' }];
    component.readOnly = true;
    fixture.detectChanges();
    expect(text()).toContain('Chỉ áp đúng kho đã chọn (không áp kho con).');
    expect(text()).toContain('Chi cục 1');
    expect((fixture.nativeElement as HTMLElement).querySelector('.wsr__add')).toBeNull();
    expect((fixture.nativeElement as HTMLElement).querySelector('.wsr__remove')).toBeNull();
  });
});
