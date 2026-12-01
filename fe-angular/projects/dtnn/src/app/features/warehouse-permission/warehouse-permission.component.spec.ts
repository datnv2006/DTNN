import { HttpErrorResponse } from '@angular/common/http';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { fakeAsync, TestBed, tick } from '@angular/core/testing';
import { CmmCheckboxComponent, ToastService } from '@cdtnn-core/ui';
import { provideCdtnnTheme } from '@cdtnn-core/theme';
import { MessageService } from 'primeng/api';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import vi from '../../../../public/translate/vi.json';
import en from '../../../../public/translate/en.json';
import { PermissionService } from '@core/services/permission.service';
import { SilentHttpError } from '@core/silent-error.interceptor';
import { of, Subject, throwError } from 'rxjs';
import { WarehousePermissionComponent } from './warehouse-permission.component';
import type { PermissionWarehouseNode, WarehouseAssignment, WarehousePermissionPanel, WarehousePermissionUserPage } from './warehouse-permission.dto';
import { WarehousePermissionService } from './warehouse-permission.service';

describe('WarehousePermissionComponent', () => {
  let service: jasmine.SpyObj<WarehousePermissionService>;
  let toast: jasmine.SpyObj<ToastService>;
  let component: WarehousePermissionComponent;
  let translate: TranslateService;
  const user = { userId: 'uuid-an', employeeCode: 'CB001', username: 'an', fullName: 'Nguyễn Văn An', orgUnitName: 'Chi cục I', positionName: 'Thủ kho', active: true };
  const assignment: WarehouseAssignment = { id: 1, userId: user.userId, warehouseId: 1, user, canView: true, canEdit: true, status: 1, createdBy: 'admin', createdAt: '2026-10-23T10:30:00', updatedBy: null, updatedAt: null };
  const panel: WarehousePermissionPanel = { direct: [assignment], effective: [] };
  const tree: PermissionWarehouseNode[] = [{ id: 1, code: 'CUC', name: 'Cục', whLevel: 'DEPT', parentId: null, status: 1, assignedCount: 1, children: [
    { id: 2, code: 'CC', name: 'Chi cục', whLevel: 'BRANCH', parentId: 1, status: 1, assignedCount: 0, children: [] },
  ] }];
  beforeEach(() => {
    service = jasmine.createSpyObj<WarehousePermissionService>('WarehousePermissionService', ['tree', 'panel', 'users', 'add', 'update', 'remove']);
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error']);
    service.tree.and.returnValue(of(tree));
    service.panel.and.returnValue(of(panel));
    service.users.and.returnValue(of({ content: [user], totalElements: 1, page: 1, size: 20 }));
    TestBed.configureTestingModule({ imports: [WarehousePermissionComponent, TranslateModule.forRoot()], providers: [
      provideNoopAnimations(), provideCdtnnTheme('dtnn_v1'), MessageService, { provide: WarehousePermissionService, useValue: service },
      { provide: ToastService, useValue: toast }, { provide: PermissionService, useValue: { hasPermission: () => true } },
    ] });
    translate = TestBed.inject(TranslateService);
    translate.setTranslation('vi', vi);
    translate.setTranslation('en', en);
    translate.use('vi');
    component = TestBed.runInInjectionContext(() => new WarehousePermissionComponent());
    component.ngOnInit();
  });
  it('fits the assignment table without horizontal scroll, with cell borders and the prototype header colour', () => {
    const longUser = { ...user, userId: 'uuid-long', employeeCode: 'demo.thanhvien.cuc', fullName: 'Demo - Thành viên đoàn kiểm tra', orgUnitName: 'Chi cục DTNN khu vực test' };
    service.panel.and.returnValue(of({ direct: [assignment, { ...assignment, id: 2, userId: longUser.userId, user: longUser, createdBy: 'hanx4-seed-261012' }], effective: [] }));
    const fixture = TestBed.createComponent(WarehousePermissionComponent);
    const host: HTMLElement = fixture.nativeElement;
    document.body.appendChild(host);
    let table!: HTMLElement;
    for (const width of ['1000px', '820px']) {
      host.style.width = width;
      fixture.detectChanges();
      table = host.querySelector<HTMLElement>('.assignment-table')!;
      const body = host.querySelector<HTMLElement>('.assignment-body')!;
      const container = table.querySelector<HTMLElement>('.p-datatable-table-container')!;
      expect(container.scrollWidth).withContext(width).toBeLessThanOrEqual(container.clientWidth);
      expect(table.querySelector<HTMLElement>('table')!.offsetWidth).withContext(width).toBeLessThanOrEqual(body.clientWidth);
    }
    // Header giữ màu chuẩn của cdtnn-table (QC 29/10), màn này không ép nền xám riêng
    const th = getComputedStyle(table.querySelector('th')!);
    expect(th.backgroundColor).not.toBe('rgb(243, 244, 245)');
    const td = getComputedStyle(table.querySelector('tbody td')!);
    expect(td.borderLeftStyle).toBe('solid');
    expect(td.borderRightStyle).toBe('solid');
    expect(td.borderLeftColor).toBe('rgb(240, 240, 240)');
    fixture.destroy();
    host.remove();
  });
  it('shows the prototype empty block instead of an empty assignment table', () => {
    service.panel.and.returnValue(of({ direct: [], effective: [] }));
    const fixture = TestBed.createComponent(WarehousePermissionComponent);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    expect(element.querySelectorAll('cdtnn-table')).toHaveSize(0);
    const empty = element.querySelector('.assignment-body .empty');
    expect(empty?.querySelector('.pi-user-minus')).not.toBeNull();
    expect(empty?.textContent).toContain(vi.warehousePermission.emptyDirect);
    expect(empty?.textContent).toContain(vi.warehousePermission.emptyDirectHint);
    fixture.destroy();
  });
  it('renders the actual warehouse tree and direct rights', () => {
    const fixture = TestBed.createComponent(WarehousePermissionComponent);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    expect(element.textContent).toContain('Phân quyền kho');
    expect(element.textContent).toContain('Nguyễn Văn An');
    expect(element.querySelectorAll('cmm-tree [role="treeitem"]')).toHaveSize(2);
    expect(element.querySelectorAll('cdtnn-table')).toHaveSize(1);
    expect(Array.from(element.querySelectorAll('cdtnn-table th'), (header) => header.textContent?.trim())).toEqual([
      vi.warehousePermission.employee, vi.warehousePermission.fullName, vi.warehousePermission.organization,
      vi.warehousePermission.view, vi.warehousePermission.modify, vi.warehousePermission.status,
      vi.warehousePermission.createdAt, vi.warehousePermission.createdBy, vi.warehousePermission.remove,
    ]);
    const cells = element.querySelectorAll('cdtnn-table tbody tr td');
    expect(cells[0].textContent?.trim()).toBe('CB001');
    expect(cells[1].textContent?.trim()).toBe('Nguyễn Văn An');
    expect(cells[5].textContent?.trim()).toBe(vi.warehousePermission.active);
    expect(cells[6].textContent?.trim()).toBe('23/10/2026');
    expect(cells[7].textContent?.trim()).toBe('admin');
    expect(element.querySelector('input[aria-label="Quyền Tác động của Nguyễn Văn An"]')).not.toBeNull();
    fixture.destroy();
  });
  it('shows the level icon, level badge and a plain inheritance note under the title like the prototype', () => {
    const fixture = TestBed.createComponent(WarehousePermissionComponent);
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    expect(element.querySelector('.assignment-title .level-icon')?.classList).toContain('pi-building-columns');
    expect(element.querySelector('.assignment-title .cap-badge')?.textContent?.trim()).toBe('Cục · CUC');
    expect(element.querySelector('.assignment-note')?.textContent).toContain(vi.warehousePermission.inheritNote);
    expect(element.querySelector('.assignment-note .pi-info-circle')).not.toBeNull();
    expect(element.querySelector('.inherit-note, .section-title')).toBeNull();
    expect(element.querySelector('.assignments h2 .pi-shield')).not.toBeNull();
    fixture.destroy();
  });
  it('updates headers, rights, accessibility labels and an existing error when switching languages', () => {
    const fixture = TestBed.createComponent(WarehousePermissionComponent);
    fixture.detectChanges();
    fixture.componentInstance.treeError.set('warehousePermission.treeLoadFailed');
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    expect(element.querySelector('h1')?.textContent).toBe(vi.warehousePermission.title);
    expect(element.querySelector('[role="alert"]')?.textContent).toContain(vi.warehousePermission.treeLoadFailed);
    translate.use('en');
    fixture.detectChanges();
    expect(element.querySelector('h1')?.textContent).toBe(en.warehousePermission.title);
    expect(element.querySelector('cdtnn-table th')?.textContent).toContain(en.warehousePermission.employee);
    const headers = element.querySelectorAll('cdtnn-table th');
    expect(headers[5].textContent).toContain(en.warehousePermission.status);
    expect(headers[6].textContent).toContain(en.warehousePermission.createdAt);
    expect(headers[7].textContent).toContain(en.warehousePermission.createdBy);
    expect(element.querySelector('.status-toggle')?.textContent).toContain(en.warehousePermission.active);
    expect(element.querySelector('[role="alert"]')?.textContent).toContain(en.warehousePermission.treeLoadFailed);
    expect(element.querySelector('input[aria-label="View permission for Nguyễn Văn An"]')).not.toBeNull();
    expect(element.textContent).toContain(user.fullName);
    translate.use('vi');
    fixture.detectChanges();
    expect(element.querySelector('cdtnn-table th')?.textContent).toContain(vi.warehousePermission.employee);
    fixture.destroy();
  });
  it('translates open dialogs and interpolates user and warehouse names without rendering HTML', fakeAsync(() => {
    const fixture = TestBed.createComponent(WarehousePermissionComponent);
    fixture.detectChanges();
    fixture.componentInstance.openPicker();
    tick(250);
    fixture.componentInstance.pickerSelected.set(new Set(['uuid-new']));
    fixture.detectChanges();
    translate.use('en');
    fixture.detectChanges();
    const element: HTMLElement = fixture.nativeElement;
    expect(element.querySelector('.p-dialog-title')?.textContent).toBe('Add users — Cục');
    expect(element.querySelector('.selected-count, .picker-pagination, custom-cdtnn-paginator')).toBeNull();
    expect(element.querySelector('input[aria-label="Select Nguyễn Văn An"]')).not.toBeNull();
    expect(element.querySelector<HTMLInputElement>('#warehouse-user-search')?.placeholder).toBe(en.warehousePermission.searchPlaceholder);
    fixture.destroy();
    tick();
    const removeFixture = TestBed.createComponent(WarehousePermissionComponent);
    removeFixture.detectChanges();
    removeFixture.componentInstance.removeTarget.set({ ...assignment, user: { ...user, fullName: '<b>An</b>' } });
    removeFixture.detectChanges();
    tick();
    removeFixture.detectChanges();
    const text = (removeFixture.nativeElement as HTMLElement).querySelector('.p-dialog-content')
      ?? document.body.querySelector('.p-dialog-content');
    expect(text?.textContent).toContain('Remove permissions for <b>An</b> from this warehouse node?');
    expect(text?.querySelector('b')).toBeNull();
    expect(text?.querySelector('strong')?.textContent).toBe('<b>An</b>');
    removeFixture.destroy();
    tick();
  }));
  it('uses the current language for success messages and selection limits', () => {
    translate.use('en');
    component.pickerSelected.set(new Set(Array.from({ length: 100 }, (_, i) => String(i))));
    component.selectUser({ ...user, userId: 'uuid-new' }, true);
    expect(toast.error).toHaveBeenCalledWith(en.warehousePermission.selectionLimit);
    component.pickerSelected.set(new Set(['uuid-new']));
    service.add.and.returnValue(of(panel));
    component.addUsers();
    expect(toast.success).toHaveBeenCalledWith('Users added to warehouse permissions: 1.');
  });
  it('has matching Vietnamese and English keys and interpolation parameters for both screens', () => {
    for (const namespace of ['warehousePermission', 'stockMovement'] as const) {
      const viEntries = vi[namespace] as Record<string, string>;
      const enEntries = en[namespace] as Record<string, string>;
      expect(Object.keys(viEntries).sort()).toEqual(Object.keys(enEntries).sort());
      for (const key of Object.keys(viEntries)) {
        expect(enEntries[key].trim()).not.toBe('');
        expect(enEntries[key].match(/\{\{\w+\}\}/g) ?? []).toEqual(viEntries[key].match(/\{\{\w+\}\}/g) ?? []);
      }
    }
  });
  it('cancels the old panel request when selecting a different warehouse', () => {
    const first = new Subject<WarehousePermissionPanel>(), second = new Subject<WarehousePermissionPanel>();
    service.panel.and.callFake((id) => id === 1 ? first : second);
    component.selectNode(1);
    component.selectNode(2);
    first.next(panel);
    expect(component.panel().direct).toEqual([]);
    second.next({ direct: [], effective: [] });
    second.complete();
    expect(component.selectedId()).toBe(2);
    expect(component.loadingPanel()).toBeFalse();
  });
  it('clears old assignments and disables adding after a panel load fails', () => {
    service.panel.and.returnValue(throwError(() => new Error('network')));
    component.selectNode(2);
    expect(component.panel().direct).toEqual([]);
    component.openPicker();
    expect(component.pickerOpen()).toBeFalse();
  });
  it('explains missing function permissions for a forbidden tree response without extra toast', () => {
    service.tree.and.returnValue(throwError(() => new SilentHttpError(new HttpErrorResponse({ status: 403 }))));
    component.loadTree();
    expect(translate.instant(component.treeError())).toContain('Tài khoản chưa được cấp quyền');
    expect(translate.instant(component.treeError())).toContain('đăng nhập lại');
    expect(translate.instant(component.treeError())).not.toContain('Hãy thử lại');
    expect(toast.error).not.toHaveBeenCalled();
    expect(component.loadingTree()).toBeFalse();
  });
  it('shows a login instruction for an expired session instead of a loading failure', () => {
    service.panel.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401 })));
    component.selectNode(2);
    expect(translate.instant(component.panelError())).toContain('đã hết hạn');
    expect(component.panel().direct).toEqual([]);
  });
  it('keeps the server validation detail when a save error is wrapped by the silent interceptor', () => {
    service.remove.and.returnValue(throwError(() => new SilentHttpError(new HttpErrorResponse({
      status: 400, error: { detail: 'Bản ghi phân quyền không còn tồn tại.' },
    }))));
    component.removeTarget.set(assignment);
    component.confirmRemove();
    expect(toast.error).toHaveBeenCalledOnceWith('Bản ghi phân quyền không còn tồn tại.');
    expect(component.removeTarget()).toEqual(assignment);
  });
  it('unchecking View sends both rights off and leaves stored UI unchanged on API failure', fakeAsync(() => {
    service.update.and.returnValue(throwError(() => new Error('network')));
    const checkbox = jasmine.createSpyObj<CmmCheckboxComponent>('checkbox', ['writeValue']);
    component.changePermission(assignment, 'canView', false, checkbox);
    tick();
    expect(service.update).toHaveBeenCalledWith(1, { canView: false, canEdit: false, status: 1 });
    expect(checkbox.writeValue).toHaveBeenCalledWith(true);
    expect(component.panel().direct[0].canEdit).toBeTrue();
    expect(component.busy()).toBeFalse();
    expect(toast.error).toHaveBeenCalled();
  }));
  it('enabling Edit also enables View', () => {
    service.update.and.returnValue(of(panel));
    const checkbox = jasmine.createSpyObj<CmmCheckboxComponent>('checkbox', ['writeValue']);
    component.changePermission({ ...assignment, canView: false, canEdit: false }, 'canEdit', true, checkbox);
    expect(service.update).toHaveBeenCalledWith(1, { canView: true, canEdit: true, status: 1 });
  });
  it('keeps selections across searches but blocks already assigned users', fakeAsync(() => {
    component.openPicker(); tick(250);
    component.selectUser(user, true);
    expect(component.pickerSelected().size).toBe(0);
    const another = { ...user, userId: 'uuid-binh', username: 'binh' };
    component.selectUser(another, true);
    component.searchUsers('bình'); tick(250);
    expect(component.pickerSelected().has(another.userId)).toBeTrue();
    expect(service.users).toHaveBeenCalledWith('bình', 1);
    component.closePicker();
  }));
  it('restores the rendered core checkbox while saving and after a failed update', fakeAsync(() => {
    const save = new Subject<WarehousePermissionPanel>();
    service.update.and.returnValue(save);
    const fixture = TestBed.createComponent(WarehousePermissionComponent);
    const render = () => { fixture.detectChanges(); tick(); fixture.detectChanges(); tick(); fixture.detectChanges(); };
    render();
    const input = () => fixture.nativeElement.querySelector('input[aria-label="Quyền Xem của Nguyễn Văn An"]') as HTMLInputElement;
    expect(input().checked).toBeTrue();
    input().click(); render();
    expect(service.update).toHaveBeenCalledWith(1, { canView: false, canEdit: false, status: 1 });
    expect(input().checked).toBeTrue();
    expect(input().disabled).toBeTrue();
    save.error(new Error('network')); render();
    expect(input().checked).toBeTrue(); expect(input().disabled).toBeFalse();
    fixture.destroy();
  }));
  it('shows the saved core checkbox values after a successful update', fakeAsync(() => {
    const save = new Subject<WarehousePermissionPanel>();
    service.update.and.returnValue(save);
    const fixture = TestBed.createComponent(WarehousePermissionComponent);
    const render = () => { fixture.detectChanges(); tick(); fixture.detectChanges(); tick(); fixture.detectChanges(); };
    render();
    const input = (right: string) => fixture.nativeElement.querySelector(`input[aria-label="Quyền ${right} của Nguyễn Văn An"]`) as HTMLInputElement;
    input('Xem').click(); render();
    expect(input('Xem').checked).toBeTrue();
    save.next({ direct: [{ ...assignment, canView: false, canEdit: false }], effective: [] }); save.complete(); render();
    expect(input('Xem').checked).toBeFalse(); expect(input('Tác động').checked).toBeFalse();
    expect(input('Xem').disabled).toBeFalse();
    fixture.destroy();
  }));
  it('appends users when scrolling, preserves selections and stops at the last page', fakeAsync(() => {
    service.users.and.returnValue(of({ content: [user], totalElements: 2, page: 1, size: 1 }));
    component.openPicker(); tick(250);
    const another = { ...user, userId: 'uuid-binh' };
    component.selectUser(another, true);
    service.users.and.returnValue(of({ content: [another], totalElements: 2, page: 2, size: 1 }));
    const scroll = { target: { scrollHeight: 800, scrollTop: 400, clientHeight: 400 } } as unknown as Event;
    component.onPickerScroll(scroll);
    component.onPickerScroll(scroll);
    tick(250);
    expect(service.users).toHaveBeenCalledWith('', 2);
    expect(component.pickerSelected().has(another.userId)).toBeTrue();
    expect(component.pickerUsers()).toEqual([user, another]);
    component.onPickerScroll(scroll); tick(250);
    expect(service.users).toHaveBeenCalledTimes(2);
    component.closePicker();
  }));
  it('retains loaded rows after a scroll error and retries the failed page', fakeAsync(() => {
    service.users.and.returnValue(of({ content: [user], totalElements: 2, page: 1, size: 1 }));
    component.openPicker(); tick(250);
    service.users.and.returnValue(throwError(() => new Error('network')));
    component.loadMoreUsers(); tick(250);
    expect(component.pickerUsers()).toEqual([user]);
    expect(component.pickerPage()).toBe(1);
    expect(component.pickerLoadingMore()).toBeFalse();
    expect(component.pickerError()).not.toBe('');
    const another = { ...user, userId: 'uuid-binh' };
    service.users.and.returnValue(of({ content: [another], totalElements: 2, page: 2, size: 1 }));
    component.retryUsers(); tick(250);
    expect(service.users).toHaveBeenCalledWith('', 2);
    expect(component.pickerUsers()).toEqual([user, another]);
    component.closePicker();
  }));
  it('matches the picker design and warns on an enabled empty selection button without saving', fakeAsync(() => {
    const fixture = TestBed.createComponent(WarehousePermissionComponent);
    fixture.detectChanges();
    fixture.componentInstance.openPicker();
    // Empty selection must give feedback even while the initial search is loading.
    fixture.detectChanges();
    const dialog = (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>('.warehouse-user-picker')!;
    const add = Array.from(dialog.querySelectorAll<HTMLButtonElement>('.p-dialog-footer button'))
      .find((button) => button.textContent?.includes(vi.warehousePermission.addSelected))!;
    expect(add.disabled).toBeFalse();
    add.click();
    expect(toast.error).toHaveBeenCalledOnceWith('Chưa chọn người dùng nào.', undefined,
      { key: 'warehouse-user-picker', life: 4000 });
    expect(service.add).not.toHaveBeenCalled();
    tick(250); fixture.detectChanges();
    expect(dialog.querySelector('.picker > label:not(.sr-only), .picker-pagination, .selected-count, .inherit-help')).toBeNull();
    const search = dialog.querySelector<HTMLInputElement>('#warehouse-user-search')!;
    expect(search.placeholder).toBe(vi.warehousePermission.searchPlaceholder);
    const list = dialog.querySelector<HTMLElement>('.picker-list')!;
    expect(getComputedStyle(list).borderTopStyle).toBe('solid');
    expect(getComputedStyle(list).overflowY).toBe('auto');
    expect(getComputedStyle(dialog.querySelector('.p-dialog-header')!).borderBottomStyle).toBe('solid');
    expect(getComputedStyle(dialog.querySelector('.p-dialog-footer')!).borderTopStyle).toBe('solid');
    const close = dialog.querySelector<HTMLElement>('.p-dialog-close-button')!;
    expect(getComputedStyle(close).backgroundColor).toBe('rgba(0, 0, 0, 0)');
    expect(dialog.querySelector('.p-dialog-footer .pi-check')).not.toBeNull();
    expect(dialog.querySelector('.picker-item.already-assigned input')?.hasAttribute('disabled')).toBeTrue();
    fixture.destroy(); tick();
  }));
  it('cancels the previous user search immediately, including during debounce', fakeAsync(() => {
    const old = new Subject<WarehousePermissionUserPage>();
    service.users.and.returnValue(old);
    component.openPicker(); tick(250);
    component.searchUsers('new');
    old.next({ content: [user], totalElements: 1, page: 1, size: 20 });
    expect(component.pickerUsers()).toEqual([]);
    service.users.and.returnValue(of({ content: [], totalElements: 0, page: 1, size: 20 }));
    tick(250);
    expect(component.pickerLoading()).toBeFalse();
    component.closePicker();
  }));
  it('does not submit add twice while saving and reloads counts after success', fakeAsync(() => {
    const save = new Subject<WarehousePermissionPanel>();
    service.add.and.returnValue(save);
    component.openPicker(); tick(250);
    component.selectUser({ ...user, userId: 'uuid-binh' }, true);
    component.addUsers(); component.addUsers();
    expect(service.add).toHaveBeenCalledTimes(1);
    expect(component.busy()).toBeTrue();
    save.next(panel); save.complete();
    expect(component.pickerOpen()).toBeFalse();
    expect(service.tree).toHaveBeenCalledTimes(2);
    expect(component.busy()).toBeFalse();
  }));
  it('remove waits for confirmation and retains the dialog on failure', () => {
    service.remove.and.returnValue(throwError(() => new Error('network')));
    component.removeTarget.set(assignment);
    expect(service.remove).not.toHaveBeenCalled();
    component.confirmRemove();
    expect(service.remove).toHaveBeenCalledWith(1);
    expect(component.removeTarget()).toEqual(assignment);
    expect(component.busy()).toBeFalse();
  });
});
