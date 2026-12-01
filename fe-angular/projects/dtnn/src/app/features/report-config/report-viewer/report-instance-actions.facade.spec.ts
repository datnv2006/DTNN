import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { RejectDialogComponent } from '../../quality/shared/components/reject-dialog/reject-dialog.component';
import { ReportInstance } from './dto/report-viewer.dto';
import { ReportInstanceActionsFacade } from './report-instance-actions.facade';
import { ReportViewerFacade } from './report-viewer.facade';
import { ReportViewerService } from './services/report-viewer.service';
import { ReportViewerStore } from './store/report-viewer.store';

describe('ReportInstanceActionsFacade — Hủy bản Đã duyệt', () => {
  const row = { reportInstanceId: 9, reportConfigId: 57, params: {}, approvalStatus: 'APPROVED', canCancel: true,
    orgName: 'Chi cục DTNN khu vực I', hasUnsignedFile: true, hasCurrentFile: true } as ReportInstance;
  let reason: string | null;
  let confirmed: string[];
  let facade: ReportInstanceActionsFacade;
  let service: jasmine.SpyObj<ReportViewerService>;
  let toast: jasmine.SpyObj<ToastService>;
  let viewer: jasmine.SpyObj<ReportViewerFacade>;

  beforeEach(() => {
    reason = 'Số liệu sai';
    confirmed = [];
    service = jasmine.createSpyObj<ReportViewerService>('ReportViewerService', ['cancelInstance']);
    service.cancelInstance.and.returnValue(of({ ...row, approvalStatus: 'CANCELLED' }));
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error']);
    viewer = jasmine.createSpyObj<ReportViewerFacade>('ReportViewerFacade', ['refreshInstances']);
    const dialogs = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    dialogs.openDialog.and.callFake(((component: unknown, data: { title?: string; submitHandler?: (ref: { close: () => void }) => void }) => {
      if (component === RejectDialogComponent) {
        return of(reason);
      }
      confirmed.push(data.title ?? '');
      data.submitHandler?.({ close: () => undefined });
      return of(true);
    }) as never);
    TestBed.configureTestingModule({
      providers: [
        ReportInstanceActionsFacade,
        { provide: ReportViewerService, useValue: service },
        { provide: ReportViewerStore, useValue: { getForm: () => ({ name: 'Báo cáo chất lượng công tác bảo quản gạo' }) } },
        { provide: ReportViewerFacade, useValue: viewer },
        { provide: CommonDialogService, useValue: dialogs },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
        { provide: ToastService, useValue: toast },
      ],
    });
    facade = TestBed.inject(ReportInstanceActionsFacade);
  });

  it('nhập lý do, xác nhận rồi gọi Hủy, tải lại danh sách và báo thành công', () => {
    const done = jasmine.createSpy('done');
    facade.cancel(row, done);
    expect(confirmed).toEqual(['reportViewer.instance.confirm.cancelTitle']);
    expect(service.cancelInstance).toHaveBeenCalledOnceWith(9, 'Số liệu sai');
    expect(viewer.refreshInstances).toHaveBeenCalled();
    expect(toast.success).toHaveBeenCalledWith('reportViewer.instance.message.cancelSuccess');
    expect(done).toHaveBeenCalled();
  });

  it('đóng popup lý do thì không hỏi xác nhận, không gọi API', () => {
    reason = null;
    facade.cancel(row, jasmine.createSpy('done'));
    expect(confirmed).toEqual([]);
    expect(service.cancelInstance).not.toHaveBeenCalled();
  });

  it('lý do chỉ có khoảng trắng thì báo "Vui lòng nhập lý do hủy." và không gọi API (E-12)', () => {
    reason = '';
    facade.cancel(row, jasmine.createSpy('done'));
    expect(toast.error).toHaveBeenCalledWith('reportViewer.instance.cancel.reasonRequired');
    expect(service.cancelInstance).not.toHaveBeenCalled();
  });

  it('lý do quá 500 ký tự thì báo lỗi và không gọi API', () => {
    reason = 'x'.repeat(501);
    facade.cancel(row, jasmine.createSpy('done'));
    expect(toast.error).toHaveBeenCalledWith('reportViewer.instance.cancel.reasonTooLong');
    expect(service.cancelInstance).not.toHaveBeenCalled();
  });
});
