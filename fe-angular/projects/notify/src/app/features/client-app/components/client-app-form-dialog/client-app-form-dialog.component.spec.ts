import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideNoopAnimations } from '@angular/platform-browser/animations';
import { CmmMultiselectComponent, CommonDialogService } from '@cdtnn-core/ui';
import { provideCdtnnTheme } from '@cdtnn-core/theme';
import { TranslateModule } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of } from 'rxjs';
import { CLIENT_APP_STATUS } from '../../constants/client-app.const';
import type { NtfClientApp } from '../../dto/client-app.dto';
import { ClientAppService } from '../../services/client-app.service';
import { ClientAppFormDialogComponent } from './client-app-form-dialog.component';

describe('ClientAppFormDialogComponent — popup Chi tiết (PM-690/691/692)', () => {
  const record = (status: number): NtfClientApp => ({
    id: 3,
    appCode: 'DTNN_NOTIFY_WEB',
    appName: 'Web Quản trị thông báo',
    channelCode: 'WEB',
    baseUrl: 'http://10.15.24.72:8100',
    moduleCodes: ['NOTIFY'],
    status,
  });

  let closeSpy: jasmine.Spy;
  let dialogService: jasmine.SpyObj<CommonDialogService>;

  const create = (status: number, mode: 'view' | 'edit' | 'add' = 'view') => {
    closeSpy = jasmine.createSpy('close');
    dialogService = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    dialogService.openDialog.and.returnValue(of(null));
    TestBed.configureTestingModule({
      imports: [ClientAppFormDialogComponent, TranslateModule.forRoot()],
      providers: [
        provideNoopAnimations(),
        provideCdtnnTheme('dtnn_v1'),
        { provide: ClientAppService, useValue: { create: () => of({}), update: () => of({}) } },
        {
          provide: DynamicDialogConfig,
          useValue: { data: { mode, editData: mode === 'add' ? undefined : record(status), modules: [{ code: 'NOTIFY', name: 'Quản trị thông báo' }] } },
        },
        { provide: DynamicDialogRef, useValue: { close: closeSpy } },
        { provide: CommonDialogService, useValue: dialogService },
      ],
    });
    const fixture = TestBed.createComponent(ClientAppFormDialogComponent);
    fixture.detectChanges();
    return fixture;
  };

  const footerButton = (el: HTMLElement, label: string): HTMLButtonElement | undefined =>
    Array.from(el.querySelectorAll<HTMLButtonElement>('.ntf-client-app-dialog__footer button')).find(
      (b) => b.textContent?.trim() === label,
    );

  const multiOf = (fixture: ReturnType<typeof create>) =>
    fixture.debugElement.query(By.directive(CmmMultiselectComponent)).componentInstance as CmmMultiselectComponent;

  it('PM-690: chế độ Xem khoá ô Phân hệ', () => {
    const fixture = create(CLIENT_APP_STATUS.ACTIVE);
    expect(multiOf(fixture).computedProps().disabled).toBeTrue();
    expect(fixture.nativeElement.querySelector('p-multiselect.p-disabled, .p-multiselect.p-disabled')).not.toBeNull();
    expect(fixture.componentInstance.form.disabled).toBeTrue();
  });

  it('PM-690: chế độ Sửa — ô Phân hệ mở khoá', () => {
    const fixture = create(CLIENT_APP_STATUS.ACTIVE, 'edit');
    expect(multiOf(fixture).computedProps().disabled).toBeFalse();
    expect(fixture.componentInstance.form.controls.moduleCodes.enabled).toBeTrue();
  });

  for (const [label, status] of [['Hiệu lực', CLIENT_APP_STATUS.ACTIVE], ['Hết hiệu lực', CLIENT_APP_STATUS.INACTIVE]] as const) {
    it(`PM-691: Xem bản ghi ${label} — chỉ có nút Đóng (giống ap-domain)`, () => {
      const el = create(status).nativeElement as HTMLElement;
      const labels = Array.from(el.querySelectorAll('.ntf-client-app-dialog__footer button')).map((b) => b.textContent?.trim());
      expect(labels).toEqual(['common.close']);
    });
  }

  it('PM-692: nút Đóng dạng viền (outlined) theo component chuẩn', () => {
    const el = create(CLIENT_APP_STATUS.ACTIVE).nativeElement as HTMLElement;
    expect(footerButton(el, 'common.close')?.classList).toContain('p-button-outlined');
  });

  describe('PM-762: xác nhận thoát khi có thay đổi chưa lưu', () => {
    for (const mode of ['add', 'edit'] as const) {
      it(`${mode}: chưa sửa gì — Hủy đóng luôn, không hỏi`, () => {
        const fixture = create(CLIENT_APP_STATUS.ACTIVE, mode);
        fixture.componentInstance.handleCancel();
        expect(dialogService.openDialog).not.toHaveBeenCalled();
        expect(closeSpy).toHaveBeenCalledWith(null);
      });

      it(`${mode}: đã nhập dữ liệu — Hủy hỏi xác nhận, chưa đóng`, () => {
        const fixture = create(CLIENT_APP_STATUS.ACTIVE, mode);
        fixture.componentInstance.form.controls.appName.setValue('Đổi tên');
        fixture.componentInstance.form.controls.appName.markAsDirty();
        fixture.componentInstance.handleCancel();
        expect(dialogService.openDialog).toHaveBeenCalledTimes(1);
        expect(closeSpy).not.toHaveBeenCalled();
      });
    }

    it('xác nhận thoát — đóng hộp xác nhận rồi đóng form', () => {
      const fixture = create(CLIENT_APP_STATUS.ACTIVE, 'add');
      fixture.componentInstance.form.markAsDirty();
      fixture.componentInstance.handleCancel();
      const cfg = dialogService.openDialog.calls.mostRecent().args[1] as { submitHandler: (ref: unknown) => void };
      const confirmRef = { close: jasmine.createSpy('confirmClose') };
      cfg.submitHandler(confirmRef);
      expect(confirmRef.close).toHaveBeenCalledWith(true);
      expect(closeSpy).toHaveBeenCalledWith(null);
    });

    it('Xem: không bao giờ hỏi', () => {
      const fixture = create(CLIENT_APP_STATUS.ACTIVE, 'view');
      fixture.componentInstance.form.markAsDirty();
      fixture.componentInstance.handleCancel();
      expect(dialogService.openDialog).not.toHaveBeenCalled();
      expect(closeSpy).toHaveBeenCalled();
    });

    it('Lưu xong đóng thẳng dù form dirty', () => {
      const fixture = create(CLIENT_APP_STATUS.ACTIVE, 'edit');
      fixture.componentInstance.form.markAsDirty();
      fixture.componentInstance.handleSubmit();
      expect(dialogService.openDialog).not.toHaveBeenCalled();
      expect(closeSpy).toHaveBeenCalledWith({ record: {} });
    });
  });
});
