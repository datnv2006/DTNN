import { signal, WritableSignal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { RiceReceiptFacade } from '../../rice-receipt.facade';
import { RiceReceiptListComponent } from './rice-receipt-list.component';
import { RICE_RECEIPT_LIST_COLUMNS } from './rice-receipt-list.const';

describe('RiceReceiptListComponent create dialog', () => {
  const userUnit = {
    value: 121,
    label: 'Chi cục KV I [CCKV1]',
    code: 'CCKV1',
    name: 'Chi cục KV I',
    depth: 0,
    level: 'BRANCH' as const,
  };
  const buildingUnit = {
    value: 29,
    label: 'Kho Đông Anh [CCKVI-DK1-K1]',
    code: 'CCKVI-DK1-K1',
    name: 'Kho Đông Anh',
    depth: 1,
    level: 'BUILDING' as const,
  };
  let facade: jasmine.SpyObj<RiceReceiptFacade> & Record<string, unknown>;
  /** Checkbox nguồn đang check: `null` = không check ô nào. */
  let source: WritableSignal<'SYSTEM' | 'SIGNED' | null>;

  beforeEach(async () => {
    source = signal<'SYSTEM' | 'SIGNED' | null>(null);
    facade = jasmine.createSpyObj<RiceReceiptFacade>(
      'RiceReceiptFacade',
      [
        'defaultCriteria',
        'levelsFrom',
        'init',
        'destroy',
        'startCreate',
        'notifyBuildingCannotCreate',
        'rejectReport',
        'cancelReport',
        'clearSource',
        'loadAll',
      ],
      {
        userUnit: signal(userUnit),
        units: signal([userUnit, buildingUnit]),
        createEnabled: signal(true),
        source,
        periodOptions: signal([{ value: 'N', label: 'Năm' }]),
        statusOptions: signal([]),
        batchOptions: signal([{ value: 'CUSTOM-CODE', label: 'Đợt theo danh mục' }]),
      },
    ) as jasmine.SpyObj<RiceReceiptFacade> & Record<string, unknown>;
    facade.defaultCriteria.and.returnValue({
      orgId: userUnit.value,
      orgLevel: null,
      year: new Date().getFullYear() - 1,
      batch: null,
      approvalStatus: null,
    });
    // Như facade thật: từ cấp của Đơn vị trở xuống đến Kho.
    facade.levelsFrom.and.callFake((level) =>
      level === 'BUILDING' ? ['BUILDING'] : level === 'BRANCH' ? ['BRANCH', 'SITE', 'BUILDING'] : [],
    );

    await TestBed.configureTestingModule({
      imports: [RiceReceiptListComponent],
      providers: [
        { provide: RiceReceiptFacade, useValue: facade },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    })
      .overrideComponent(RiceReceiptListComponent, { set: { template: '' } })
      .compileComponents();
  });

  it('keeps organization fixed and exposes only year and batch in the create form', () => {
    const fixture = TestBed.createComponent(RiceReceiptListComponent);
    fixture.detectChanges();
    const component = fixture.componentInstance;

    component.handleOpenCreate();

    expect(Object.keys(component.createForm.controls)).toEqual(['periodType', 'year', 'batch']);
    expect(component.createForm.controls.periodType.value).toBe('N');
    expect(component.createForm.controls.year.value?.getFullYear()).toBe(new Date().getFullYear() - 1);
    expect(component.createForm.controls.batch.value).toBeNull();
    expect(component.createDialogVisible()).toBeTrue();
  });

  it('submits the account organization and no selectable organization level', () => {
    const fixture = TestBed.createComponent(RiceReceiptListComponent);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.createForm.setValue({ periodType: 'N', year: new Date(2025, 0, 1), batch: 'CUSTOM-CODE' });

    component.handleStartCreate();

    expect(facade.startCreate).toHaveBeenCalledWith(
      { orgId: 121, orgLevel: null, year: 2025, batch: 'CUSTOM-CODE', approvalStatus: null },
      jasmine.any(Function),
    );
  });

  // AC-097 (FR-006a): Đơn vị đang chọn là Kho thì nút Lập báo cáo vẫn enable, bấm vào chỉ hiện thông báo.
  it('keeps Lập báo cáo enabled while the selected organization is a building', () => {
    const fixture = TestBed.createComponent(RiceReceiptListComponent);
    fixture.detectChanges();
    const component = fixture.componentInstance;

    component.filterForm.controls.orgId.setValue(buildingUnit.value);

    expect(component.createEnabled()).toBeTrue();
  });

  it('shows the building notice instead of the create dialog while the selected organization is a building', () => {
    const fixture = TestBed.createComponent(RiceReceiptListComponent);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.filterForm.controls.orgId.setValue(buildingUnit.value);

    component.handleOpenCreate();

    expect(facade.notifyBuildingCannotCreate).toHaveBeenCalled();
    expect(component.createDialogVisible()).toBeFalse();

    component.filterForm.controls.orgId.setValue(userUnit.value);
    component.handleOpenCreate();

    expect(facade.notifyBuildingCannotCreate).toHaveBeenCalledTimes(1);
    expect(component.createDialogVisible()).toBeTrue();
  });

  // FR-066, FR-067: Từ chối theo canReject, icon Hủy ở cột Hành động theo canCancel.
  it('shows Từ chối and Hủy row actions only when the backend allows them and routes them to the facade', () => {
    const component = TestBed.createComponent(RiceReceiptListComponent).componentInstance;
    const base = {
      reportInstanceId: 7, reportCode: 'X', reportConfigCode: 'CLGNK', reportConfigName: null, orgId: 122,
      orgCode: null, orgName: null, periodType: 'N', year: 2025, batch: '2', performerName: null,
      performedAt: null, performerPosition: null,
    };
    const pending = { ...base, approvalStatus: 'PENDING', canReject: true };
    const approved = { ...base, approvalStatus: 'APPROVED', canCancel: true };
    const hidden = { ...base, approvalStatus: 'APPROVED', canReject: false, canCancel: false };

    expect(component.rowMenuItems(pending).map((item) => item.action)).toContain('reject');
    expect(component.rowMenuItems(approved).map((item) => item.action)).toContain('cancel');
    expect(component.rowMenuItems(hidden).map((item) => item.action)).not.toContain('reject');
    expect(component.rowMenuItems(hidden).map((item) => item.action)).not.toContain('cancel');

    component.handleRowAction('reject', pending);
    component.handleRowAction('cancel', approved);
    expect(facade.rejectReport).toHaveBeenCalledWith(pending);
    expect(facade.cancelReport).toHaveBeenCalledWith(approved);
  });

  // BA chung "Quy tắc khi check Xuất dữ liệu hệ thống / đã ký": Cấp đơn vị không có Tất cả, mặc định cấp của Đơn
  // vị đang chọn; BA riêng CLGNK: ô bị khóa (vẫn hiển thị). Bỏ check thì trả lại giá trị trước khi check.
  // AC-004: đang chọn một cấp cụ thể thì check checkbox vẫn giữ nguyên cấp đó (BA riêng: giữ nguyên giá trị).
  it('keeps a specific unit level when an export checkbox is checked', () => {
    const fixture = TestBed.createComponent(RiceReceiptListComponent);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.filterForm.controls.orgLevel.setValue('SITE');

    source.set('SYSTEM');
    fixture.detectChanges();
    expect(component.filterForm.controls.orgLevel.value).toBe('SITE');

    source.set(null);
    fixture.detectChanges();
    expect(component.filterForm.controls.orgLevel.value).toBe('SITE');
  });

  it('shows the selected unit level without "Tất cả" while an export checkbox is checked', () => {
    const fixture = TestBed.createComponent(RiceReceiptListComponent);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    const level = component.filterForm.controls.orgLevel;
    expect(level.value).toBeNull();
    expect(component.levelClearable()).toBeTrue();

    source.set('SYSTEM');
    fixture.detectChanges();
    expect(level.value).toBe('BRANCH');
    expect(component.levelClearable()).toBeFalse();

    component.filterForm.controls.orgId.setValue(buildingUnit.value);
    fixture.detectChanges();
    expect(level.value).toBe('BUILDING');

    component.filterForm.controls.orgId.setValue(userUnit.value);
    source.set('SIGNED');
    fixture.detectChanges();
    expect(level.value).toBe('BRANCH');

    source.set(null);
    fixture.detectChanges();
    expect(level.value).toBeNull();
    expect(component.levelClearable()).toBeTrue();
  });

  // Lỗi thật trên app: cmm-select đọc props() (có disabled theo checkbox) trong writeValue lúc form reset, nên effect
  // điền mặc định vô tình theo dõi checkbox — tick checkbox là cả form bị reset (mất Đợt nhập, mất Cấp đơn vị).
  it('ticking an export checkbox keeps the chosen batch and shows the unit level', () => {
    const fixture = TestBed.createComponent(RiceReceiptListComponent);
    const component = fixture.componentInstance;
    // Giống writeValue của cmm-select: form gọi thẳng callback model→view, trong đó đọc signal phụ thuộc checkbox.
    component.filterForm.controls.batch.registerOnChange(() => source());
    fixture.detectChanges();
    component.filterForm.controls.batch.setValue('CUSTOM-CODE');

    source.set('SIGNED');
    fixture.detectChanges();

    expect(component.filterForm.controls.batch.value).toBe('CUSTOM-CODE');
    expect(component.filterForm.controls.orgLevel.value).toBe('BRANCH');
  });

  it('Làm mới while an export checkbox is checked returns the unit level to "Tất cả"', () => {
    facade.clearSource.and.callFake(() => source.set(null));
    const fixture = TestBed.createComponent(RiceReceiptListComponent);
    fixture.detectChanges();
    const component = fixture.componentInstance;
    component.filterForm.controls.orgLevel.setValue('SITE');
    source.set('SYSTEM');
    fixture.detectChanges();

    component.handleReset();
    fixture.detectChanges();

    expect(component.filterForm.controls.orgLevel.value).toBeNull();
  });

  it('uses active inbound batches supplied by the shared domain catalog', () => {
    const component = TestBed.createComponent(RiceReceiptListComponent).componentInstance;
    expect(component.batchOptions()).toEqual([{ value: 'CUSTOM-CODE', label: 'Đợt theo danh mục' }]);
  });
});

describe('RICE_RECEIPT_LIST_COLUMNS', () => {
  it('đặt cột Lý do hủy/từ chối ngay sau Trạng thái và trước Hành động (BA cột 10)', () => {
    const template = {} as never;
    const fields = RICE_RECEIPT_LIST_COLUMNS(template, template, template, template, template, template, template)[0]
      .map((column) => column.field);

    expect(fields.slice(-3)).toEqual(['approvalStatus', 'reason', '']);
  });
});
