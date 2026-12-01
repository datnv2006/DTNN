import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { SubmitApprovalDialogComponent, type SubmitApprovalDialogData } from './submit-approval-dialog.component';

/** Popup "Hình thức gửi duyệt" theo cấu hình ACTION_POLICY của chứng từ (submitModes / signMethods). */
describe('SubmitApprovalDialogComponent (hình thức theo chứng từ)', () => {
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;

  function create(data: SubmitApprovalDialogData): SubmitApprovalDialogComponent {
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);
    TestBed.configureTestingModule({
      providers: [
        SubmitApprovalDialogComponent,
        { provide: DynamicDialogRef, useValue: dialogRef },
        { provide: DynamicDialogConfig, useValue: { data } },
        { provide: TranslateService, useValue: { instant: (k: string) => k } },
      ],
    });
    return TestBed.inject(SubmitApprovalDialogComponent);
  }

  afterEach(() => TestBed.resetTestingModule());

  it('chỉ còn "Trong hệ thống" ⇒ ẩn nút chọn hình thức', () => {
    const c = create({ submitModes: ['INTERNAL'], signMethods: ['SIM'] });
    expect(c.showModeChoice).toBeFalse();
    expect(c.form.controls.signSubmitMode.value).toBe('INTERNAL');
  });

  it('2 hình thức ⇒ hiện nút chọn', () => {
    expect(create({ submitModes: ['INTERNAL', 'EXTERNAL'], signMethods: ['SIM'] }).showModeChoice).toBeTrue();
  });

  it('không truyền cấu hình ⇒ như cũ (hiện cả 2, không chặn)', () => {
    const legacy = create({ allowFile: true });
    expect(legacy.showInternal && legacy.showExternal && legacy.showModeChoice).toBeTrue();
    expect(legacy.blocked).toBeFalse();
  });

  it('>1 loại chữ ký số ⇒ hiện ô "Loại chữ ký số", chọn sẵn mặc định, gửi kèm signMethod', () => {
    const c = create({ submitModes: ['INTERNAL'], signMethods: ['SIM', 'REMOTE'], defaultSignMethod: 'REMOTE' });
    expect(c.showSignMethod()).toBeTrue();
    expect(c.signMethodOptions.map((o) => o.label)).toEqual(['Ký số SIM', 'Hệ thống ký số']);
    c.handleSubmit();
    expect(dialogRef.close).toHaveBeenCalledWith(
      jasmine.objectContaining({ signSubmitMode: 'INTERNAL', signMethod: 'REMOTE' }),
    );
  });

  it('1 loại chữ ký số ⇒ ẩn ô chọn', () => {
    const c = create({ submitModes: ['INTERNAL'], signMethods: ['SIM'], defaultSignMethod: 'SIM' });
    expect(c.showSignMethod()).toBeFalse();
  });

  it('chỉ còn "Bên ngoài" ⇒ ẩn nút chọn nhưng vẫn bắt buộc Số văn bản + Ngày + tệp', () => {
    const c = create({ allowFile: true, submitModes: ['EXTERNAL'], signMethods: [] });
    expect(c.showModeChoice).toBeFalse();
    expect(c.isExternal()).toBeTrue();
    c.handleSubmit();
    expect(dialogRef.close).not.toHaveBeenCalled();
  });

  it('Bên ngoài ⇒ không gửi signMethod', () => {
    const c = create({ submitModes: ['INTERNAL', 'EXTERNAL'], signMethods: ['SIM', 'REMOTE'], defaultSignMethod: 'SIM' });
    c.form.controls.signSubmitMode.setValue('EXTERNAL');
    c.handleModeChange();
    c.form.patchValue({ extApprovalNo: '12', extApprovalDate: new Date(2026, 9, 27) });
    c.handleSubmit();
    expect(dialogRef.close).toHaveBeenCalledTimes(1);
    const result = dialogRef.close.calls.mostRecent().args[0] as Record<string, unknown>;
    expect('signMethod' in result).toBeFalse();
  });

  it('QLVB + Bên ngoài ⇒ hiện cả 2, chọn sẵn "Gửi Quản lý văn bản", gửi INTERNAL + extSystem (không bắt Số VB/tệp)', () => {
    const c = create({ allowFile: true, submitModes: ['EXT_SYSTEM', 'EXTERNAL'], signMethods: [] });
    expect(c.showModeChoice).toBeTrue();
    expect(c.showExtSystem).toBeTrue();
    expect(c.showExternal).toBeTrue();
    expect(c.showInternal).toBeFalse();
    expect(c.form.controls.signSubmitMode.value).toBe('EXT_SYSTEM');
    expect(c.isExternal()).toBeFalse();
    c.handleSubmit();
    expect(dialogRef.close).toHaveBeenCalledWith(
      jasmine.objectContaining({ signSubmitMode: 'INTERNAL', extSystem: true, file: null }),
    );
  });

  it('QLVB + Bên ngoài, chọn Bên ngoài ⇒ bắt Số VB + Ngày + tệp, gửi EXTERNAL không extSystem', () => {
    const c = create({ allowFile: true, submitModes: ['EXT_SYSTEM', 'EXTERNAL'], signMethods: [] });
    c.form.controls.signSubmitMode.setValue('EXTERNAL');
    c.handleModeChange();
    c.handleSubmit();
    expect(dialogRef.close).not.toHaveBeenCalled();
    c.form.patchValue({ extApprovalNo: '12', extApprovalDate: new Date(2026, 9, 27) });
    c.handleFilesChange([new File(['x'], 'a.pdf')]);
    c.handleSubmit();
    const result = dialogRef.close.calls.mostRecent().args[0] as Record<string, unknown>;
    expect(result['signSubmitMode']).toBe('EXTERNAL');
    expect('extSystem' in result).toBeFalse();
    expect(result['file']).toBeTruthy();
  });

  it('submitModes rỗng ⇒ chặn gửi duyệt, có thông báo', () => {
    const c = create({ submitModes: [], signMethods: [] });
    expect(c.blocked).toBeTrue();
    expect(c.noMethodMessage).toBe('Chứng từ chưa có hình thức ký/duyệt khả dụng, liên hệ quản trị cấu hình.');
    c.handleSubmit();
    expect(dialogRef.close).not.toHaveBeenCalled();
  });
});
