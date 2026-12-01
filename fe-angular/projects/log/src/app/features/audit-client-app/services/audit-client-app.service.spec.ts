import { TestBed } from '@angular/core/testing';
import { apiLog } from '@core/api.log.const';
import { AppHttpApiService } from '@core/http-api.service';
import { of } from 'rxjs';
import { AuditClientAppService } from './audit-client-app.service';

/**
 * `HttpApiService` KHÔNG tự nối query string và chỉ thay `{key}` trong URL — nên test đúng thứ dễ sai
 * thầm lặng: URL/body đưa xuống tầng HTTP (lọc rỗng bị bỏ, page 1-based, sort có tie-break).
 */
describe('AuditClientAppService', () => {
  let service: AuditClientAppService;
  let http: jasmine.SpyObj<AppHttpApiService>;

  beforeEach(() => {
    http = jasmine.createSpyObj<AppHttpApiService>('AppHttpApiService', ['get', 'post', 'put', 'delete']);
    http.get.and.returnValue(of([]) as never);
    http.post.and.returnValue(of({}) as never);
    http.put.and.returnValue(of({}) as never);
    http.delete.and.returnValue(of('ok') as never);
    TestBed.configureTestingModule({ providers: [{ provide: AppHttpApiService, useValue: http }] });
    service = TestBed.inject(AuditClientAppService);
  });

  it('search: bỏ điều kiện rỗng, giữ status 0, page 1-based, sort mặc định kèm tie-break id', () => {
    service.search({ page: 1, pageSize: 10, keyword: '   ', status: 0 }).subscribe();

    const [, body, url] = http.post.calls.mostRecent().args as unknown as [
      null,
      { filter: Record<string, unknown>; pagination: unknown; sorts: { field: string; direction: string }[] },
      string,
    ];
    expect(url).toBe('/log/api/audit-client-app/search');
    expect(body.filter['keyword']).toBeUndefined();
    expect(body.filter['status']).toBe(0);
    expect(body.pagination).toEqual({ page: 1, size: 10 });
    expect(body.sorts).toEqual([
      { field: 'updatedAt', direction: 'DESC' },
      { field: 'id', direction: 'DESC' },
    ]);
  });

  it('search: trim + gộp khoảng trắng từ khoá, status null không gửi', () => {
    service
      .search({ page: 2, pageSize: 5, keyword: '  fpt   web ', status: null, sortField: 'appCode', sortDirection: 'asc' })
      .subscribe();

    const body = http.post.calls.mostRecent().args[1] as unknown as {
      filter: Record<string, unknown>;
      sorts: { field: string; direction: string }[];
    };
    expect(body.filter['keyword']).toBe('fpt web');
    expect(body.filter['status']).toBeUndefined();
    expect(body.sorts[0]).toEqual({ field: 'appCode', direction: 'ASC' });
  });

  it('list gọi endpoint danh sách đầy đủ', () => {
    service.list().subscribe();
    expect(http.get.calls.mostRecent().args[1]).toBe(apiLog.auditClientApp.list);
    expect(apiLog.auditClientApp.list).toBe('/log/api/audit-client-app/list');
  });

  it('getById thay {id} qua opts', () => {
    service.getById(3).subscribe();
    expect(http.get.calls.mostRecent().args[1]).toBe('/log/api/audit-client-app/{id}');
    expect((http.get.calls.mostRecent().args[2] as { id: number }).id).toBe(3);
  });

  it('create/update gửi nguyên body ghi tới đúng URL', () => {
    const dto = { appCode: 'APP_A', appName: 'A', description: null, status: 1 };
    service.create(dto).subscribe();
    expect(http.post.calls.mostRecent().args[1]).toEqual(dto as never);
    expect(http.post.calls.mostRecent().args[2]).toBe('/log/api/audit-client-app/create');

    service.update(7, dto).subscribe();
    expect(http.put.calls.mostRecent().args[1]).toEqual(dto as never);
    expect(http.put.calls.mostRecent().args[2]).toBe('/log/api/audit-client-app/update/{id}');
    expect((http.put.calls.mostRecent().args[3] as { id: number }).id).toBe(7);
  });

  it('delete gọi endpoint xoá mềm theo id và trả câu thông báo của backend', (done) => {
    service.delete(9).subscribe((msg) => {
      expect(msg).toBe('ok');
      done();
    });
    expect(http.delete.calls.mostRecent().args[1]).toBe('/log/api/audit-client-app/delete/{id}');
    expect((http.delete.calls.mostRecent().args[2] as { id: number }).id).toBe(9);
  });
});
