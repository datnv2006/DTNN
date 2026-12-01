import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { ConnectionFacade } from './connection.facade';
import { ConnectionService } from './services/connection.service';
import { ConnectionStore } from './store/connection.store';

/**
 * Rule/frontend-angular.md §13: facade là tầng điều phối -> bắt buộc có spec.
 *
 * Ba điểm dễ sai nhất được khoá ở đây:
 *  - trang gửi lên backend là **1-based** trong khi store đếm **0-based** (Rule §6);
 *  - đổi điều kiện lọc phải **về trang 1** (Rule §11.6);
 *  - API lỗi thì phải tắt cờ loading, không để bảng quay mãi.
 */
describe('ConnectionFacade', () => {
  let facade: ConnectionFacade;
  let store: ConnectionStore;
  let service: jasmine.SpyObj<ConnectionService>;
  let dialogService: jasmine.SpyObj<CommonDialogService>;
  let toastService: jasmine.SpyObj<ToastService>;

  const emptyPage = { content: [], totalElements: 0, totalPages: 0, pageNumber: 0, pageSize: 10, numberOfElements: 0 };

  beforeEach(() => {
    service = jasmine.createSpyObj<ConnectionService>('ConnectionService', ['search', 'delete']);
    dialogService = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    toastService = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warn', 'error']);
    service.search.and.returnValue(of(emptyPage));
    dialogService.openDialog.and.returnValue(of({} as never));

    TestBed.configureTestingModule({
      providers: [
        ConnectionStore,
        ConnectionFacade,
        { provide: ConnectionService, useValue: service },
        { provide: CommonDialogService, useValue: dialogService },
        { provide: ToastService, useValue: toastService },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });

    facade = TestBed.inject(ConnectionFacade);
    store = TestBed.inject(ConnectionStore);
  });

  it('init() gọi search với trang 1 (store đếm từ 0, backend đếm từ 1)', () => {
    facade.init();

    expect(service.search).toHaveBeenCalledTimes(1);
    expect(service.search.calls.mostRecent().args[0].page).toBe(1);
  });

  it('changePage() chuyển trang 1-based của paginator sang store 0-based và gửi đúng trang BE', () => {
    facade.init();
    facade.changePage({ currentPage: 2, recordPerPage: 20 } as never);

    const params = service.search.calls.mostRecent().args[0];
    expect(store.getCurrentPage()).toBe(1);
    expect(params.page).toBe(2);
    expect(params.pageSize).toBe(20);
  });

  it('thông báo bản ghi hết hiệu lực và không mở xác nhận hoặc gọi API xóa', () => {
    facade.confirmDelete({ reportConnectionId: 1, status: 0 } as never);

    expect(toastService.warn).toHaveBeenCalledWith('common.recordInactive');
    expect(dialogService.openDialog).not.toHaveBeenCalled();
    expect(service.delete).not.toHaveBeenCalled();
  });

  it('sau khi xóa mềm thành công, thông báo bản ghi đã hết hiệu lực', () => {
    facade.confirmDelete({ reportConnectionId: 1, status: 1 } as never);

    service.delete.and.returnValue(of(void 0));
    const dialogConfig = dialogService.openDialog.calls.mostRecent().args[1] as {
      submitHandler: (dialogRef: never) => void;
    };
    dialogConfig.submitHandler({ close: jasmine.createSpy('close') } as never);

    expect(service.delete).toHaveBeenCalledWith(1);
    expect(toastService.success).toHaveBeenCalledWith('common.recordInactive');
  });

  it('search() đổi điều kiện lọc thì về trang đầu', () => {
    facade.init();
    store.setCurrentPage(4);

    facade.search({ code: 'ORA' });

    expect(store.getCurrentPage()).toBe(0);
    expect(service.search.calls.mostRecent().args[0].page).toBe(1);
    expect(service.search.calls.mostRecent().args[0].code).toBe('ORA');
  });

  it('thêm bản ghi thành công từ trang khác thì nạp lại từ trang đầu', () => {
    facade.init();
    store.setCurrentPage(3);

    facade.openFormDialog('add');

    expect(store.getCurrentPage()).toBe(0);
    expect(service.search.calls.mostRecent().args[0].page).toBe(1);
  });

  it('resetFilter() xoá điều kiện lọc và trả sort về mặc định', () => {
    facade.init();
    facade.search({ code: 'ORA', name: 'Oracle' });

    facade.resetFilter();

    const params = service.search.calls.mostRecent().args[0];
    expect(params.code).toBeUndefined();
    expect(params.name).toBeUndefined();
    expect(params.sortField).toBe('reportConnectionId');
    expect(params.sortDirection).toBe('DESC');
  });

  it('search lỗi thì TẮT loading (không để bảng quay mãi)', () => {
    service.search.and.returnValue(throwError(() => new Error('500')));

    facade.init();

    expect(facade.loading()).toBeFalse();
  });

  it('destroy() reset sạch state để lần vào màn sau không thấy dữ liệu cũ', () => {
    facade.init();
    store.setList([{ reportConnectionId: 1 } as never], 1);

    facade.destroy();

    expect(facade.list()).toHaveSize(0);
    expect(facade.totalRecords()).toBe(0);
    expect(facade.currentPage()).toBe(0);
  });
});
