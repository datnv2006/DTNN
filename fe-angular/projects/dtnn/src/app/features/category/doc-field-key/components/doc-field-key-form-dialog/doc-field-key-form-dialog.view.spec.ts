import { TestBed } from '@angular/core/testing';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ToastService } from '@cdtnn-core/ui';
import { TranslateModule } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of } from 'rxjs';
import { DocFieldKeyService } from '../../services/doc-field-key.service';
import { DocFieldKeyFormDialogComponent } from './doc-field-key-form-dialog.component';

describe('Popup từ điển trường — giao diện', () => {
  async function render(status: number) {
    await TestBed.configureTestingModule({
      imports: [DocFieldKeyFormDialogComponent, NoopAnimationsModule, TranslateModule.forRoot()],
      providers: [
        { provide: DocFieldKeyService, useValue: { getUsedBy: () => of([
          { docTypeId: 2, docTypeCode: 'PNK', docTypeName: 'Phiếu nhập', inHeader: true, gridKeys: ['GOODS'] },
        ]) } },
        { provide: DynamicDialogRef, useValue: { close: jasmine.createSpy('close') } },
        { provide: DynamicDialogConfig, useValue: { data: { mode: 'edit', editData: {
          docFieldKeyId: 1, fieldKey: 'QTY', labelVi: 'Lượng', dataType: 'NUMBER', storage: 'ATTR', status,
        } } } },
        { provide: ToastService, useValue: { error: jasmine.createSpy('error') } },
      ],
    }).compileComponents();
    const fixture = TestBed.createComponent(DocFieldKeyFormDialogComponent); fixture.detectChanges();
    return fixture;
  }
  it('bản ghi hết hiệu lực chỉ xem và vẫn hiển thị nơi dùng', async () => {
    const fixture = await render(0);
    expect(fixture.nativeElement.querySelector('button[type="submit"]')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('PNK');
    expect(fixture.nativeElement.querySelectorAll('.doc-field-key-form-dialog__chip')).toHaveSize(2);
  });
  it('khóa đang dùng chỉ đọc; chọn SQL hiện textarea tham chiếu bắt buộc', async () => {
    const fixture = await render(1);
    expect(fixture.nativeElement.querySelector('#dfk-field-key').readOnly).toBeTrue();
    fixture.componentInstance.form.controls.sourceKind.setValue('SQL'); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('textarea#dfk-source-ref')).not.toBeNull();
    expect(fixture.componentInstance.form.controls.sourceRef.hasError('required')).toBeTrue();
  });
});
