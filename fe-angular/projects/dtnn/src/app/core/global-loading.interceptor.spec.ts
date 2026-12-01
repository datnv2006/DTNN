import { HttpContext, HttpRequest, HttpResponse, type HttpEvent, type HttpHandlerFn } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { Subject, firstValueFrom, of, throwError, type Observable } from 'rxjs';
import { GlobalLoadingInterceptor, SKIP_GLOBAL_LOADING } from './global-loading.interceptor';
import { GlobalLoadingService } from './services/global-loading.service';

/**
 * Loading toàn cục hỏng thì hỏng theo kiểu khó thấy nhất: bộ đếm lệch một nhịp và overlay **kẹt
 * lại vĩnh viễn**, người dùng không bấm được gì nữa mà console không có lỗi nào. Nên các test ở
 * đây tập trung vào chuyện *tắt* chứ không phải chuyện *bật* — mọi đường ra của request đều phải
 * trả bộ đếm về 0.
 */
describe('GlobalLoadingInterceptor', () => {
  let loading: GlobalLoadingService;

  /** Chạy interceptor trong injection context, vì nó `inject(GlobalLoadingService)`. */
  const run = (req: HttpRequest<unknown>, next: HttpHandlerFn): Observable<HttpEvent<unknown>> =>
    TestBed.runInInjectionContext(() => GlobalLoadingInterceptor(req, next));

  beforeEach(() => {
    TestBed.configureTestingModule({});
    loading = TestBed.inject(GlobalLoadingService);
  });

  it('không có request nào thì không hiện gì', () => {
    expect(loading.isReading()).toBe(false);
    expect(loading.isWriting()).toBe(false);
  });

  it('GET chỉ bật nhánh đọc — thanh progress, KHÔNG chặn thao tác', async () => {
    const next: HttpHandlerFn = () => of(new HttpResponse({ status: 200 }));
    const pending = firstValueFrom(run(new HttpRequest('GET', '/category/api/ap-domain/search'), next));

    await pending;

    expect(loading.isWriting()).toBe(false);
  });

  it('POST bật nhánh ghi — overlay chặn', () => {
    // Subject không phát gì: mô phỏng request còn đang bay.
    const next: HttpHandlerFn = () => new Subject<HttpEvent<unknown>>();
    run(new HttpRequest('POST', '/category/api/ap-domain', {}), next).subscribe();

    expect(loading.isWriting()).toBe(true);
    expect(loading.isReading()).toBe(false);
  });

  it('có SKIP_GLOBAL_LOADING thì POST chạy ngầm: không overlay, không progress', () => {
    const next: HttpHandlerFn = () => new Subject<HttpEvent<unknown>>();
    const context = new HttpContext().set(SKIP_GLOBAL_LOADING, true);
    run(new HttpRequest('POST', '/notify/api/inbox/search', {}, { context }), next).subscribe();
    run(new HttpRequest('GET', '/notify/api/inbox/unread-count', { context }), next).subscribe();

    expect(loading.isWriting()).toBe(false);
    expect(loading.isReading()).toBe(false);
  });

  it('PUT/PATCH/DELETE cũng tính là ghi', () => {
    const next: HttpHandlerFn = () => new Subject<HttpEvent<unknown>>();

    for (const method of ['PUT', 'PATCH', 'DELETE']) {
      run(new HttpRequest(method as 'PUT', '/category/api/ap-domain/1', {}), next).subscribe();
    }

    expect(loading.isWriting()).toBe(true);
  });

  it('tắt khi có response', async () => {
    const next: HttpHandlerFn = () => of(new HttpResponse({ status: 200 }));

    await firstValueFrom(run(new HttpRequest('POST', '/category/api/ap-domain', {}), next));

    expect(loading.isWriting()).toBe(false);
  });

  it('tắt cả khi request LỖI — nếu không thì overlay kẹt vĩnh viễn sau một lần 500', async () => {
    const next: HttpHandlerFn = () => throwError(() => new Error('bùm')) as Observable<HttpEvent<unknown>>;

    await expectAsync(firstValueFrom(run(new HttpRequest('POST', '/x', {}), next))).toBeRejected();

    expect(loading.isWriting()).toBe(false);
  });

  it('tắt khi component huỷ giữa chừng (unsubscribe) — takeUntilDestroyed, switchMap bỏ lượt cũ', () => {
    const next: HttpHandlerFn = () => new Subject<HttpEvent<unknown>>();
    const sub = run(new HttpRequest('GET', '/x'), next).subscribe();

    expect(loading.isReading()).toBe(true);
    sub.unsubscribe();

    expect(loading.isReading()).toBe(false);
  });

  it('nhiều request song song: cái xong trước không được tắt loading của cái còn lại', () => {
    const first = new Subject<HttpEvent<unknown>>();
    const second = new Subject<HttpEvent<unknown>>();

    run(new HttpRequest('GET', '/list'), () => first).subscribe();
    run(new HttpRequest('GET', '/count'), () => second).subscribe();

    first.complete();
    expect(loading.isReading()).toBe(true);

    second.complete();
    expect(loading.isReading()).toBe(false);
  });

  it('đọc và ghi đếm riêng: GET đang bay không làm overlay hiện lên', () => {
    const read = new Subject<HttpEvent<unknown>>();
    const write = new Subject<HttpEvent<unknown>>();

    run(new HttpRequest('GET', '/list'), () => read).subscribe();
    run(new HttpRequest('POST', '/save', {}), () => write).subscribe();

    write.complete();

    expect(loading.isWriting()).toBe(false);
    expect(loading.isReading()).toBe(true);
  });
});

describe('GlobalLoadingService', () => {
  it('stop() thừa không đẩy bộ đếm xuống âm — nếu âm thì loading không bao giờ hiện lại', () => {
    TestBed.configureTestingModule({});
    const svc = TestBed.inject(GlobalLoadingService);

    svc.stop(false);
    svc.stop(false);
    svc.start(false);

    expect(svc.isReading()).toBe(true);
  });
});
