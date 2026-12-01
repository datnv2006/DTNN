import { TestBed } from '@angular/core/testing';
import { CommonDialogService } from '@cdtnn-core/ui';
import { of } from 'rxjs';
import { HttpLogFacade, toLocalDateTimeParam } from './http-log.facade';
import { HttpLogService } from './services/http-log.service';
import { HttpLogStore } from './store/http-log.store';

/**
 * Bám lỗi tester báo 13/10/2026 (màn Log lượt gọi HTTP):
 *  - #6: thoát chế độ Xem trọn vết phải trả sắp xếp Bắt đầu giảm dần.
 *  - #3/#7: tham số thời gian gửi `LocalDateTime` tới GIÂY, giờ 24h, không offset.
 */
describe('HttpLogFacade', () => {
  let facade: HttpLogFacade;
  let store: HttpLogStore;
  let search: jasmine.Spy;

  beforeEach(() => {
    search = jasmine.createSpy('search').and.returnValue(of({ content: [], totalElements: 0 }));
    TestBed.configureTestingModule({
      providers: [
        HttpLogFacade,
        HttpLogStore,
        { provide: HttpLogService, useValue: { search, getDetail: jasmine.createSpy('getDetail') } },
        { provide: CommonDialogService, useValue: { openDialog: jasmine.createSpy('openDialog') } },
      ],
    });
    facade = TestBed.inject(HttpLogFacade);
    store = TestBed.inject(HttpLogStore);
  });

  const lastParams = (): Record<string, unknown> => search.calls.mostRecent().args[0];

  it('toLocalDateTimeParam ra yyyy-MM-ddTHH:mm:ss theo giờ máy, 24h, không offset', () => {
    expect(toLocalDateTimeParam(new Date(2026, 9, 13, 21, 10, 5))).toBe('2026-10-13T21:10:05');
    expect(toLocalDateTimeParam(new Date(2026, 0, 2, 9, 0, 0))).toBe('2026-01-02T09:00:00');
  });

  it('defaultRange: từ 00:00:00 hôm trước tới 23:59:59 hôm nay', () => {
    const { startedAtFrom, startedAtTo } = facade.defaultRange();
    expect(toLocalDateTimeParam(startedAtFrom)).toMatch(/T00:00:00$/);
    expect(toLocalDateTimeParam(startedAtTo)).toMatch(/T23:59:59$/);
    expect(startedAtTo.getDate()).toBe(new Date().getDate());
  });

  it('init gửi khoảng thời gian mặc định', () => {
    facade.init();
    expect(lastParams()['startedAtFrom']).toMatch(/T00:00:00$/);
    expect(lastParams()['startedAtTo']).toMatch(/T23:59:59$/);
  });

  it('traceByRequestId: bỏ khoảng thời gian, sắp Bắt đầu tăng dần', () => {
    facade.traceByRequestId('rq-1');
    expect(facade.isTracing()).toBeTrue();
    expect(lastParams()['requestId']).toBe('rq-1');
    expect(lastParams()['startedAtFrom']).toBeUndefined();
    expect(lastParams()['sortDirection']).toBe('ASC');
  });

  it('search bỏ Mã request sau trọn vết ⇒ thoát trọn vết, trả sắp Bắt đầu giảm dần', () => {
    facade.traceByRequestId('rq-1');
    facade.search({ startedAtFrom: '2026-10-12T00:00:00', startedAtTo: '2026-10-13T23:59:59' });
    expect(facade.isTracing()).toBeFalse();
    expect(store.getSortField()).toBe('startedAt');
    expect(lastParams()['sortDirection']).toBe('DESC');
  });

  it('search còn giữ Mã request ⇒ vẫn trọn vết, giữ thứ tự tăng dần', () => {
    facade.traceByRequestId('rq-1');
    facade.search({ requestId: 'rq-1', origin: 'CLIENT' });
    expect(facade.isTracing()).toBeTrue();
    expect(lastParams()['sortDirection']).toBe('ASC');
  });

  it('reset thoát trọn vết', () => {
    facade.traceByRequestId('rq-1');
    facade.reset();
    expect(facade.isTracing()).toBeFalse();
    expect(lastParams()['sortDirection']).toBe('DESC');
  });
});
