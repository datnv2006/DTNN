import { HttpErrorResponse } from '@angular/common/http';
import { fakeAsync, TestBed, tick } from '@angular/core/testing';
import { type Observable, of, Subject, throwError } from 'rxjs';
import type { SignatureTemplate, SignerProfile, SimSignTarget, SimTransaction } from '../dto/sim-sign.dto';
import { NO_PHONE_MESSAGE, NO_TEMPLATE_MESSAGE, SimSignFlow } from './sim-sign-flow';
import { SimSignApiService } from './sim-sign-api.service';

const TARGET: SimSignTarget = { baseUrl: '/config-engine/api/business-minutes', id: 7 };
const CONFIG = { enabled: true, pinOnWeb: false, sourceSystem: 'DTNN' };
const PROFILE: SignerProfile = { userId: '13', hasPhone: true, phoneMasked: '*******321', simCertificate: null };
const TEMPLATE: SignatureTemplate = {
  id: 'tpl-1',
  name: 'Chữ ký chính',
  code: 'CK01',
  contentType: 'image/png',
  width: 270,
  height: 58,
  isDefault: true,
  createdAt: '2026-10-01T00:00:00Z',
};
const DOC = {
  tenFile: 'bien-ban.pdf',
  pdfBase64: 'JVBERg==',
  viTri: { trang: 1, x1: 360, y1: 60, x2: 560, y2: 116 },
  sourceSystem: 'DTNN',
  sourceRef: 'DOC_HEADER:7:STEP1',
  moTa: 'Ký biên bản BB-01',
};
const RECT: [number, number, number, number] = [360, 60, 560, 116];

const tx = (status: string, extra: Partial<SimTransaction> = {}): SimTransaction => ({
  transactionId: 'T1',
  status,
  expiresAt: new Date(Date.now() + 5 * 60_000).toISOString(),
  ...extra,
});
const problem = (status: number, errorCode: string, detail: string) =>
  new HttpErrorResponse({ status, error: { errorCode, detail } });

type Api = jasmine.SpyObj<SimSignApiService>;

function setup(overrides: Partial<Record<keyof SimSignApiService, unknown>> = {}) {
  const api = jasmine.createSpyObj<SimSignApiService>('SimSignApiService', [
    'profile',
    'document',
    'templates',
    'createTransaction',
    'transaction',
    'cancel',
    'findTransactions',
    'save',
    'checkCertificate',
  ]);
  api.profile.and.returnValue(of(PROFILE));
  api.document.and.returnValue(of(DOC));
  api.templates.and.returnValue(of({ content: [TEMPLATE], totalElements: 1, totalPages: 1, number: 0, size: 1 }));
  api.createTransaction.and.returnValue(of(tx('WAITING_CONFIRM')));
  api.transaction.and.returnValue(of(tx('WAITING_CONFIRM')));
  api.cancel.and.returnValue(of(tx('CANCELLED')));
  api.findTransactions.and.returnValue(of([]));
  api.save.and.returnValue(of({}));
  for (const [name, value] of Object.entries(overrides)) {
    (api as unknown as Record<string, jasmine.Spy>)[name].and.returnValue(value as Observable<unknown>);
  }
  TestBed.configureTestingModule({ providers: [SimSignFlow, { provide: SimSignApiService, useValue: api }] });
  const flow = TestBed.inject(SimSignFlow);
  flow.init(TARGET, CONFIG);
  const saved = jasmine.createSpy('saved');
  flow.saved$.subscribe(saved);
  return { flow, api: api as Api, saved };
}

describe('SimSignFlow', () => {
  describe('mở màn (ĐT §9.2)', () => {
    it('gọi hồ sơ + tài liệu + mẫu song song, hiện PDF và chọn sẵn mẫu mặc định', () => {
      const { flow, api } = setup();
      expect(api.profile).toHaveBeenCalledTimes(1);
      expect(api.document).toHaveBeenCalledWith(TARGET);
      expect(api.templates).toHaveBeenCalledWith(0, 1);
      expect(flow.phase()).toBe('ready');
      expect(flow.pdfBytes()?.length).toBe(4);
      expect(flow.template()?.id).toBe('tpl-1');
      expect(flow.canSign()).toBeTrue();
    });

    it('phần tử đầu KHÔNG phải mặc định thì không chọn sẵn', () => {
      const { flow } = setup({
        templates: of({ content: [{ ...TEMPLATE, isDefault: false }], totalElements: 1, totalPages: 1, number: 0, size: 1 }),
      });
      expect(flow.template()).toBeNull();
    });

    it('chưa có mẫu / lỗi tải mẫu: vẫn mở được, người dùng tự chọn', () => {
      const { flow } = setup({ templates: throwError(() => problem(500, 'X', 'lỗi')) });
      expect(flow.template()).toBeNull();
      expect(flow.phase()).toBe('ready');
    });

    it('hasPhone=false: vẫn hiện PDF, báo chưa khai báo SIM, khoá nút ký', () => {
      const { flow, api } = setup({ profile: of({ ...PROFILE, hasPhone: false, phoneMasked: null }) });
      expect(flow.pdfBytes()).not.toBeNull();
      expect(flow.error()).toBe(NO_PHONE_MESSAGE);
      expect(NO_PHONE_MESSAGE).toBe(
        'Tài khoản chưa được khai báo số điện thoại SIM ký số. Liên hệ quản trị hệ thống.',
      );
      expect(flow.noPhone()).toBeTrue();
      expect(flow.canSign()).toBeFalse();
      flow.sign({ page: 1, rect: RECT });
      expect(api.createTransaction).not.toHaveBeenCalled();
    });

    it('lỗi tải tài liệu: báo `detail`, không ký được', () => {
      const { flow } = setup({ document: throwError(() => problem(409, 'X', 'Văn bản không ở trạng thái ký được')) });
      expect(flow.docError()).toBe('Văn bản không ở trạng thái ký được');
      expect(flow.canSign()).toBeFalse();
    });
  });

  describe('Thực hiện ký', () => {
    it('chưa chọn mẫu ⇒ "Bạn chưa chọn chữ ký số", không gọi API', () => {
      const { flow, api } = setup();
      flow.chooseTemplate(null);
      flow.sign({ page: 1, rect: RECT });
      expect(flow.error()).toBe(NO_TEMPLATE_MESSAGE);
      expect(NO_TEMPLATE_MESSAGE).toBe('Bạn chưa chọn chữ ký số');
      expect(api.createTransaction).not.toHaveBeenCalled();
    });

    it('gửi đúng request (chỉ vị trí + mẫu, không PDF) + khoá Idempotency mới mỗi lần bấm', () => {
      const { flow, api } = setup({ createTransaction: throwError(() => problem(400, 'SIGN_INVALID_APPEARANCE', 'sai khung')) });
      flow.sign({ page: 2, rect: RECT });
      flow.sign({ page: 2, rect: RECT });
      expect(api.createTransaction).toHaveBeenCalledTimes(2);
      const [target, request, key1, pin] = api.createTransaction.calls.argsFor(0);
      expect(target).toEqual(TARGET);
      // BE tự lấy PDF + nguồn văn bản: FE chỉ gửi vị trí + mẫu chữ ký.
      expect(request).toEqual({ page: 2, rect: RECT, templateId: 'tpl-1' });
      expect(pin).toBeUndefined();
      const key2 = api.createTransaction.calls.argsFor(1)[2];
      expect(key1).toMatch(/^[0-9a-f-]{36}$/);
      expect(key2).not.toBe(key1);
      expect(flow.error()).toBe('sai khung');
      expect(flow.phase()).toBe('ready');
    });

    it('bấm hai lần nhanh: lần hai bị bỏ khi đang gửi / đang chờ', fakeAsync(() => {
      const { flow, api } = setup();
      flow.sign({ page: 1, rect: RECT });
      flow.sign({ page: 1, rect: RECT });
      expect(api.createTransaction).toHaveBeenCalledTimes(1);
      expect(flow.phase()).toBe('waiting');
      flow.ngOnDestroy();
    }));

    it('PIN (pinOnWeb) chỉ đi vào đối số của createTransaction, không nằm ở trạng thái nào', fakeAsync(() => {
      const { flow, api } = setup();
      flow.sign({ page: 1, rect: RECT, pin: '123456' });
      expect(api.createTransaction.calls.mostRecent().args[3]).toBe('123456');
      expect(JSON.stringify([flow.transaction(), flow.error(), flow.doc()?.sourceRef])).not.toContain('123456');
      flow.ngOnDestroy();
    }));
  });

  describe('chờ + hỏi kết quả (ĐT §7.5, §9.2)', () => {
    it('COMPLETED ⇒ gọi lưu (8.2) với mã giao dịch, rồi phát saved$', fakeAsync(() => {
      const { flow, api, saved } = setup({ transaction: of(tx('COMPLETED')) });
      flow.sign({ page: 1, rect: RECT });
      expect(flow.phase()).toBe('waiting');
      tick(2000);
      expect(api.save).toHaveBeenCalledOnceWith(TARGET, 'T1');
      expect(flow.phase()).toBe('saved');
      expect(saved).toHaveBeenCalledTimes(1);
    }));

    it('trạng thái lạ SIGNATURE_RECEIVED ⇒ hỏi tiếp, KHÔNG báo lỗi', fakeAsync(() => {
      const { flow, api } = setup();
      api.transaction.and.returnValues(of(tx('SIGNATURE_RECEIVED')), of(tx('SIGNATURE_RECEIVED')), of(tx('COMPLETED')));
      flow.sign({ page: 1, rect: RECT });
      tick(2000);
      expect(flow.phase()).toBe('waiting');
      expect(flow.error()).toBeNull();
      tick(4000);
      expect(api.transaction).toHaveBeenCalledTimes(3);
      expect(flow.phase()).toBe('saved');
    }));

    it('lỗi mạng một nhịp ⇒ vẫn chờ, nhận kết quả khi có mạng lại', fakeAsync(() => {
      const { flow, api } = setup();
      api.transaction.and.returnValues(throwError(() => problem(0, 'X', '')), of(tx('COMPLETED')));
      flow.sign({ page: 1, rect: RECT });
      tick(2000);
      expect(flow.phase()).toBe('waiting');
      tick(2000);
      expect(flow.phase()).toBe('saved');
    }));

    it('FAILED ⇒ "Ký số thất bại: …", về trạng thái sẵn sàng để ký lại', fakeAsync(() => {
      const { flow, api } = setup();
      api.transaction.and.returnValue(of(tx('FAILED', { errorMessage: 'Người dùng từ chối' })));
      flow.sign({ page: 1, rect: RECT });
      tick(2000);
      expect(flow.error()).toBe('Ký số thất bại: Người dùng từ chối');
      expect(flow.phase()).toBe('ready');
      expect(api.save).not.toHaveBeenCalled();
      expect(flow.canSign()).toBeTrue();
    }));

    it('EXPIRED không errorMessage ⇒ câu quá thời gian chờ PIN', fakeAsync(() => {
      const { flow, api } = setup();
      api.transaction.and.returnValue(of(tx('EXPIRED')));
      flow.sign({ page: 1, rect: RECT });
      tick(2000);
      expect(flow.error()).toBe('Quá thời gian chờ nhập PIN trên điện thoại.');
    }));

    it('CANCELLED ⇒ "Đã huỷ yêu cầu ký số."', fakeAsync(() => {
      const { flow, api } = setup();
      api.transaction.and.returnValue(of(tx('CANCELLED')));
      flow.sign({ page: 1, rect: RECT });
      tick(2000);
      expect(flow.error()).toBe('Đã huỷ yêu cầu ký số.');
    }));

    it('giao dịch trả về đã kết thúc ngay lúc tạo (gửi lại cùng khoá) ⇒ xử lý luôn, không hỏi', () => {
      const { flow, api } = setup({ createTransaction: of(tx('FAILED', { errorMessage: 'x' })) });
      flow.sign({ page: 1, rect: RECT });
      expect(flow.error()).toBe('Ký số thất bại: x');
      expect(api.transaction).not.toHaveBeenCalled();
    });
  });

  describe('lưu bản đã ký (ĐT §8.2)', () => {
    it('lưu lỗi ⇒ giữ mã, hiện nút lưu lại; lưu lại KHÔNG tạo giao dịch mới', fakeAsync(() => {
      const { flow, api, saved } = setup({ transaction: of(tx('COMPLETED')) });
      api.save.and.returnValues(throwError(() => problem(502, 'X', 'Không lưu được')), of({}));
      flow.sign({ page: 1, rect: RECT });
      tick(2000);
      expect(flow.phase()).toBe('saveFailed');
      expect(flow.error()).toBe('Không lưu được');
      expect(saved).not.toHaveBeenCalled();
      flow.retrySave();
      expect(api.save).toHaveBeenCalledTimes(2);
      expect(api.save.calls.argsFor(1)).toEqual([TARGET, 'T1']);
      expect(api.createTransaction).toHaveBeenCalledTimes(1);
      expect(flow.phase()).toBe('saved');
      expect(saved).toHaveBeenCalledTimes(1);
    }));
  });

  describe('409 SIGN_ALREADY_PENDING (ĐT §7.9)', () => {
    const pending = () => throwError(() => problem(409, 'SIGN_ALREADY_PENDING', 'Văn bản đang chờ xác nhận'));

    it('có giao dịch đang chờ CỦA MÌNH theo sourceRef ⇒ theo dõi tiếp', fakeAsync(() => {
      const { flow, api } = setup({ createTransaction: pending() });
      api.findTransactions.and.returnValue(
        of([tx('COMPLETED', { transactionId: 'OLD' }), tx('WAITING_CONFIRM', { transactionId: 'MINE' })]),
      );
      flow.sign({ page: 1, rect: RECT });
      expect(api.findTransactions).toHaveBeenCalledOnceWith('DTNN', 'DOC_HEADER:7:STEP1');
      expect(flow.phase()).toBe('waiting');
      expect(flow.transaction()?.transactionId).toBe('MINE');
      expect(flow.error()).toBeNull();
      flow.ngOnDestroy();
    }));

    it('không có giao dịch của mình ⇒ hiện `detail`', () => {
      const { flow } = setup({ createTransaction: pending() });
      flow.sign({ page: 1, rect: RECT });
      expect(flow.error()).toBe('Văn bản đang chờ xác nhận');
      expect(flow.phase()).toBe('ready');
    });

    it('tra cứu lỗi ⇒ vẫn hiện `detail` của 409', () => {
      const { flow } = setup({
        createTransaction: pending(),
        findTransactions: throwError(() => problem(500, 'X', 'lỗi tra cứu')),
      });
      flow.sign({ page: 1, rect: RECT });
      expect(flow.error()).toBe('Văn bản đang chờ xác nhận');
      expect(flow.phase()).toBe('ready');
    });

    it('lỗi tạo khác 409 ⇒ không tra cứu, hiện `detail`', () => {
      const { flow, api } = setup({ createTransaction: throwError(() => problem(429, 'SIGN_RATE_LIMITED', 'Thao tác quá nhanh')) });
      flow.sign({ page: 1, rect: RECT });
      expect(api.findTransactions).not.toHaveBeenCalled();
      expect(flow.error()).toBe('Thao tác quá nhanh');
    });
  });

  describe('huỷ (ĐT §7.7)', () => {
    it('"Huỷ yêu cầu ký" ⇒ gọi huỷ, báo đã huỷ, dừng hỏi', fakeAsync(() => {
      const { flow, api } = setup();
      flow.sign({ page: 1, rect: RECT });
      flow.cancelWaiting();
      expect(api.cancel).toHaveBeenCalledOnceWith('T1');
      expect(flow.error()).toBe('Đã huỷ yêu cầu ký số.');
      expect(flow.phase()).toBe('ready');
      tick(10_000);
      expect(api.transaction).not.toHaveBeenCalled();
    }));

    it('huỷ gặp 409 (đã kết thúc) ⇒ hỏi lại trạng thái thật và xử lý', fakeAsync(() => {
      const { flow, api } = setup({ cancel: throwError(() => problem(409, 'SIGN_INVALID_STATE', 'Đã kết thúc')) });
      api.transaction.and.returnValue(of(tx('COMPLETED')));
      flow.sign({ page: 1, rect: RECT });
      flow.cancelWaiting();
      expect(api.save).toHaveBeenCalledOnceWith(TARGET, 'T1');
      expect(flow.phase()).toBe('saved');
    }));

    it('đóng màn khi đang chờ ⇒ gọi huỷ', fakeAsync(() => {
      const { flow, api } = setup();
      flow.sign({ page: 1, rect: RECT });
      flow.ngOnDestroy();
      expect(api.cancel).toHaveBeenCalledOnceWith('T1');
    }));

    it('đóng màn khi không chờ ⇒ không huỷ', () => {
      const { flow, api } = setup();
      flow.ngOnDestroy();
      expect(api.cancel).not.toHaveBeenCalled();
    });
  });

  describe('đóng màn giữa chừng (M2)', () => {
    it('phản hồi tạo giao dịch về SAU khi đóng ⇒ huỷ ngay giao dịch đó, không theo dõi, không lưu', fakeAsync(() => {
      const create$ = new Subject<SimTransaction>();
      const { flow, api, saved } = setup({ createTransaction: create$ });
      flow.sign({ page: 1, rect: RECT });
      expect(flow.phase()).toBe('submitting');
      flow.ngOnDestroy();
      expect(api.cancel).not.toHaveBeenCalled();
      create$.next(tx('WAITING_CONFIRM', { transactionId: 'LATE' }));
      expect(api.cancel).toHaveBeenCalledOnceWith('LATE');
      tick(20_000);
      expect(api.transaction).not.toHaveBeenCalled();
      expect(api.save).not.toHaveBeenCalled();
      expect(saved).not.toHaveBeenCalled();
    }));

    it('giao dịch về muộn đã COMPLETED (gửi lại cùng khoá) ⇒ vẫn KHÔNG lưu và không huỷ', () => {
      const create$ = new Subject<SimTransaction>();
      const { flow, api } = setup({ createTransaction: create$ });
      flow.sign({ page: 1, rect: RECT });
      flow.ngOnDestroy();
      create$.next(tx('COMPLETED'));
      expect(api.save).not.toHaveBeenCalled();
      expect(api.cancel).not.toHaveBeenCalled();
    });

    it('lỗi tạo giao dịch về sau khi đóng ⇒ không tra cứu, không đổi trạng thái', () => {
      const create$ = new Subject<SimTransaction>();
      const { flow, api } = setup({ createTransaction: create$ });
      flow.sign({ page: 1, rect: RECT });
      flow.ngOnDestroy();
      create$.error(problem(409, 'SIGN_ALREADY_PENDING', 'đang chờ'));
      expect(api.findTransactions).not.toHaveBeenCalled();
      expect(flow.error()).toBeNull();
    });

    it('đóng khi đang chờ ⇒ huỷ (không gắn stop$), dừng hỏi; huỷ trả COMPLETED muộn cũng không lưu', fakeAsync(() => {
      const cancel$ = new Subject<SimTransaction>();
      const { flow, api } = setup({ cancel: cancel$ });
      flow.sign({ page: 1, rect: RECT });
      flow.ngOnDestroy();
      expect(api.cancel).toHaveBeenCalledOnceWith('T1');
      cancel$.next(tx('COMPLETED'));
      tick(20_000);
      expect(api.transaction).not.toHaveBeenCalled();
      expect(api.save).not.toHaveBeenCalled();
    }));

    it('đóng khi đang tra cứu giao dịch đang chờ ⇒ không theo dõi tiếp', () => {
      const find$ = new Subject<SimTransaction[]>();
      const { flow, api } = setup({
        createTransaction: throwError(() => problem(409, 'SIGN_ALREADY_PENDING', 'đang chờ')),
        findTransactions: find$,
      });
      flow.sign({ page: 1, rect: RECT });
      flow.ngOnDestroy();
      find$.next([tx('WAITING_CONFIRM', { transactionId: 'MINE' })]);
      expect(api.transaction).not.toHaveBeenCalled();
      expect(flow.phase()).toBe('submitting');
    });

    it('đóng khi đang lưu ⇒ phản hồi lưu về muộn không phát saved$', fakeAsync(() => {
      const save$ = new Subject<unknown>();
      const { flow, saved } = setup({ transaction: of(tx('COMPLETED')), save: save$ });
      flow.sign({ page: 1, rect: RECT });
      tick(2000);
      expect(flow.phase()).toBe('saving');
      flow.ngOnDestroy();
      save$.next({});
      expect(saved).not.toHaveBeenCalled();
    }));

    it('đóng khi đang nạp hồ sơ/tài liệu ⇒ phản hồi về muộn không đổi trạng thái', () => {
      const profile$ = new Subject<SignerProfile>();
      const document$ = new Subject<typeof DOC>();
      const { flow } = setup({ profile: profile$, document: document$ });
      flow.ngOnDestroy();
      profile$.next(PROFILE);
      document$.next(DOC);
      expect(flow.profile()).toBeNull();
      expect(flow.doc()).toBeNull();
    });
  });

  describe('lỗi của BE ở endpoint tạo giao dịch', () => {
    it('403 envelope chuẩn ⇒ hiện `message`, về sẵn sàng', () => {
      const { flow } = setup({
        createTransaction: throwError(
          () => new HttpErrorResponse({ status: 403, error: { message: 'Bạn không phải người ký bước này' } }),
        ),
      });
      flow.sign({ page: 1, rect: RECT });
      expect(flow.error()).toBe('Bạn không phải người ký bước này');
      expect(flow.phase()).toBe('ready');
    });

    it('409 SIGN_ALREADY_PENDING (problem+json) ⇒ theo dõi tiếp giao dịch đang chờ qua proxy GET', fakeAsync(() => {
      const { flow, api } = setup({
        createTransaction: throwError(() => problem(409, 'SIGN_ALREADY_PENDING', 'đang chờ')),
        findTransactions: of([tx('WAITING_CONFIRM', { transactionId: 'MINE' })]),
      });
      flow.sign({ page: 1, rect: RECT });
      expect(api.findTransactions).toHaveBeenCalledOnceWith('DTNN', 'DOC_HEADER:7:STEP1');
      expect(flow.phase()).toBe('waiting');
      flow.ngOnDestroy();
    }));
  });

  describe('lỗi PIN từ BE (L7)', () => {
    for (const code of ['SIM_PIN_REQUIRED', 'SIM_PIN_INVALID']) {
      it(`${code} ⇒ hiện nguyên detail, về sẵn sàng để nhập lại`, () => {
        const { flow } = setup({ createTransaction: throwError(() => problem(422, code, 'Chi tiết lỗi PIN')) });
        flow.sign({ page: 1, rect: RECT, pin: '123456' });
        expect(flow.error()).toBe('Chi tiết lỗi PIN');
        expect(flow.phase()).toBe('ready');
      });
    }
  });

  describe('409 SIM_DOCUMENT_CHANGED khi lưu (BE đổi hợp đồng)', () => {
    const changed = () => throwError(() => problem(409, 'SIM_DOCUMENT_CHANGED', 'Văn bản đã thay đổi sau khi ký'));

    it('hiện detail, KHÔNG cho "Lưu lại bản đã ký" (phase riêng, bỏ mã giao dịch)', fakeAsync(() => {
      const { flow, api, saved } = setup({ transaction: of(tx('COMPLETED')), save: changed() });
      flow.sign({ page: 1, rect: RECT });
      tick(2000);
      expect(flow.phase()).toBe('documentChanged');
      expect(flow.error()).toBe('Văn bản đã thay đổi sau khi ký');
      flow.retrySave();
      expect(api.save).toHaveBeenCalledTimes(1);
      expect(saved).not.toHaveBeenCalled();
    }));

    it('409 SIM_DOCUMENT_MISMATCH ⇒ cùng nhánh: hiện detail, không cho lưu lại', fakeAsync(() => {
      const mismatch = throwError(() => problem(409, 'SIM_DOCUMENT_MISMATCH', 'Văn bản đã ký không khớp bản của hệ thống.'));
      const { flow, api, saved } = setup({ transaction: of(tx('COMPLETED')), save: mismatch });
      flow.sign({ page: 1, rect: RECT });
      tick(2000);
      expect(flow.phase()).toBe('documentChanged');
      expect(flow.error()).toBe('Văn bản đã ký không khớp bản của hệ thống.');
      flow.retrySave();
      expect(api.save).toHaveBeenCalledTimes(1);
      expect(saved).not.toHaveBeenCalled();
    }));

    it('"Tải lại tài liệu" ⇒ nạp lại §8.1, xoá lỗi, ký lại được; giữ mẫu đang chọn', fakeAsync(() => {
      const { flow, api } = setup({ transaction: of(tx('COMPLETED')), save: changed() });
      flow.sign({ page: 1, rect: RECT });
      tick(2000);
      api.document.and.returnValue(of({ ...DOC, sourceRef: 'DOC_HEADER:7:STEP1:v2' }));
      flow.reloadDocument();
      expect(api.document).toHaveBeenCalledTimes(2);
      expect(flow.phase()).toBe('ready');
      expect(flow.error()).toBeNull();
      expect(flow.doc()?.sourceRef).toBe('DOC_HEADER:7:STEP1:v2');
      expect(flow.template()?.id).toBe('tpl-1');
      expect(flow.canSign()).toBeTrue();
    }));

    it('reloadDocument ngoài phase documentChanged ⇒ bỏ qua', () => {
      const { flow, api } = setup();
      flow.reloadDocument();
      expect(api.document).toHaveBeenCalledTimes(1);
    });

    it('sourceRef là chuỗi mờ: chỉ dùng tra cứu giao dịch đang chờ, không đi trong request tạo', () => {
      const ref = 'OPAQUE|v=9f3a/x:7';
      const { flow, api } = setup({
        document: of({ ...DOC, sourceRef: ref }),
        createTransaction: throwError(() => problem(409, 'SIGN_ALREADY_PENDING', 'đang chờ')),
      });
      flow.sign({ page: 1, rect: RECT });
      expect(JSON.stringify(api.createTransaction.calls.mostRecent().args[1])).not.toContain(ref);
      expect(api.findTransactions).toHaveBeenCalledOnceWith('DTNN', ref);
    });
  });

  it('kiểm tra chứng thư SIM cập nhật hồ sơ; lỗi hiện `detail`', () => {
    const cert = { subject: 'NGUYỄN VĂN A', serial: 's', notAfter: '2027-10-23T08:24:47Z', checkedAt: 'x' };
    const { flow, api } = setup();
    api.checkCertificate.and.returnValue(of({ ...PROFILE, simCertificate: cert }));
    flow.checkCertificate();
    expect(flow.profile()?.simCertificate?.subject).toBe('NGUYỄN VĂN A');
    api.checkCertificate.and.returnValue(throwError(() => problem(422, 'SIGN_SUBSCRIBER_NOT_REGISTERED', 'Chưa đăng ký ký số SIM')));
    flow.checkCertificate();
    expect(flow.error()).toBe('Chưa đăng ký ký số SIM');
    expect(flow.checkingCert()).toBeFalse();
  });
});
