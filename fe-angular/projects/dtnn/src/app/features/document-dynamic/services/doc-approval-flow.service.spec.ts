import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { firstValueFrom, of, throwError } from 'rxjs';
import type { DocApprovalMethods } from '../dto/doc-approval-methods.dto';
import { DocApprovalFlowService } from './doc-approval-flow.service';
import { DocumentDynamicService } from './document-dynamic.service';

describe('DocApprovalFlowService', () => {
  let service: DocApprovalFlowService;
  let api: jasmine.SpyObj<DocumentDynamicService>;
  let dialogs: jasmine.SpyObj<CommonDialogService>;
  let toast: jasmine.SpyObj<ToastService>;

  const methods = (patch: Partial<DocApprovalMethods>): DocApprovalMethods => ({
    submitModes: ['INTERNAL', 'EXTERNAL'],
    signMethods: ['SIM'],
    defaultSignMethod: 'SIM',
    pinOnWeb: false,
    ...patch,
  });

  beforeEach(() => {
    api = jasmine.createSpyObj<DocumentDynamicService>('DocumentDynamicService', ['getApprovalMethods']);
    dialogs = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['error']);
    TestBed.configureTestingModule({
      providers: [
        { provide: DocumentDynamicService, useValue: api },
        { provide: CommonDialogService, useValue: dialogs },
        { provide: ToastService, useValue: toast },
      ],
    });
    service = TestBed.inject(DocApprovalFlowService);
  });

  describe('offersExternal', () => {
    it('QLVB + EXTERNAL ⇒ true', async () => {
      api.getApprovalMethods.and.returnValue(of(methods({ submitModes: ['EXT_SYSTEM', 'EXTERNAL'], signMethods: [] })));
      expect(await firstValueFrom(service.offersExternal(7))).toBeTrue();
    });

    it('chỉ EXT_SYSTEM ⇒ false (đi thẳng QLVB như cũ)', async () => {
      api.getApprovalMethods.and.returnValue(of(methods({ submitModes: ['EXT_SYSTEM'], signMethods: [] })));
      expect(await firstValueFrom(service.offersExternal(7))).toBeFalse();
    });

    it('lỗi cấu hình ⇒ false', async () => {
      api.getApprovalMethods.and.returnValue(throwError(() => new Error('x')));
      expect(await firstValueFrom(service.offersExternal(7))).toBeFalse();
    });
  });

  describe('chooseApprove', () => {
    const choose = () => firstValueFrom(service.chooseApprove(7));

    it('1 hình thức ⇒ đi thẳng, không hỏi', async () => {
      api.getApprovalMethods.and.returnValue(of(methods({ signMethods: ['REMOTE'] })));
      expect(await choose()).toBe('REMOTE');
      expect(dialogs.openDialog).not.toHaveBeenCalled();
    });

    it('>1 hình thức ⇒ hỏi, chọn sẵn mặc định, trả lựa chọn', async () => {
      api.getApprovalMethods.and.returnValue(
        of(methods({ signMethods: ['SIM', 'REMOTE'], defaultSignMethod: 'REMOTE' })),
      );
      dialogs.openDialog.and.returnValue(of('SIM'));
      expect(await choose()).toBe('SIM');
      expect(dialogs.openDialog.calls.mostRecent().args[1]).toEqual({
        methods: ['SIM', 'REMOTE'],
        defaultMethod: 'REMOTE',
      });
    });

    it('bỏ hộp chọn ⇒ null', async () => {
      api.getApprovalMethods.and.returnValue(of(methods({ signMethods: ['SIM', 'REMOTE'] })));
      dialogs.openDialog.and.returnValue(of(null));
      expect(await choose()).toBeNull();
    });

    it('không có hình thức khả dụng ⇒ toast + null', async () => {
      api.getApprovalMethods.and.returnValue(of(methods({ signMethods: [], defaultSignMethod: null })));
      expect(await choose()).toBeNull();
      expect(toast.error).toHaveBeenCalledOnceWith(
        'Chứng từ chưa có hình thức ký/duyệt khả dụng, liên hệ quản trị cấu hình.',
      );
    });

    it('gọi cấu hình lỗi ⇒ null, không đoán (toast do service API)', async () => {
      api.getApprovalMethods.and.returnValue(throwError(() => new Error('x')));
      expect(await choose()).toBeNull();
      expect(dialogs.openDialog).not.toHaveBeenCalled();
    });
  });

  describe('chooseSubmit', () => {
    it('mở hộp với cấu hình của chứng từ và trả kết quả', async () => {
      api.getApprovalMethods.and.returnValue(of(methods({ signMethods: ['SIM', 'REMOTE'] })));
      dialogs.openDialog.and.returnValue(of({ signSubmitMode: 'INTERNAL', signMethod: 'SIM' }));
      expect(await firstValueFrom(service.chooseSubmit(7))).toEqual({ signSubmitMode: 'INTERNAL', signMethod: 'SIM' });
      expect(dialogs.openDialog.calls.mostRecent().args[1]).toEqual(
        jasmine.objectContaining({
          submitModes: ['INTERNAL', 'EXTERNAL'],
          signMethods: ['SIM', 'REMOTE'],
          defaultSignMethod: 'SIM',
        }),
      );
    });

    it('gọi cấu hình lỗi ⇒ null, không mở hộp', async () => {
      api.getApprovalMethods.and.returnValue(throwError(() => new Error('x')));
      expect(await firstValueFrom(service.chooseSubmit(7))).toBeNull();
      expect(dialogs.openDialog).not.toHaveBeenCalled();
    });
  });
});
