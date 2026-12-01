import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { HttpLogFacade } from '../../http-log.facade';
import { HttpLogListComponent } from './http-log-list.component';

/**
 * Bám lỗi tester báo 13/10/2026 (màn Log lượt gọi HTTP):
 *  - #2: Từ thời điểm > Đến thời điểm phải báo lỗi, không tìm.
 *  - #6: thoát trọn vết với 2 ô thời gian trống ⇒ trả khoảng mặc định.
 *  - #8: dòng không có Mã request KHÔNG hiện nút Xem trọn vết.
 */
describe('HttpLogListComponent', () => {
  let fixture: ComponentFixture<HttpLogListComponent>;
  let component: HttpLogListComponent;
  let facade: jasmine.SpyObj<HttpLogFacade>;
  const range = {
    startedAtFrom: new Date(2026, 9, 12, 0, 0, 0),
    startedAtTo: new Date(2026, 9, 13, 23, 59, 59),
  };

  beforeEach(async () => {
    facade = jasmine.createSpyObj<HttpLogFacade>('HttpLogFacade', [
      'init',
      'destroy',
      'search',
      'reset',
      'traceByRequestId',
      'defaultRange',
      'isTracing',
      'changePage',
      'changeSort',
      'openDetail',
    ]);
    facade.defaultRange.and.returnValue(range);
    facade.isTracing.and.returnValue(false);
    Object.assign(facade, {
      list: signal([]),
      totalRecords: signal(0),
      loading: signal(false),
      currentPage: signal(0),
      pageSize: signal(10),
    });

    await TestBed.configureTestingModule({
      imports: [HttpLogListComponent, TranslateModule.forRoot()],
    })
      .overrideComponent(HttpLogListComponent, { set: { providers: [{ provide: HttpLogFacade, useValue: facade }] } })
      .compileComponents();

    fixture = TestBed.createComponent(HttpLogListComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('Từ > Đến: báo lỗi, không gọi tìm kiếm', () => {
    component.filterForm.patchValue({
      startedAtFrom: new Date(2026, 9, 9, 9, 0, 0),
      startedAtTo: new Date(2026, 9, 9, 8, 0, 0),
    });
    component.handleSearch();
    expect(component.dateRangeError()).toBe('httpLog.validation.dateRange');
    expect(facade.search).not.toHaveBeenCalled();
  });

  it('Từ = Đến: hợp lệ, gửi đúng giây theo giờ 24h', () => {
    const t = new Date(2026, 9, 13, 21, 10, 0);
    component.filterForm.patchValue({ startedAtFrom: t, startedAtTo: t });
    component.handleSearch();
    expect(component.dateRangeError()).toBeNull();
    const c = facade.search.calls.mostRecent().args[0];
    expect(c.startedAtFrom).toBe('2026-10-13T21:10:00');
    expect(c.startedAtTo).toBe('2026-10-13T21:10:00');
  });

  it('thoát trọn vết (đã xoá Mã request, 2 ô thời gian trống) ⇒ trả khoảng mặc định', () => {
    facade.isTracing.and.returnValue(true);
    component.filterForm.patchValue({ requestId: '', startedAtFrom: null, startedAtTo: null });
    component.handleSearch();
    const c = facade.search.calls.mostRecent().args[0];
    expect(c.startedAtFrom).toBe('2026-10-12T00:00:00');
    expect(c.startedAtTo).toBe('2026-10-13T23:59:59');
    expect(component.filterForm.getRawValue().startedAtFrom).toEqual(range.startedAtFrom);
  });

  it('đang trọn vết, còn Mã request ⇒ KHÔNG tự điền khoảng thời gian', () => {
    facade.isTracing.and.returnValue(true);
    component.filterForm.patchValue({ requestId: 'rq-1', startedAtFrom: null, startedAtTo: null });
    component.handleSearch();
    const c = facade.search.calls.mostRecent().args[0];
    expect(c.requestId).toBe('rq-1');
    expect(c.startedAtFrom).toBeUndefined();
  });

  it('ô Từ/Đến hiện cố định dd/MM/yyyy HH:mm:ss 24 giờ, không AM/PM', async () => {
    component.filterForm.patchValue({
      startedAtFrom: new Date(2026, 9, 13, 9, 0, 0),
      startedAtTo: new Date(2026, 9, 13, 21, 10, 5),
    });
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;
    const from = el.querySelector<HTMLInputElement>('#http-log-startedAtFrom');
    const to = el.querySelector<HTMLInputElement>('#http-log-startedAtTo');
    expect(from?.value).toBe('13/10/2026 09:00:00');
    expect(to?.value).toBe('13/10/2026 21:10:05');
  });

  it('dòng không có Mã request: không có mục Xem trọn vết nào (ẩn, không làm mờ)', () => {
    expect(component.noItems).toHaveSize(0);
    expect(component.traceItems.some((i) => i.disabled)).toBeFalse();
  });
});
