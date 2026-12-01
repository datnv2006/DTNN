import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { SubmitApprovalDialogComponent } from './submit-approval-dialog.component';

/**
 * Hồi quy cho popup "Hình thức gửi duyệt".
 *
 * Lỗi gốc (đo trên DEV 18/09): `isExternal` là `computed()` đọc `FormControl.value` — không phải
 * signal nên không bao giờ tính lại, khối `@if (isExternal())` không hiện, 3 trường bắt buộc của
 * nhánh "Gửi duyệt bên ngoài" biến mất và bấm Xác nhận lại gửi duyệt nội bộ.
 */
describe('SubmitApprovalDialogComponent', () => {
  let component: SubmitApprovalDialogComponent;
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;

  beforeEach(() => {
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);
    TestBed.configureTestingModule({
      providers: [
        SubmitApprovalDialogComponent,
        { provide: DynamicDialogRef, useValue: dialogRef },
        { provide: TranslateService, useValue: { instant: (k: string) => k } },
      ],
    });
    component = TestBed.inject(SubmitApprovalDialogComponent);
  });

  it('mặc định là Gửi duyệt trong hệ thống, khối 3 trường bên ngoài ẩn', () => {
    expect(component.form.controls.signSubmitMode.value).toBe('INTERNAL');
    expect(component.isExternal()).toBeFalse();
  });

  it('chọn Bên ngoài thì isExternal() thành true — khối 3 trường mới hiện được', () => {
    component.form.controls.signSubmitMode.setValue('EXTERNAL');
    component.handleModeChange();

    expect(component.isExternal()).toBeTrue();
  });

  it('chọn Bên ngoài thì Số văn bản + Ngày phê duyệt trở thành bắt buộc', () => {
    component.form.controls.signSubmitMode.setValue('EXTERNAL');
    component.handleModeChange();

    expect(component.form.controls.extApprovalNo.hasError('required')).toBeTrue();
    expect(component.form.controls.extApprovalDate.hasError('required')).toBeTrue();
    expect(component.form.invalid).toBeTrue();
  });

  it('thiếu 2 trường bắt buộc thì KHÔNG đóng popup', () => {
    component.form.controls.signSubmitMode.setValue('EXTERNAL');
    component.handleModeChange();

    component.handleSubmit();

    expect(dialogRef.close).not.toHaveBeenCalled();
  });

  it('điền đủ thì trả về signSubmitMode EXTERNAL kèm số văn bản và ngày', () => {
    component.form.controls.signSubmitMode.setValue('EXTERNAL');
    component.handleModeChange();
    component.form.controls.extApprovalNo.setValue('  123/QD-DTNN  ');
    component.form.controls.extApprovalDate.setValue(new Date(2026, 8, 18));

    component.handleSubmit();

    expect(dialogRef.close).toHaveBeenCalledWith(
      jasmine.objectContaining({ signSubmitMode: 'EXTERNAL', extApprovalNo: '123/QD-DTNN' }),
    );
  });

  it('quay lại Trong hệ thống thì xóa dữ liệu đã nhập và bỏ bắt buộc', () => {
    component.form.controls.signSubmitMode.setValue('EXTERNAL');
    component.handleModeChange();
    component.form.controls.extApprovalNo.setValue('123/QD-DTNN');

    component.form.controls.signSubmitMode.setValue('INTERNAL');
    component.handleModeChange();

    expect(component.isExternal()).toBeFalse();
    expect(component.form.controls.extApprovalNo.value).toBe('');
    expect(component.form.controls.extApprovalDate.value).toBeNull();
    expect(component.form.valid).toBeTrue();
  });
});

/**
 * Gửi duyệt bên ngoài khi màn gọi cho tải tệp (`allowFile`): Số văn bản · Ngày phê duyệt · Tải lên đều bắt buộc, thiếu trường
 * nào báo lỗi ngay tại trường đó và không đóng popup (xuat-hang tài liệu BA — popup Hình thức gửi duyệt).
 */
describe('SubmitApprovalDialogComponent (allowFile)', () => {
  let component: SubmitApprovalDialogComponent;
  let dialogRef: jasmine.SpyObj<DynamicDialogRef>;

  const external = (): void => {
    component.form.controls.signSubmitMode.setValue('EXTERNAL');
    component.handleModeChange();
    component.form.controls.extApprovalNo.setValue('123/QD-DTNN');
    component.form.controls.extApprovalDate.setValue(new Date(2026, 8, 18));
  };

  beforeEach(() => {
    dialogRef = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);
    TestBed.configureTestingModule({
      providers: [
        SubmitApprovalDialogComponent,
        { provide: DynamicDialogRef, useValue: dialogRef },
        { provide: DynamicDialogConfig, useValue: { data: { allowFile: true } } },
        { provide: TranslateService, useValue: { instant: (k: string) => k } },
      ],
    });
    component = TestBed.inject(SubmitApprovalDialogComponent);
  });

  it('đủ số văn bản + ngày nhưng chưa chọn tệp: báo lỗi ở ô Tải lên và KHÔNG đóng popup', () => {
    external();

    component.handleSubmit();

    expect(component.fileError()).toBeTrue();
    expect(dialogRef.close).not.toHaveBeenCalled();
  });

  it('chọn tệp thì xoá lỗi và Xác nhận trả về kèm tệp', () => {
    external();
    component.handleSubmit();
    const file = new File(['x'], 'qd.pdf', { type: 'application/pdf' });

    component.handleFilesChange([file]);
    expect(component.fileError()).toBeFalse();
    expect(component.fileList()).toEqual([file]);
    component.handleSubmit();

    expect(dialogRef.close).toHaveBeenCalledWith(jasmine.objectContaining({ signSubmitMode: 'EXTERNAL', file }));
  });

  it('gửi duyệt trong hệ thống không đòi tệp', () => {
    component.handleSubmit();

    expect(component.fileError()).toBeFalse();
    expect(dialogRef.close).toHaveBeenCalledWith(jasmine.objectContaining({ signSubmitMode: 'INTERNAL', file: null }));
  });
});
