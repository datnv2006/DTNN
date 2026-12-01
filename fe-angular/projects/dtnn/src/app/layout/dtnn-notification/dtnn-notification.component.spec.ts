import { signal } from '@angular/core';
import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { of, Subject } from 'rxjs';
import { DtnnNotificationComponent } from './dtnn-notification.component';
import { DtnnNotificationService } from './dtnn-notification.service';
import type { InboxNotification } from './notification.dto';

const item = (overrides: Partial<InboxNotification> = {}): InboxNotification => ({
  id: '1',
  eventCode: 'EVT',
  title: 'Tiêu đề',
  body: 'Nội dung',
  contentType: 'TEXT',
  correlationId: null,
  createdAt: '2026-10-12T00:00:00Z',
  readAt: null,
  link: null,
  ...overrides,
});

describe('DtnnNotificationComponent', () => {
  let fixture: ComponentFixture<DtnnNotificationComponent>;
  let router: Router;
  let markRead: jasmine.Spy;
  let navigate: jasmine.Spy;
  let closed: jasmine.Spy;

  function setup(items: InboxNotification[]): void {
    markRead = jasmine.createSpy('markRead').and.returnValue(of(true));
    const service = {
      notificationRefresh$: new Subject<void>(),
      unreadCount: signal(items.length),
      unreadCountError: signal(false),
      search: () =>
        of({ content: items, pageNumber: 0, pageSize: 20, totalPages: 1, totalElements: items.length, numberOfElements: items.length }),
      markRead,
      refreshUnreadCount: () => of(0),
    };
    TestBed.configureTestingModule({
      imports: [DtnnNotificationComponent],
      providers: [provideRouter([{ path: 'report', children: [] }]), { provide: DtnnNotificationService, useValue: service }],
    });
    router = TestBed.inject(Router);
    navigate = spyOn(router, 'navigateByUrl').and.resolveTo(true);
    fixture = TestBed.createComponent(DtnnNotificationComponent);
    closed = jasmine.createSpy('close');
    fixture.componentInstance.notificationClosed.subscribe(closed);
    fixture.detectChanges();
  }

  it('không có link: chỉ đánh dấu đã đọc, không điều hướng, không đóng panel', () => {
    setup([item()]);
    fixture.componentInstance.open(item());
    expect(markRead).toHaveBeenCalledWith('1');
    expect(navigate).not.toHaveBeenCalled();
    expect(closed).not.toHaveBeenCalled();
  });

  it('link thuộc route của app: navigateByUrl ngay và đóng panel', () => {
    setup([item()]);
    fixture.componentInstance.open(item({ link: '/report/viewer/BC_X?instanceId=45' }));
    expect(navigate).toHaveBeenCalledOnceWith('/report/viewer/BC_X?instanceId=45');
    expect(closed).toHaveBeenCalledTimes(1);
  });

  it('link không an toàn (//evil.com): chỉ đánh dấu đã đọc', () => {
    setup([item()]);
    fixture.componentInstance.open(item({ link: '//evil.com' }));
    expect(navigate).not.toHaveBeenCalled();
    expect(closed).not.toHaveBeenCalled();
  });

  it('Enter ở nút "Đánh dấu đã đọc" không mở màn của thẻ', () => {
    setup([item({ link: '/report/viewer/BC_X' })]);
    const button = fixture.nativeElement.querySelector('.notification-item__read button') as HTMLButtonElement;
    button.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }));
    expect(navigate).not.toHaveBeenCalled();
  });

  it('Enter/Space ở nút mở thẻ (trình duyệt phát click) thì mở màn', () => {
    setup([item({ link: '/report/viewer/BC_X' })]);
    const open = fixture.nativeElement.querySelector('.notification-item__open') as HTMLButtonElement;
    expect(open.type).toBe('button');
    open.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true }));
    expect(navigate).not.toHaveBeenCalled();
    open.click();
    expect(navigate).toHaveBeenCalledOnceWith('/report/viewer/BC_X');
  });

  it('thẻ không mang role tương tác (nút thật nằm bên trong)', () => {
    setup([item()]);
    const card = fixture.nativeElement.querySelector('article') as HTMLElement;
    expect(card.hasAttribute('role')).toBeFalse();
    expect(card.hasAttribute('tabindex')).toBeFalse();
  });

  it('click vào <a> trong nội dung HTML không mở màn của thẻ', () => {
    setup([item({ contentType: 'HTML', body: '<a href="#x">xem</a>', link: '/report/viewer/BC_X' })]);
    const anchor = fixture.nativeElement.querySelector('.notification-item__body a') as HTMLAnchorElement;
    anchor.addEventListener('click', (event) => event.preventDefault());
    anchor.click();
    expect(navigate).not.toHaveBeenCalled();
  });
});
