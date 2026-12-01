import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, forwardRef, input, model, output } from '@angular/core';
import { type ComponentFixture, fakeAsync, TestBed, tick } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { of, throwError } from 'rxjs';
import type { SignFrame, SignerProfile, SimSignConfig, SimTransaction } from '../../dto/sim-sign.dto';
import { SimSignApiService } from '../../services/sim-sign-api.service';
import { SimSignPageViewComponent } from '../sim-sign-page-view/sim-sign-page-view.component';
import { SimSignPinDialogComponent } from '../sim-sign-pin-dialog/sim-sign-pin-dialog.component';
import { SimSignDialogComponent } from './sim-sign-dialog.component';

/** Thay pdf.js bằng khung giả: spec này chỉ kiểm bố cục / chữ / hành vi của màn ký. */
@Component({
  selector: 'dtnn-sim-sign-page-view',
  standalone: true,
  template: '',
  // `viewChild(SimSignPageViewComponent)` của màn ký tìm theo token này.
  providers: [{ provide: SimSignPageViewComponent, useExisting: forwardRef(() => PageViewStub) }],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
class PageViewStub {
  readonly pdf = input<unknown>();
  readonly page = input<number>();
  readonly suggested = input<unknown>();
  readonly selected = input<unknown>();
  readonly frame = model<SignFrame | null>(null);
  readonly pageCount = output<number>();
  readonly pageChange = output<number>();
  readonly loadFailed = output<string>();
  readonly viewport = () => ({
    width: 600,
    height: 800,
    scale: 1,
    convertToPdfPoint: (x: number, y: number) => [x, 800 - y],
    convertToViewportPoint: (x: number, y: number) => [x, 800 - y],
  });
}

const PROFILE = {
  userId: '1',
  hasPhone: true,
  phoneMasked: '*******321',
  simCertificate: { subject: 'NGUYỄN VĂN A', serial: 's', notAfter: '2027-10-23T08:24:47Z', checkedAt: 'x' },
};
const TEMPLATE = { id: 'tpl', name: 'Mẫu 1', code: null, contentType: 'image/png', width: 270, height: 58, isDefault: true, createdAt: 'x' };
const waiting = (): SimTransaction => ({
  transactionId: 'T1',
  status: 'WAITING_CONFIRM',
  expiresAt: new Date(Date.now() + 300_000).toISOString(),
});

describe('SimSignDialogComponent', () => {
  let api: jasmine.SpyObj<SimSignApiService>;
  let ref: jasmine.SpyObj<DynamicDialogRef>;
  let dialogs: jasmine.SpyObj<CommonDialogService>;
  let toast: jasmine.SpyObj<ToastService>;

  function create(config: SimSignConfig, profile: object = PROFILE): ComponentFixture<SimSignDialogComponent> {
    api = jasmine.createSpyObj<SimSignApiService>('SimSignApiService', [
      'profile', 'document', 'templates', 'templateImage', 'createTransaction', 'transaction', 'cancel', 'findTransactions', 'save', 'checkCertificate',
    ]);
    api.profile.and.returnValue(of(profile as unknown as SignerProfile));
    api.document.and.returnValue(
      of({ tenFile: 'bien-ban.pdf', pdfBase64: 'JVBERg==', viTri: null, sourceSystem: 'DTNN', sourceRef: 'X:1:S' }),
    );
    api.templates.and.returnValue(of({ content: [TEMPLATE], totalElements: 1, totalPages: 1, number: 0, size: 1 }));
    api.templateImage.and.returnValue(throwError(() => new Error('no image')));
    api.createTransaction.and.returnValue(of(waiting()));
    api.transaction.and.returnValue(of(waiting()));
    api.cancel.and.returnValue(of({ transactionId: 'T1', status: 'CANCELLED' }));
    api.save.and.returnValue(of({}));
    ref = jasmine.createSpyObj<DynamicDialogRef>('DynamicDialogRef', ['close']);
    dialogs = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'warn']);
    TestBed.configureTestingModule({
      imports: [SimSignDialogComponent],
      providers: [
        { provide: SimSignApiService, useValue: api },
        { provide: DynamicDialogRef, useValue: ref },
        { provide: DynamicDialogConfig, useValue: { data: { target: { baseUrl: '/b', id: 1 }, config } } },
        { provide: CommonDialogService, useValue: dialogs },
        { provide: ToastService, useValue: toast },
      ],
    }).overrideComponent(SimSignDialogComponent, {
      remove: { imports: [SimSignPageViewComponent] },
      add: { imports: [PageViewStub] },
    });
    const fixture = TestBed.createComponent(SimSignDialogComponent);
    fixture.detectChanges();
    return fixture;
  }

  const text = (f: ComponentFixture<unknown>): string => (f.nativeElement as HTMLElement).textContent ?? '';
  const buttonByLabel = (f: ComponentFixture<unknown>, label: string): HTMLButtonElement | undefined =>
    Array.from((f.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button')).find((b) =>
      (b.textContent ?? '').includes(label),
    );

  it('đầu: "Ký số SIM", ‹ Trang n / N ›; chân: số điện thoại + chứng thư, link kiểm tra, các nút', () => {
    const f = create({ enabled: true, pinOnWeb: false });
    const t = text(f);
    expect(t).toContain('Ký số SIM');
    expect(t).toContain('Trang 1 / 1');
    expect(t).toContain('Số điện thoại ký: *******321 · Chứng thư: NGUYỄN VĂN A, hết hạn 23/10/2027');
    expect(t).toContain('Kiểm tra chứng thư SIM');
    for (const label of ['Chọn chữ ký', 'Thực hiện ký', 'Hủy']) {
      expect(buttonByLabel(f, label)).toBeDefined();
    }
  });

  it('chưa kiểm chứng thư ⇒ "Chứng thư: chưa kiểm tra"', () => {
    const f = create({ enabled: true, pinOnWeb: false }, { ...PROFILE, simCertificate: null });
    expect(text(f)).toContain('Số điện thoại ký: *******321 · Chứng thư: chưa kiểm tra');
  });

  it('hasPhone=false: báo chưa khai báo SIM, khoá "Thực hiện ký"', () => {
    const f = create({ enabled: true, pinOnWeb: false }, { userId: '1', hasPhone: false, phoneMasked: null, simCertificate: null });
    expect(text(f)).toContain('Tài khoản chưa được khai báo số điện thoại SIM ký số. Liên hệ quản trị hệ thống.');
    expect(buttonByLabel(f, 'Thực hiện ký')?.disabled).toBeTrue();
  });

  it('đóng bằng "Hủy" ⇒ outcome cancelled', () => {
    const f = create({ enabled: true, pinOnWeb: false });
    f.componentInstance.handleCancel();
    expect(ref.close).toHaveBeenCalledOnceWith('cancelled');
  });

  describe('Thực hiện ký', () => {
    const ready = (config: SimSignConfig) => {
      const f = create(config);
      f.componentInstance.frame.set({ x: 100, y: 100, w: 200, h: 50 });
      f.detectChanges();
      return f;
    };

    it('pinOnWeb=false: hộp xác nhận hệ thống "Bạn có chắc chắn muốn ký số văn bản này?"; đồng ý mới tạo giao dịch', fakeAsync(() => {
      const f = ready({ enabled: true, pinOnWeb: false });
      dialogs.openDialog.and.returnValue(of(true));
      f.componentInstance.onSign();
      const data = dialogs.openDialog.calls.mostRecent().args[1] as { description: string };
      expect(data.description).toBe('Bạn có chắc chắn muốn ký số văn bản này?');
      expect(api.createTransaction).toHaveBeenCalledTimes(1);
      expect(api.createTransaction.calls.mostRecent().args[3]).toBeUndefined();
      f.componentInstance.flow.ngOnDestroy();
      tick(0);
    }));

    it('pinOnWeb=false: không đồng ý thì không gọi API', () => {
      const f = ready({ enabled: true, pinOnWeb: false });
      dialogs.openDialog.and.returnValue(of(false));
      f.componentInstance.onSign();
      expect(api.createTransaction).not.toHaveBeenCalled();
    });

    it('pinOnWeb=true: popup PIN (không phải hộp xác nhận), PIN đi kèm lời gọi tạo giao dịch', fakeAsync(() => {
      const f = ready({ enabled: true, pinOnWeb: true });
      dialogs.openDialog.and.returnValue(of('4321'));
      f.componentInstance.onSign();
      expect(dialogs.openDialog.calls.mostRecent().args[0]).toBe(SimSignPinDialogComponent);
      expect((dialogs.openDialog.calls.mostRecent().args[1] as { subject: string }).subject).toBe('NGUYỄN VĂN A');
      expect(api.createTransaction.calls.mostRecent().args[3]).toBe('4321');
      f.componentInstance.flow.ngOnDestroy();
      tick(0);
    }));

    it('pinOnWeb=true: đóng popup PIN (null) thì không gọi API', () => {
      const f = ready({ enabled: true, pinOnWeb: true });
      dialogs.openDialog.and.returnValue(of(null));
      f.componentInstance.onSign();
      expect(api.createTransaction).not.toHaveBeenCalled();
    });

    it('chưa chọn mẫu ⇒ "Bạn chưa chọn chữ ký số" và không mở hộp nào', () => {
      const f = ready({ enabled: true, pinOnWeb: false });
      f.componentInstance.flow.chooseTemplate(null);
      f.componentInstance.onSign();
      f.detectChanges();
      expect(text(f)).toContain('Bạn chưa chọn chữ ký số');
      expect(dialogs.openDialog).not.toHaveBeenCalled();
    });
  });

  describe('hộp chờ', () => {
    const wait = (config: SimSignConfig) => {
      const f = create(config);
      f.componentInstance.frame.set({ x: 100, y: 100, w: 200, h: 50 });
      dialogs.openDialog.and.returnValue(of(config.pinOnWeb ? '1' : true));
      f.componentInstance.onSign();
      f.detectChanges();
      return f;
    };

    it('bên thứ 3: nhắc xác nhận trên điện thoại + tên tài liệu + đếm ngược + nút huỷ', fakeAsync(() => {
      const f = wait({ enabled: true, pinOnWeb: false });
      const t = text(f);
      expect(t).toContain('Vui lòng xác nhận yêu cầu ký trên điện thoại *******321 và nhập mã PIN của SIM.');
      expect(t).toContain('bien-ban.pdf');
      expect(t).toMatch(/Còn lại: 0[45]:\d\d/);
      expect(buttonByLabel(f, 'Huỷ yêu cầu ký')).toBeDefined();
      f.componentInstance.flow.ngOnDestroy();
      tick(0);
    }));

    it('pinOnWeb: "Đang ký số, vui lòng chờ..."', fakeAsync(() => {
      const f = wait({ enabled: true, pinOnWeb: true });
      expect(text(f)).toContain('Đang ký số, vui lòng chờ...');
      expect(text(f)).not.toContain('xác nhận yêu cầu ký trên điện thoại');
      f.componentInstance.flow.ngOnDestroy();
      tick(0);
    }));

    it('bấm "Huỷ yêu cầu ký" ⇒ gọi huỷ và hiện "Đã huỷ yêu cầu ký số."', fakeAsync(() => {
      const f = wait({ enabled: true, pinOnWeb: false });
      buttonByLabel(f, 'Huỷ yêu cầu ký')?.click();
      f.detectChanges();
      expect(api.cancel).toHaveBeenCalledOnceWith('T1');
      expect(text(f)).toContain('Đã huỷ yêu cầu ký số.');
      expect(buttonByLabel(f, 'Huỷ yêu cầu ký')).toBeUndefined();
      tick(0);
    }));
  });

  describe('lưu bản đã ký', () => {
    it('thành công ⇒ toast "Ký số thành công" + đóng với outcome signed', fakeAsync(() => {
      const f = create({ enabled: true, pinOnWeb: false });
      f.componentInstance.frame.set({ x: 100, y: 100, w: 200, h: 50 });
      api.transaction.and.returnValue(of({ transactionId: 'T1', status: 'COMPLETED' }));
      dialogs.openDialog.and.returnValue(of(true));
      f.componentInstance.onSign();
      tick(2000);
      expect(api.save).toHaveBeenCalledTimes(1);
      expect(toast.success).toHaveBeenCalledWith('Ký số thành công');
      expect(ref.close).toHaveBeenCalledOnceWith('signed');
    }));

    it('lưu lỗi ⇒ hiện nút "Lưu lại bản đã ký", bấm là lưu lại mà không ký lại', fakeAsync(() => {
      const f = create({ enabled: true, pinOnWeb: false });
      f.componentInstance.frame.set({ x: 100, y: 100, w: 200, h: 50 });
      api.transaction.and.returnValue(of({ transactionId: 'T1', status: 'COMPLETED' }));
      api.save.and.returnValues(throwError(() => new Error('x')), of({}));
      dialogs.openDialog.and.returnValue(of(true));
      f.componentInstance.onSign();
      tick(2000);
      f.detectChanges();
      expect(ref.close).not.toHaveBeenCalled();
      expect(buttonByLabel(f, 'Thực hiện ký')).toBeUndefined();
      buttonByLabel(f, 'Lưu lại bản đã ký')?.click();
      expect(api.save).toHaveBeenCalledTimes(2);
      expect(api.createTransaction).toHaveBeenCalledTimes(1);
      expect(ref.close).toHaveBeenCalledOnceWith('signed');
    }));

    it('409 SIM_DOCUMENT_MISMATCH ⇒ hiện detail + "Tải lại tài liệu", KHÔNG có "Lưu lại bản đã ký"', fakeAsync(() => {
      const f = create({ enabled: true, pinOnWeb: false });
      f.componentInstance.frame.set({ x: 100, y: 100, w: 200, h: 50 });
      api.transaction.and.returnValue(of({ transactionId: 'T1', status: 'COMPLETED' }));
      api.save.and.returnValue(
        throwError(
          () =>
            new HttpErrorResponse({
              status: 409,
              error: { errorCode: 'SIM_DOCUMENT_MISMATCH', detail: 'Văn bản đã ký không khớp bản của hệ thống.' },
            }),
        ),
      );
      dialogs.openDialog.and.returnValue(of(true));
      f.componentInstance.onSign();
      tick(2000);
      f.detectChanges();
      expect(text(f)).toContain('Văn bản đã ký không khớp bản của hệ thống.');
      expect(buttonByLabel(f, 'Lưu lại bản đã ký')).toBeUndefined();
      expect(buttonByLabel(f, 'Tải lại tài liệu')).toBeDefined();
    }));

    it('409 SIM_DOCUMENT_CHANGED ⇒ hiện detail + "Tải lại tài liệu", KHÔNG có "Lưu lại bản đã ký"; bấm là nạp lại tài liệu', fakeAsync(() => {
      const f = create({ enabled: true, pinOnWeb: false });
      f.componentInstance.frame.set({ x: 100, y: 100, w: 200, h: 50 });
      api.transaction.and.returnValue(of({ transactionId: 'T1', status: 'COMPLETED' }));
      api.save.and.returnValue(
        throwError(
          () =>
            new HttpErrorResponse({
              status: 409,
              error: { errorCode: 'SIM_DOCUMENT_CHANGED', detail: 'Văn bản đã thay đổi sau khi ký.' },
            }),
        ),
      );
      dialogs.openDialog.and.returnValue(of(true));
      f.componentInstance.onSign();
      tick(2000);
      f.detectChanges();
      expect(text(f)).toContain('Văn bản đã thay đổi sau khi ký.');
      expect(buttonByLabel(f, 'Lưu lại bản đã ký')).toBeUndefined();
      expect(buttonByLabel(f, 'Thực hiện ký')).toBeUndefined();
      expect(ref.close).not.toHaveBeenCalled();
      buttonByLabel(f, 'Tải lại tài liệu')?.click();
      expect(api.document).toHaveBeenCalledTimes(2);
      f.detectChanges();
      expect(buttonByLabel(f, 'Thực hiện ký')).toBeDefined();
    }));
  });
});
