import { HttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { AppHttpApiService } from '@core/http-api.service';
import { of } from 'rxjs';
import { GoodsCategoryDto, GoodsCategorySaveRequest } from '../dto/goods-category.dto';
import { GoodsCategoryService } from './goods-category.service';

describe('GoodsCategoryService', () => {
  let service: GoodsCategoryService;
  let http: jasmine.SpyObj<AppHttpApiService>;

  beforeEach(() => {
    http = jasmine.createSpyObj<AppHttpApiService>('AppHttpApiService', ['post', 'put']);
    http.post.and.returnValue(of({} as never));
    http.put.and.returnValue(of({} as never));

    TestBed.configureTestingModule({
      providers: [
        GoodsCategoryService,
        { provide: AppHttpApiService, useValue: http },
        { provide: HttpClient, useValue: {} },
      ],
    });
    service = TestBed.inject(GoodsCategoryService);
  });

  const base: GoodsCategorySaveRequest = {
    categoryName: '  Lương   thực ',
    ministryCode: 'BTC',
    purpose: 'BAO_QUAN',
    purposeOther: 'chữ thừa',
  };

  it('create() gửi categoryCode nhập tay, chỉ trim hai đầu', () => {
    service.create({ ...base, categoryCode: '  VT  CHCN ' }).subscribe();

    const payload = http.post.calls.mostRecent().args[1] as GoodsCategoryDto;
    expect(payload.categoryCode).toBe('VT  CHCN');
    expect(payload.categoryName).toBe('Lương thực');
  });

  it('purpose khác KHAC thì purposeOther bị xoá (null) khỏi payload', () => {
    service.update({ ...base, id: 1 }).subscribe();

    const payload = http.put.calls.mostRecent().args[1] as GoodsCategoryDto;
    expect(payload.purpose).toBe('BAO_QUAN');
    expect(payload.purposeOther).toBeNull();
  });

  it('purpose = KHAC thì purposeOther được trim và gửi đi', () => {
    service.create({ ...base, purpose: 'KHAC', purposeOther: '  Phục vụ   lễ hội ' }).subscribe();

    const payload = http.post.calls.mostRecent().args[1] as GoodsCategoryDto;
    expect(payload.purpose).toBe('KHAC');
    expect(payload.purposeOther).toBe('Phục vụ lễ hội');
  });

  it('search() gửi purpose trong filter, bỏ trống thì undefined', () => {
    service.search({ page: 1, pageSize: 10, purpose: 'DU_TRU' }).subscribe();
    let body = http.post.calls.mostRecent().args[1] as { filter: { purpose?: string } };
    expect(body.filter.purpose).toBe('DU_TRU');

    service.search({ page: 1, pageSize: 10, purpose: '' }).subscribe();
    body = http.post.calls.mostRecent().args[1] as { filter: { purpose?: string } };
    expect(body.filter.purpose).toBeUndefined();
  });
});
