import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { of, throwError } from 'rxjs';
import { firstValueFrom } from 'rxjs';
import type { SimSignConfig } from '../dto/sim-sign.dto';
import { SimSignApiService } from './sim-sign-api.service';
import {
  CONFIG_FAILED_MESSAGE,
  isSimSignRequired,
  SimSignLauncher,
  SUBMITTED_NEED_SIGN_MESSAGE,
} from './sim-sign-launcher.service';

const TARGET = { baseUrl: '/x', id: 3 };

describe('SimSignLauncher', () => {
  let api: jasmine.SpyObj<SimSignApiService>;
  let dialogs: jasmine.SpyObj<CommonDialogService>;
  let toast: jasmine.SpyObj<ToastService>;
  let launcher: SimSignLauncher;

  const withConfig = (config: SimSignConfig | Error) =>
    api.config.and.returnValue(config instanceof Error ? throwError(() => config) : of(config));

  beforeEach(() => {
    api = jasmine.createSpyObj<SimSignApiService>('SimSignApiService', ['config']);
    dialogs = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'info']);
    TestBed.configureTestingModule({
      providers: [
        { provide: SimSignApiService, useValue: api },
        { provide: CommonDialogService, useValue: dialogs },
        { provide: ToastService, useValue: toast },
      ],
    });
    launcher = TestBed.inject(SimSignLauncher);
  });

  describe('sign', () => {
    it('enabled=false ⇒ disabled (luồng cũ), không mở màn, không toast', async () => {
      withConfig({ enabled: false, pinOnWeb: false });
      expect(await firstValueFrom(launcher.sign(TARGET))).toBe('disabled');
      expect(dialogs.openDialog).not.toHaveBeenCalled();
      expect(toast.error).not.toHaveBeenCalled();
    });

    it('enabled=true ⇒ mở màn ký; đóng với signed ⇒ signed, còn lại cancelled', async () => {
      withConfig({ enabled: true, pinOnWeb: false });
      dialogs.openDialog.and.returnValue(of('signed'));
      expect(await firstValueFrom(launcher.sign(TARGET))).toBe('signed');
      dialogs.openDialog.and.returnValue(of('cancelled'));
      expect(await firstValueFrom(launcher.sign(TARGET))).toBe('cancelled');
    });

    it('lấy cấu hình lỗi (5xx/mạng) ⇒ toast lỗi, cancelled, KHÔNG disabled, không mở màn', async () => {
      withConfig(new Error('503'));
      expect(await firstValueFrom(launcher.sign(TARGET))).toBe('cancelled');
      expect(toast.error).toHaveBeenCalledOnceWith(CONFIG_FAILED_MESSAGE);
      expect(CONFIG_FAILED_MESSAGE).toBe('Không lấy được cấu hình ký số, vui lòng thử lại.');
      expect(dialogs.openDialog).not.toHaveBeenCalled();
    });
  });

  describe('isEnabled', () => {
    it('true / false theo cấu hình', async () => {
      withConfig({ enabled: true, pinOnWeb: false });
      expect(await firstValueFrom(launcher.isEnabled())).toBeTrue();
      withConfig({ enabled: false, pinOnWeb: false });
      expect(await firstValueFrom(launcher.isEnabled())).toBeFalse();
    });

    it('lỗi cấu hình ⇒ null + toast lỗi (không coi là tắt)', async () => {
      withConfig(new Error('x'));
      expect(await firstValueFrom(launcher.isEnabled())).toBeNull();
      expect(toast.error).toHaveBeenCalledOnceWith(CONFIG_FAILED_MESSAGE);
    });
  });

  describe('signAfterSubmit', () => {
    it('không simSignRequired ⇒ null, không đụng cấu hình / màn ký', async () => {
      expect(await firstValueFrom(launcher.signAfterSubmit(TARGET, { docHeaderId: 3 }))).toBeNull();
      expect(await firstValueFrom(launcher.signAfterSubmit(TARGET, null))).toBeNull();
      expect(await firstValueFrom(launcher.signAfterSubmit(TARGET, { simSignRequired: false }))).toBeNull();
      expect(api.config).not.toHaveBeenCalled();
    });

    it('simSignRequired=true (dữ liệu trần hoặc envelope data) ⇒ mở màn ký', async () => {
      withConfig({ enabled: true, pinOnWeb: false });
      dialogs.openDialog.and.returnValue(of('signed'));
      expect(await firstValueFrom(launcher.signAfterSubmit(TARGET, { simSignRequired: true }))).toBe('signed');
      expect(await firstValueFrom(launcher.signAfterSubmit(TARGET, { data: { simSignRequired: true } }))).toBe('signed');
      expect(dialogs.openDialog).toHaveBeenCalledTimes(2);
      expect(toast.info).not.toHaveBeenCalled();
    });

    it('đóng màn mà chưa ký ⇒ toast nhắc ký số', async () => {
      withConfig({ enabled: true, pinOnWeb: false });
      dialogs.openDialog.and.returnValue(of('cancelled'));
      expect(await firstValueFrom(launcher.signAfterSubmit(TARGET, { simSignRequired: true }))).toBe('cancelled');
      expect(toast.info).toHaveBeenCalledOnceWith(SUBMITTED_NEED_SIGN_MESSAGE);
      expect(SUBMITTED_NEED_SIGN_MESSAGE).toBe('Văn bản đã gửi, vui lòng ký số để hoàn tất bước của bạn.');
    });
  });

  it('isSimSignRequired chỉ nhận đúng boolean true', () => {
    expect(isSimSignRequired({ simSignRequired: 'true' })).toBeFalse();
    expect(isSimSignRequired({ simSignRequired: 1 })).toBeFalse();
    expect(isSimSignRequired(undefined)).toBeFalse();
    expect(isSimSignRequired({ simSignRequired: true })).toBeTrue();
  });
});
