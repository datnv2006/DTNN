import { HttpBackend } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { AppHttpApiService } from '@core/http-api.service';
import { TokenService } from '@core/services/token.service';
import { TranslateService } from '@ngx-translate/core';
import { EMPTY, of, throwError } from 'rxjs';
import { GoodsRow } from '../constants/goods-attribute.const';
import { GoodsAttributeService } from './goods-attribute.service';

describe('GoodsAttributeService — Tên hàng / Quy cách từ MỘT request goods/search', () => {
  let service: GoodsAttributeService;
  let http: jasmine.SpyObj<AppHttpApiService>;

  const rows: GoodsRow[] = [
    { id: 10, name: 'Áo phao', parentId: null },
    { id: 20, name: 'Áo phao người lớn', parentId: 10 },
    { id: 21, name: 'Áo phao trẻ em', parentId: 10 },
  ];

  beforeEach(() => {
    http = jasmine.createSpyObj<AppHttpApiService>('AppHttpApiService', ['post', 'get']);
    http.post.and.returnValue(of({ content: rows } as never));

    TestBed.configureTestingModule({
      providers: [
        GoodsAttributeService,
        { provide: AppHttpApiService, useValue: http },
        { provide: HttpBackend, useValue: { handle: () => EMPTY } },
        { provide: TokenService, useValue: { getAccessToken: () => null } },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    service = TestBed.inject(GoodsAttributeService);
  });

  it('Tên hàng chỉ lấy dòng parentId null; Quy cách lấy theo parentId = Tên hàng', () => {
    let names: number[] = [];
    let specs: number[] = [];
    service.getGoodsOptions(2).subscribe((o) => (names = o.map((x) => x.value)));
    service.getSpecOptions(2, 10).subscribe((o) => (specs = o.map((x) => x.value)));

    expect(names).toEqual([0, 10]);
    expect(specs).toEqual([0, 20, 21]);
  });

  it('cùng Loại hàng ⇒ chỉ 1 request cho cả Tên hàng lẫn Quy cách; khác Loại hàng ⇒ request riêng', () => {
    service.getGoodsOptions(2).subscribe();
    service.getSpecOptions(2, 10).subscribe();
    service.getSpecOptions(2, 10).subscribe();
    expect(http.post).toHaveBeenCalledTimes(1);

    service.getGoodsOptions(3).subscribe();
    expect(http.post).toHaveBeenCalledTimes(2);
    const body = http.post.calls.mostRecent().args[1] as { filter: { goodsCategoryId: number | null; status: number } };
    expect(body.filter).toEqual({ status: 1, goodsCategoryId: 3 });
  });

  it('request lỗi ⇒ chỉ còn "Tất cả" và KHÔNG giữ lỗi trong cache (lần sau gọi lại)', () => {
    http.post.and.returnValue(throwError(() => new Error('net')));
    let names: number[] = [];
    service.getGoodsOptions(2).subscribe((o) => (names = o.map((x) => x.value)));
    expect(names).toEqual([0]);

    http.post.and.returnValue(of({ content: rows } as never));
    service.getGoodsOptions(2).subscribe((o) => (names = o.map((x) => x.value)));
    expect(names).toEqual([0, 10]);
    expect(http.post).toHaveBeenCalledTimes(2);
  });
});
