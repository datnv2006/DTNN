import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import type { SimSignOutcome } from '../../sim-sign/dto/sim-sign.dto';
import { SIM_SIGN_BASE, SimSignLauncher } from '../../sim-sign/services/sim-sign-launcher.service';
import type { ReportInstance } from './dto/report-viewer.dto';
import { ReportInstanceActionsFacade } from './report-instance-actions.facade';
import { ReportViewerFacade } from './report-viewer.facade';
import { ReportViewerService } from './services/report-viewer.service';
import { ReportViewerStore } from './store/report-viewer.store';

/** Phê duyệt bản báo cáo: ký SIM bật thì màn ký SIM thay hộp xác nhận; xong thì nạp lại bản và báo cho màn gọi. */
describe('ReportInstanceActionsFacade.approve (ký số SIM)', () => {
  let facade: ReportInstanceActionsFacade;
  let service: jasmine.SpyObj<ReportViewerService>;
  let viewer: jasmine.SpyObj<ReportViewerFacade>;
  let dialogs: jasmine.SpyObj<CommonDialogService>;
  let simSign: jasmine.SpyObj<SimSignLauncher>;
  const row = { reportInstanceId: 12, params: {}, orgName: '' } as unknown as ReportInstance;
  const approved = { ...row, status: 'APPROVED' } as unknown as ReportInstance;

  /** Bấm "Đồng ý" ở hộp xác nhận: facade chỉ chạy tiếp trong `submitHandler`. */
  const confirmSubmit = () =>
    dialogs.openDialog.and.callFake((_component, data) => {
      (data as { submitHandler: (ref: unknown) => void }).submitHandler({ close: () => undefined });
      return of(true);
    });

  beforeEach(() => {
    service = jasmine.createSpyObj<ReportViewerService>('ReportViewerService', ['getInstance', 'approveInstance', 'submitInstance']);
    service.getInstance.and.returnValue(of(approved));
    service.approveInstance.and.returnValue(of(approved));
    viewer = jasmine.createSpyObj<ReportViewerFacade>('ReportViewerFacade', ['refreshInstances']);
    dialogs = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    dialogs.openDialog.and.returnValue(of(false));
    simSign = jasmine.createSpyObj<SimSignLauncher>('SimSignLauncher', ['sign', 'signAfterSubmit', 'isEnabled']);
    simSign.signAfterSubmit.and.returnValue(of(null));
    TestBed.configureTestingModule({
      providers: [
        ReportInstanceActionsFacade,
        { provide: ReportViewerService, useValue: service },
        { provide: ReportViewerStore, useValue: { getForm: () => ({ name: 'Báo cáo' }) } },
        { provide: ReportViewerFacade, useValue: viewer },
        { provide: CommonDialogService, useValue: dialogs },
        { provide: ToastService, useValue: jasmine.createSpyObj('ToastService', ['success', 'error']) },
        { provide: TranslateService, useValue: { instant: (k: string) => k } },
        { provide: SimSignLauncher, useValue: simSign },
      ],
    });
    facade = TestBed.inject(ReportInstanceActionsFacade);
  });

  it('SIM tắt ⇒ hộp xác nhận cũ (chưa gọi API cho tới khi người dùng đồng ý)', () => {
    simSign.sign.and.returnValue(of<SimSignOutcome>('disabled'));
    const onDone = jasmine.createSpy('onDone');
    facade.approve(row, onDone);
    expect(simSign.sign).toHaveBeenCalledOnceWith({ baseUrl: SIM_SIGN_BASE.reportInstance, id: 12 });
    expect(dialogs.openDialog).toHaveBeenCalledTimes(1);
    expect(service.approveInstance).not.toHaveBeenCalled();
    expect(onDone).not.toHaveBeenCalled();
  });

  it('SIM bật + ký xong ⇒ nạp lại bản, tải lại danh sách, báo màn gọi; không hộp xác nhận, không API duyệt cũ', () => {
    simSign.sign.and.returnValue(of<SimSignOutcome>('signed'));
    const onDone = jasmine.createSpy('onDone');
    facade.approve(row, onDone);
    expect(dialogs.openDialog).not.toHaveBeenCalled();
    expect(service.approveInstance).not.toHaveBeenCalled();
    expect(service.getInstance).toHaveBeenCalledWith(12);
    expect(viewer.refreshInstances).toHaveBeenCalled();
    expect(onDone).toHaveBeenCalledOnceWith(approved);
  });

  it('gửi duyệt xong mà BE báo simSignRequired ⇒ mở màn ký; ký xong nạp lại bản và báo màn gọi', () => {
    confirmSubmit();
    const submitted = { ...row, simSignRequired: true } as unknown as ReportInstance;
    service.submitInstance.and.returnValue(of(submitted));
    simSign.signAfterSubmit.and.returnValue(of<SimSignOutcome | null>('signed'));
    const onDone = jasmine.createSpy('onDone');
    facade.submit(row, onDone);
    expect(simSign.signAfterSubmit).toHaveBeenCalledOnceWith({ baseUrl: SIM_SIGN_BASE.reportInstance, id: 12 }, submitted);
    expect(service.getInstance).toHaveBeenCalledWith(12);
    expect(onDone).toHaveBeenCalledWith(submitted);
    expect(onDone).toHaveBeenCalledWith(approved);
  });

  it('gửi duyệt xong, đóng màn ký chưa ký ⇒ không nạp lại', () => {
    confirmSubmit();
    service.submitInstance.and.returnValue(of({ ...row, simSignRequired: true } as unknown as ReportInstance));
    simSign.signAfterSubmit.and.returnValue(of<SimSignOutcome | null>('cancelled'));
    facade.submit(row, jasmine.createSpy('onDone'));
    expect(service.getInstance).not.toHaveBeenCalled();
  });

  it('SIM bật + bỏ ký ⇒ không làm gì', () => {
    simSign.sign.and.returnValue(of<SimSignOutcome>('cancelled'));
    const onDone = jasmine.createSpy('onDone');
    facade.approve(row, onDone);
    expect(dialogs.openDialog).not.toHaveBeenCalled();
    expect(service.getInstance).not.toHaveBeenCalled();
    expect(onDone).not.toHaveBeenCalled();
  });
});
