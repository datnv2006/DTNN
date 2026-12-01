import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { firstValueFrom, of, throwError } from 'rxjs';
import { SignerPlanApiService, type SubmitChannel } from '../components/signer-plan-dialog/signer-plan-api.service';
import type { SimSignOutcome } from '../../sim-sign/dto/sim-sign.dto';
import { SIM_SIGN_BASE, SimSignLauncher } from '../../sim-sign/services/sim-sign-launcher.service';
import type { DocHeaderDto } from '../dto/document-dynamic.dto';
import { DocApprovalFlowService, type SubmitChoice } from './doc-approval-flow.service';
import { DocumentListActionsService } from './document-list-actions.service';
import { DocumentDynamicService } from './document-dynamic.service';

/** Duyệt ở menu ⋮ của danh sách: ký SIM bật thì màn ký SIM thay popup PIN; kết quả `true` = danh sách phải tải lại. */
describe('DocumentListActionsService.approve (ký số SIM)', () => {
  let service: DocumentListActionsService;
  let api: jasmine.SpyObj<DocumentDynamicService>;
  let dialogs: jasmine.SpyObj<CommonDialogService>;
  let simSign: jasmine.SpyObj<SimSignLauncher>;
  let signerPlan: jasmine.SpyObj<SignerPlanApiService>;
  let flow: jasmine.SpyObj<DocApprovalFlowService>;

  const run = () => firstValueFrom(service.run('approve', { docHeaderId: 7 } as never));

  beforeEach(() => {
    api = jasmine.createSpyObj<DocumentDynamicService>('DocumentDynamicService', ['approve', 'submit']);
    api.approve.and.returnValue(of({ docHeaderId: 7 } as unknown as DocHeaderDto));
    api.submit.and.returnValue(of({ docHeaderId: 7, simSignRequired: true } as unknown as DocHeaderDto));
    dialogs = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    dialogs.openDialog.and.returnValue(of('1234'));
    simSign = jasmine.createSpyObj<SimSignLauncher>('SimSignLauncher', ['sign', 'signAfterSubmit', 'isEnabled']);
    simSign.signAfterSubmit.and.returnValue(of(null));
    flow = jasmine.createSpyObj<DocApprovalFlowService>('DocApprovalFlowService', ['chooseSubmit', 'chooseApprove']);
    flow.chooseApprove.and.returnValue(of('SIM'));
    flow.chooseSubmit.and.returnValue(of({ signSubmitMode: 'INTERNAL' } as SubmitChoice));
    signerPlan = jasmine.createSpyObj<SignerPlanApiService>('SignerPlanApiService', ['submitChannel']);
    signerPlan.submitChannel.and.returnValue(of({ extSignEndpoint: '', endpointName: '' } as unknown as SubmitChannel));
    TestBed.configureTestingModule({
      providers: [
        { provide: DocumentDynamicService, useValue: api },
        { provide: CommonDialogService, useValue: dialogs },
        { provide: SignerPlanApiService, useValue: signerPlan },
        { provide: ToastService, useValue: jasmine.createSpyObj('ToastService', ['success', 'warn', 'error']) },
        { provide: TranslateService, useValue: { instant: (k: string) => k } },
        { provide: SimSignLauncher, useValue: simSign },
        { provide: DocApprovalFlowService, useValue: flow },
      ],
    });
    service = TestBed.inject(DocumentListActionsService);
  });

  it('chứng từ chỉ có REMOTE ⇒ popup PIN rồi gọi API duyệt (REMOTE), KHÔNG mở màn SIM', async () => {
    flow.chooseApprove.and.returnValue(of('REMOTE'));
    expect(await run()).toBeTrue();
    expect(simSign.sign).not.toHaveBeenCalled();
    expect(dialogs.openDialog).toHaveBeenCalledTimes(1);
    expect(api.approve).toHaveBeenCalledOnceWith(7, '1234');
  });

  it('không chọn được hình thức (cấu hình lỗi / hủy) ⇒ false, không làm gì', async () => {
    flow.chooseApprove.and.returnValue(of(null));
    expect(await run()).toBeFalse();
    expect(simSign.sign).not.toHaveBeenCalled();
    expect(api.approve).not.toHaveBeenCalled();
  });

  it('SIM được chọn nhưng SIM chưa bật ⇒ báo lỗi, false', async () => {
    simSign.sign.and.returnValue(of<SimSignOutcome>('disabled'));
    expect(await run()).toBeFalse();
    expect(api.approve).not.toHaveBeenCalled();
  });

  it('SIM bật + ký xong ⇒ true (tải lại danh sách), KHÔNG PIN, KHÔNG API duyệt cũ', async () => {
    simSign.sign.and.returnValue(of<SimSignOutcome>('signed'));
    expect(await run()).toBeTrue();
    expect(dialogs.openDialog).not.toHaveBeenCalled();
    expect(api.approve).not.toHaveBeenCalled();
  });

  describe('gửi duyệt (BE báo simSignRequired)', () => {
    const submit = () => firstValueFrom(service.run('submit', { docHeaderId: 7 } as never));

    beforeEach(() => dialogs.openDialog.and.returnValue(of(true)));

    it('gửi kèm signMethod người dùng chọn', async () => {
      flow.chooseSubmit.and.returnValue(of({ signSubmitMode: 'INTERNAL', signMethod: 'REMOTE' } as SubmitChoice));
      await submit();
      expect(api.submit).toHaveBeenCalledOnceWith(7, jasmine.objectContaining({ signSubmitMode: 'INTERNAL', signMethod: 'REMOTE' }));
    });

    it('hủy hộp Hình thức gửi duyệt (hoặc cấu hình lỗi) ⇒ false, không gọi submit', async () => {
      flow.chooseSubmit.and.returnValue(of(null));
      expect(await submit()).toBeFalse();
      expect(api.submit).not.toHaveBeenCalled();
    });

    it('mở màn ký cho chứng từ vừa gửi, truyền nguyên kết quả gửi', async () => {
      simSign.signAfterSubmit.and.returnValue(of<SimSignOutcome | null>('cancelled'));
      expect(await submit()).toBeTrue();
      expect(simSign.signAfterSubmit).toHaveBeenCalledOnceWith(
        { baseUrl: SIM_SIGN_BASE.businessMinutes, id: 7 },
        { docHeaderId: 7, simSignRequired: true } as unknown as DocHeaderDto,
      );
      expect(api.approve).not.toHaveBeenCalled();
    });

    it('gửi duyệt lỗi ⇒ false và KHÔNG mở màn ký', async () => {
      api.submit.and.returnValue(throwError(() => new Error('x')));
      expect(await submit()).toBeFalse();
      expect(simSign.signAfterSubmit).not.toHaveBeenCalled();
    });
  });

  it('SIM bật + bỏ ký ⇒ false', async () => {
    simSign.sign.and.returnValue(of<SimSignOutcome>('cancelled'));
    expect(await run()).toBeFalse();
    expect(api.approve).not.toHaveBeenCalled();
  });
});
