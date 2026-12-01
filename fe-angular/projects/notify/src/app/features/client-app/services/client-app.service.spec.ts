import { TestBed } from '@angular/core/testing';
import { apiNotify } from '@core/api.notify.const';
import { AppHttpApiService } from '@core/http-api.service';
import { of } from 'rxjs';
import { ClientAppService } from './client-app.service';

/**
 * `HttpApiService` KHÔNG tự nối query string và chỉ thay `{key}` trong URL — nên test đúng thứ
 * dễ sai thầm lặng: URL/body đưa xuống tầng HTTP (lọc rỗng bị bỏ, sort có tie-break, loại AP_DOMAIN).
 */
describe('ClientAppService', () => {
  let service: ClientAppService;
  let http: jasmine.SpyObj<AppHttpApiService>;

  beforeEach(() => {
    http = jasmine.createSpyObj<AppHttpApiService>('AppHttpApiService', ['get', 'post', 'put', 'delete']);
    http.get.and.returnValue(of([]) as never);
    http.post.and.returnValue(of({}) as never);
    http.put.and.returnValue(of({}) as never);
    http.delete.and.returnValue(of(undefined) as never);
    TestBed.configureTestingModule({ providers: [{ provide: AppHttpApiService, useValue: http }] });
    service = TestBed.inject(ClientAppService);
  });

  it('search: bỏ điều kiện rỗng, page 1-based, sort mặc định kèm tie-break id', () => {
    service.search({ page: 1, pageSize: 10, keyword: '  ', channelCode: 'MOBILE', status: 0 }).subscribe();

    const [, body, url] = http.post.calls.mostRecent().args as unknown as [
      null,
      { filter: Record<string, unknown>; pagination: unknown; sorts: { field: string; direction: string }[] },
      string,
    ];
    expect(url).toBe(apiNotify.clientApp.search);
    expect(body.filter['keyword']).toBeUndefined();
    expect(body.filter['channelCode']).toBe('MOBILE');
    expect(body.filter['status']).toBe(0);
    expect(body.pagination).toEqual({ page: 1, size: 10 });
    expect(body.sorts).toEqual([
      { field: 'updatedAt', direction: 'DESC' },
      { field: 'id', direction: 'DESC' },
    ]);
  });

  it('create/update gửi nguyên body ghi tới đúng URL', () => {
    const dto = {
      appCode: 'APP_A',
      appName: 'A',
      channelCode: 'WEB',
      baseUrl: null,
      moduleCodes: ['DOC'],
      status: 1,
    };
    service.create(dto).subscribe();
    expect(http.post.calls.mostRecent().args[1]).toEqual(dto as never);
    expect(http.post.calls.mostRecent().args[2]).toBe(apiNotify.clientApp.create);

    service.update(7, dto).subscribe();
    expect(http.put.calls.mostRecent().args[2]).toBe(apiNotify.clientApp.update);
    expect((http.put.calls.mostRecent().args[3] as { id: number }).id).toBe(7);
  });

  it('delete gọi endpoint xoá mềm theo id', () => {
    service.delete(9).subscribe();
    expect(http.delete.calls.mostRecent().args[1]).toBe(apiNotify.clientApp.delete);
    expect((http.delete.calls.mostRecent().args[2] as { id: number }).id).toBe(9);
  });

  it('loadModules: đúng loại AP_DOMAIN NOTIFY_MODULE', () => {
    service.loadModules().subscribe();
    expect((http.get.calls.mostRecent().args[2] as { type: string }).type).toBe('NOTIFY_MODULE');
  });
});
