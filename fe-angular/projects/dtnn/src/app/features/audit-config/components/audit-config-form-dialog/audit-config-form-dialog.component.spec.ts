import { TestBed } from '@angular/core/testing';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of } from 'rxjs';
import type { AuditConfig } from '../../dto/audit-config.dto';
import { AuditConfigService } from '../../services/audit-config.service';
import { AuditConfigFormDialogComponent } from './audit-config-form-dialog.component';

type UpdateConfig = { onDone: () => void; onCancel?: () => void };

describe('AuditConfigFormDialogComponent (PM-671)', () => {
  const editData: AuditConfig = {
    id: 7,
    entityName: 'ApDomain',
    tableName: 'AP_DOMAIN',
    enabled: 'Y',
    logInsert: 'Y',
    logUpdate: 'Y',
    logDelete: 'N',
  };
  let updateConfig: UpdateConfig | undefined;
  let close: jasmine.Spy;

  const create = (mode: 'ADD' | 'EDIT') => {
    updateConfig = undefined;
    close = jasmine.createSpy('close');
    TestBed.configureTestingModule({
      imports: [AuditConfigFormDialogComponent],
      providers: [
        { provide: AuditConfigService, useValue: { getTables: () => of([]), update: () => of({}), create: () => of({}) } },
        {
          provide: CrudFeedbackService,
          useValue: { confirmUpdate: (c: UpdateConfig) => (updateConfig = c) },
        },
        { provide: DynamicDialogConfig, useValue: { data: { mode, editData: mode === 'EDIT' ? editData : undefined } } },
        { provide: DynamicDialogRef, useValue: { close } },
      ],
    }).overrideTemplate(AuditConfigFormDialogComponent, '');
    const fixture = TestBed.createComponent(AuditConfigFormDialogComponent);
    fixture.detectChanges();
    return fixture.componentInstance;
  };

  it('Tên đối tượng kỹ thuật 256 ký tự: form không hợp lệ, KHÔNG gọi API', () => {
    const cmp = create('EDIT');
    cmp.form.controls.entityName.setValue('a'.repeat(256));
    expect(cmp.form.controls.entityName.hasError('maxlength')).toBeTrue();

    cmp.handleSubmit();
    expect(updateConfig).toBeUndefined();
    expect(cmp.submitting()).toBeFalse();
  });

  it('Tên đối tượng kỹ thuật đúng 255 ký tự: hợp lệ', () => {
    const cmp = create('ADD');
    cmp.form.controls.entityName.setValue('a'.repeat(255));
    expect(cmp.form.controls.entityName.valid).toBeTrue();
  });

  it('Sửa → Lưu mà hộp xác nhận đóng không lưu được (API lỗi / Quay lại): mở khoá Lưu, Hủy, [x]', () => {
    const cmp = create('EDIT');
    cmp.handleSubmit();
    expect(cmp.submitting()).toBeTrue();

    updateConfig!.onCancel!();
    expect(cmp.submitting()).toBeFalse();
    expect(close).not.toHaveBeenCalled();
  });

  it('Sửa → Lưu thành công: đóng popup với dữ liệu mới', () => {
    const cmp = create('EDIT');
    cmp.handleSubmit();
    updateConfig!.onDone();
    expect(cmp.submitting()).toBeFalse();
    expect(close).toHaveBeenCalledWith(jasmine.objectContaining({ id: 7, entityName: 'ApDomain' }));
  });
});
