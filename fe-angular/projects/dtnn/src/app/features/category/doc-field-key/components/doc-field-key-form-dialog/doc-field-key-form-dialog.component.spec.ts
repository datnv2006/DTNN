import { FormBuilder } from '@angular/forms';
import { TestBed } from '@angular/core/testing';
import { ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of } from 'rxjs';
import { DocFieldKeyService } from '../../services/doc-field-key.service';
import { DocFieldKeyFormDialogComponent } from './doc-field-key-form-dialog.component';

describe('DocFieldKeyFormDialogComponent status', () => {
  let service: jasmine.SpyObj<DocFieldKeyService>;
  let component: DocFieldKeyFormDialogComponent;
  beforeEach(() => {
    service = jasmine.createSpyObj<DocFieldKeyService>('service', ['create', 'update']);
    service.create.and.returnValue(of({ fieldKey: 'TEST_KEY', labelVi: 'Trường thử', dataType: 'STRING', storage: 'ATTR' }));
    TestBed.configureTestingModule({ providers: [
      FormBuilder,
      { provide: DocFieldKeyService, useValue: service },
      { provide: TranslateService, useValue: { instant: (key: string) => key } },
      { provide: DynamicDialogConfig, useValue: { data: { mode: 'add' } } },
      { provide: DynamicDialogRef, useValue: { close: jasmine.createSpy('close') } },
      { provide: ToastService, useValue: { error: jasmine.createSpy('error') } },
    ] });
    component = TestBed.runInInjectionContext(() => new DocFieldKeyFormDialogComponent());
    component.form.patchValue({ fieldKey: 'TEST_KEY', labelVi: 'Trường thử' });
  });
  it('sends inactive status zero without applying the active default', () => {
    component.form.controls.status.setValue(0);
    component.handleSubmit();
    expect(service.create.calls.mostRecent().args[0].status).toBe(0);
  });
  it('uses the active default when status is omitted', () => {
    component.form.controls.status.setValue(null);
    component.handleSubmit();
    expect(service.create.calls.mostRecent().args[0].status).toBe(1);
  });
  it('chuẩn hóa ký tự lạ trong khóa thành dấu gạch dưới', () => {
    component.form.controls.fieldKey.setValue('new qty-x');
    component.handleSubmit();
    expect(service.create.calls.mostRecent().args[0].fieldKey).toBe('NEW_QTY_X');
  });
  it('chặn nguồn thiếu tham chiếu hoặc vượt 2000 byte UTF-8', () => {
    component.ngOnInit();
    component.form.controls.sourceKind.setValue('SQL');
    component.handleSubmit(); expect(service.create).not.toHaveBeenCalled();
    component.form.controls.sourceRef.setValue('ệ'.repeat(700));
    component.handleSubmit(); expect(service.create).not.toHaveBeenCalled();
  });
  it('XREF thiếu vai hoặc hành động thiếu đích thì không gửi API', () => {
    component.form.controls.storage.setValue('XREF');
    component.handleSubmit(); expect(service.create).not.toHaveBeenCalled();
    component.form.patchValue({ storage: 'ATTR', clickAction: 'REF_DOC' });
    component.handleSubmit(); expect(service.create).not.toHaveBeenCalled();
  });
});
