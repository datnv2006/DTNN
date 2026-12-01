import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { SKIP_ERROR_TOAST } from '@core/silent-error.interceptor';
import type { SimCreateRequest } from '../dto/sim-sign.dto';
import { SimSignApiService } from './sim-sign-api.service';

const PIN = '987654';
const REQUEST: SimCreateRequest = { page: 1, rect: [1, 2, 3, 4], templateId: 'tpl' };
const TARGET = { baseUrl: '/config-engine/api/business-minutes', id: 7 };
const CREATE_URL = '/config-engine/api/business-minutes/7/sim-sign/transactions';

describe('SimSignApiService', () => {
  let api: SimSignApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(SimSignApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  describe('config', () => {
    it('bóc envelope chuẩn và nhớ kết quả (không gọi lại trong 5 phút)', () => {
      const seen: boolean[] = [];
      api.config().subscribe((c) => seen.push(c.pinOnWeb));
      http.expectOne('/config-engine/api/sim-sign/config').flush({ data: { enabled: true, pinOnWeb: true, sourceSystem: 'DTNN' } });
      api.config().subscribe((c) => seen.push(c.enabled));
      http.expectNone('/config-engine/api/sim-sign/config');
      expect(seen).toEqual([true, true]);
    });

    it('không lấy được cấu hình ⇒ báo lỗi lên người gọi (không giả enabled=false) và KHÔNG nhớ lỗi', () => {
      let failed: unknown;
      api.config().subscribe({ error: (e) => (failed = e) });
      http.expectOne('/config-engine/api/sim-sign/config').flush('lỗi', { status: 503, statusText: 'Unavailable' });
      expect(failed).toBeTruthy();
      api.config().subscribe();
      http.expectOne('/config-engine/api/sim-sign/config').flush({ enabled: false, pinOnWeb: false });
    });

    it('enabled chỉ true khi đúng true', () => {
      let enabled: boolean | undefined;
      api.config().subscribe((c) => (enabled = c.enabled));
      http.expectOne('/config-engine/api/sim-sign/config').flush({ data: { enabled: 'true', pinOnWeb: 1 } });
      expect(enabled).toBeFalse();
    });
  });

  describe('createTransaction (ĐT §7.4, §6.3)', () => {
    it('JSON {page, rect, templateId} tới endpoint của BE, KHÔNG gửi tệp; header Idempotency-Key; tắt toast lỗi', () => {
      api.createTransaction(TARGET, REQUEST, 'key-1').subscribe();
      const req = http.expectOne(CREATE_URL);
      expect(req.request.method).toBe('POST');
      expect(req.request.headers.get('Idempotency-Key')).toBe('key-1');
      expect(req.request.headers.has('X-Sim-Pin')).toBeFalse();
      expect(req.request.context.get(SKIP_ERROR_TOAST)).toBeTrue();
      expect(req.request.body instanceof FormData).toBeFalse();
      expect(req.request.body instanceof Blob).toBeFalse();
      expect(req.request.body).toEqual({ page: 1, rect: [1, 2, 3, 4], templateId: 'tpl' });
      req.flush({ transactionId: 'T1', status: 'WAITING_CONFIRM' });
    });

    it('không còn gọi proxy POST /sim-sign/proxy/transactions; gốc theo từng luồng', () => {
      api.createTransaction({ baseUrl: '/report/api/report-instance', id: 'x1' }, REQUEST, 'key-3').subscribe();
      http.expectNone('/config-engine/api/sim-sign/proxy/transactions');
      const req = http.expectOne('/report/api/report-instance/x1/sim-sign/transactions');
      expect(req.request.method).toBe('POST');
      req.flush({ transactionId: 'T1', status: 'PREPARED' });
    });

    it('PIN đi bằng header X-Sim-Pin duy nhất — không vào URL, body, storage', () => {
      api.createTransaction(TARGET, REQUEST, 'key-2', PIN).subscribe();
      const req = http.expectOne(CREATE_URL);
      expect(req.request.headers.get('X-Sim-Pin')).toBe(PIN);
      expect(req.request.urlWithParams).not.toContain(PIN);
      expect(JSON.stringify(req.request.body)).not.toContain(PIN);
      expect(JSON.stringify({ ...localStorage })).not.toContain(PIN);
      expect(JSON.stringify({ ...sessionStorage })).not.toContain(PIN);
      req.flush({ transactionId: 'T1', status: 'WAITING_CONFIRM' });
    });
  });

  it('polling / huỷ / tìm theo văn bản đi qua proxy, chạy ngầm (không bật loading toàn cục)', () => {
    api.transaction('T1').subscribe();
    http.expectOne('/config-engine/api/sim-sign/proxy/transactions/T1').flush({ transactionId: 'T1', status: 'PREPARED' });
    api.cancel('T1').subscribe();
    const cancel = http.expectOne('/config-engine/api/sim-sign/proxy/transactions/T1/cancel');
    expect(cancel.request.method).toBe('POST');
    cancel.flush({ transactionId: 'T1', status: 'CANCELLED' });
    let found = 0;
    api.findTransactions('DTNN', 'REF:1').subscribe((l) => (found = l.length));
    const find = http.expectOne((r) => r.url === '/config-engine/api/sim-sign/proxy/transactions');
    expect(find.request.params.get('sourceSystem')).toBe('DTNN');
    expect(find.request.params.get('sourceRef')).toBe('REF:1');
    find.flush({ content: [{ transactionId: 'T1', status: 'WAITING_CONFIRM' }] });
    expect(found).toBe(1);
  });

  it('mẫu chữ ký: data là Blob application/json; sửa không gửi ảnh thì không có phần image', async () => {
    api.saveTemplate({ name: 'Mẫu', isDefault: true }, null, 'id-1').subscribe();
    const put = http.expectOne('/config-engine/api/sim-sign/proxy/signature-templates/id-1');
    expect(put.request.method).toBe('PUT');
    const form = put.request.body as FormData;
    expect((form.get('data') as Blob).type).toBe('application/json');
    expect(JSON.parse(await (form.get('data') as Blob).text())).toEqual({ name: 'Mẫu', isDefault: true });
    expect(form.has('image')).toBeFalse();
    put.flush({ id: 'id-1' });

    api.saveTemplate({ name: 'Mới', isDefault: false }, new File([new Uint8Array(3)], 'x.png', { type: 'image/png' })).subscribe();
    const post = http.expectOne('/config-engine/api/sim-sign/proxy/signature-templates');
    expect(post.request.method).toBe('POST');
    expect((post.request.body as FormData).get('image')).toBeTruthy();
    post.flush({ id: 'id-2' });
  });

  it('ảnh mẫu tải bằng HttpClient dạng blob (không `<img src>` tới API)', () => {
    api.templateImage('id-1').subscribe();
    const req = http.expectOne('/config-engine/api/sim-sign/proxy/signature-templates/id-1/image');
    expect(req.request.responseType).toBe('blob');
    req.flush(new Blob(['x'], { type: 'image/png' }));
  });

  it('tài liệu (8.1) / lưu (8.2) theo gốc từng luồng; nhận cả dạng có và không có envelope', () => {
    const target = { baseUrl: '/report/api/report-instance', id: 12 };
    const docs: string[] = [];
    api.document(target).subscribe((d) => docs.push(d.tenFile));
    http.expectOne('/report/api/report-instance/12/sim-sign/document').flush({ tenFile: 'a.pdf', pdfBase64: 'x' });
    api.document(target).subscribe((d) => docs.push(d.tenFile));
    http.expectOne('/report/api/report-instance/12/sim-sign/document').flush({ data: { tenFile: 'b.pdf', pdfBase64: 'x' } });
    expect(docs).toEqual(['a.pdf', 'b.pdf']);

    api.save(target, 'T1').subscribe();
    const save = http.expectOne('/report/api/report-instance/12/sim-sign/save');
    expect(save.request.method).toBe('POST');
    expect(save.request.body).toEqual({ maGiaoDich: 'T1' });
    save.flush({});
  });
});
