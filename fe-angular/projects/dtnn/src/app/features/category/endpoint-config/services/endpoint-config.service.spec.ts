import type { HttpHeaders } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { AppHttpApiService } from '@core/http-api.service';
import { TranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { EndpointConfigService } from './endpoint-config.service';

/**
 * Khóa hình dạng payload gửi lên `/endpoint-config`.
 *
 * Ca quan trọng nhất: ô lọc bỏ trống KHÔNG được gửi lên. `active` là số, nên kiểm bằng
 * `if (params.active)` là nuốt mất giá trị 0 — lọc "Tạm ngưng" sẽ ra toàn bộ danh sách.
 */
describe('EndpointConfigService — payload', () => {
  let service: EndpointConfigService;
  let http: jasmine.SpyObj<AppHttpApiService>;

  beforeEach(() => {
    http = jasmine.createSpyObj<AppHttpApiService>('AppHttpApiService', [
      'post',
      'get',
      'put',
      'delete',
    ]);
    TestBed.configureTestingModule({
      providers: [
        EndpointConfigService,
        { provide: AppHttpApiService, useValue: http },
        { provide: TranslateService, useValue: { currentLang: 'vi' } },
      ],
    });
    service = TestBed.inject(EndpointConfigService);
  });

  const lastPost = (): Record<string, unknown> =>
    http.post.calls.mostRecent().args[1] as Record<string, unknown>;

  it('lọc "Tạm ngưng" (active = 0) vẫn được gửi lên, không bị coi là bỏ trống', () => {
    http.post.and.returnValue(of({ content: [], totalElements: 0, totalPages: 0, pageSize: 10 }));

    service.search({ page: 1, pageSize: 10, active: 0 }).subscribe();

    expect((lastPost()['filter'] as Record<string, unknown>)['active']).toBe(0);
  });

  it('ô lọc bỏ trống thì KHÔNG gửi lên, tránh lọc rỗng cắt hết dữ liệu', () => {
    http.post.and.returnValue(of({ content: [], totalElements: 0, totalPages: 0, pageSize: 10 }));

    service.search({ page: 1, pageSize: 10, keyword: null, endpointType: null, active: null }).subscribe();

    expect(lastPost()['filter']).toEqual({});
  });

  // Backend chọn messages_vi / messages theo header này; thiếu thì toast lỗi theo ngôn ngữ TRÌNH DUYỆT.
  it('gửi Accept-Language theo ngôn ngữ giao diện để thông báo lỗi của backend đúng ngôn ngữ', () => {
    http.post.and.returnValue(of({}));

    service
      .create({ code: 'A', endpointType: 'EXTERNAL_SEND', baseUrl: 'http://x', httpMethod: 'POST', active: 1 })
      .subscribe();

    const options = http.post.calls.mostRecent().args[3] as { headers: HttpHeaders };
    expect(options.headers.get('Accept-Language')).toBe('vi');
  });

  it('sắp xếp mặc định theo mã tăng dần', () => {
    http.post.and.returnValue(of({ content: [], totalElements: 0, totalPages: 0, pageSize: 10 }));

    service.search({ page: 2, pageSize: 20 }).subscribe();

    expect(lastPost()['sorts']).toEqual([{ field: 'code', direction: 'ASC' }]);
    expect(lastPost()['pagination']).toEqual({ page: 2, size: 20 });
  });

  it('tạo mới đi POST, cập nhật đi PUT', () => {
    http.post.and.returnValue(of({}));
    http.put.and.returnValue(of({}));

    service
      .create({ code: 'A', endpointType: 'EXTERNAL_SEND', baseUrl: 'http://x', httpMethod: 'POST', active: 1 })
      .subscribe();
    expect(http.post).toHaveBeenCalled();

    service
      .update({ id: 3, code: 'A', endpointType: 'EXTERNAL_SEND', baseUrl: 'http://x', httpMethod: 'POST', active: 1 })
      .subscribe();
    expect(http.put.calls.mostRecent().args[1]).toEqual(
      jasmine.objectContaining({ id: 3 }) as never,
    );
  });

  it('tra "Dùng ở" gọi GET kèm id', () => {
    http.get.and.returnValue(of([]));

    service.usedBy(4).subscribe();

    expect(http.get.calls.mostRecent().args[2]).toEqual(
      jasmine.objectContaining({ id: 4 }) as never,
    );
  });

  it('ngừng hoạt động gọi DELETE kèm id', () => {
    http.delete.and.returnValue(of(undefined));

    service.deactivate(9).subscribe();

    expect(http.delete.calls.mostRecent().args[2]).toEqual(
      jasmine.objectContaining({ id: 9 }) as never,
    );
  });
});
