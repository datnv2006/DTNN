import { TestBed } from '@angular/core/testing';
import { CommonDialogService } from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { ApDomainFacade } from './ap-domain.facade';
import { AP_DOMAIN_DEFAULT_SORT } from './constants/ap-domain.const';
import { ApDomainService } from './services/ap-domain.service';
import { ApDomainStore } from './store/ap-domain.store';

/**
 * Rule/frontend-angular.md §13: facade là tầng điều phối -> bắt buộc có spec.
 *
 * Khoá lại những điểm đã từng lệch so với tài liệu nghiệp vụ + Rule:
 *  - trang gửi backend là **1-based**, store đếm **0-based** (§6);
 *  - đổi điều kiện lọc phải **về trang 1** (§11.6);
 *  - sort mặc định là **`createdAt DESC`**, không phải `id DESC` (§11.6);
 *  - toast lỗi phải **sticky** (§11.7);
 *  - API lỗi thì tắt cờ loading, không để bảng quay mãi.
 */
describe('ApDomainFacade', () => {
  let facade: ApDomainFacade;
  let store: ApDomainStore;
  let service: jasmine.SpyObj<ApDomainService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;
  let feedback: jasmine.SpyObj<CrudFeedbackService>;

  const row = { id: 7, type: 'UNIT', code: 'KG', name: 'Ki-lô-gam', status: 1 };

  const emptyPage = { content: [], totalElements: 0, totalPages: 0, pageNumber: 0, pageSize: 10 };

  beforeEach(() => {
    service = jasmine.createSpyObj<ApDomainService>('ApDomainService', ['search', 'delete', 'getByTypeActive']);
    service.search.and.returnValue(of(emptyPage));
    service.getByTypeActive.and.returnValue(of([]));
    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    feedback = jasmine.createSpyObj<CrudFeedbackService>('CrudFeedbackService', [
      'confirmSoftDelete',
      'showSuccess',
      'showLocalError',
    ]);

    TestBed.configureTestingModule({
      providers: [
        ApDomainStore,
        ApDomainFacade,
        { provide: ApDomainService, useValue: service },
        { provide: CommonDialogService, useValue: dialog },
        { provide: CrudFeedbackService, useValue: feedback },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });

    facade = TestBed.inject(ApDomainFacade);
    store = TestBed.inject(ApDomainStore);
  });

  it('init() gọi search với trang 1 (store đếm từ 0, backend đếm từ 1)', () => {
    facade.init();

    expect(service.search).toHaveBeenCalledTimes(1);
    expect(service.search.calls.mostRecent().args[0].page).toBe(1);
  });

  it('sort mặc định là createdAt DESC (Rule §11.6), không phải id', () => {
    facade.init();

    const params = service.search.calls.mostRecent().args[0];
    expect(params.sortField).toBe('createdAt');
    expect(params.sortDirection).toBe('DESC');
    expect(AP_DOMAIN_DEFAULT_SORT.sortField).toBe('createdAt');
  });

  it('changePage() giữ nguyên số trang 1-based của paginator', () => {
    facade.init();
    facade.changePage({ currentPage: 2, recordPerPage: 20 } as never);

    const params = service.search.calls.mostRecent().args[0];
    expect(params.page).toBe(2);
    expect(params.pageSize).toBe(20);
  });

  // Đổi số bản ghi/trang: paginator emit `currentPage: 1` (về trang đầu). Trước đây lưu thẳng
  // rồi cộng +1 nên gửi lên `page: 2` — người dùng bị nhảy sang trang 2.
  it('changePage() đổi page size thì về trang đầu, không nhảy trang', () => {
    facade.init();
    facade.changePage({ currentPage: 1, recordPerPage: 50 } as never);

    const params = service.search.calls.mostRecent().args[0];
    expect(params.page).toBe(1);
    expect(params.pageSize).toBe(50);
  });

  it('search() đổi điều kiện lọc thì về trang đầu', () => {
    facade.init();
    store.setCurrentPage(4);

    facade.search({ type: 'UNIT' });

    expect(store.getCurrentPage()).toBe(0);
    expect(service.search.calls.mostRecent().args[0].page).toBe(1);
    expect(service.search.calls.mostRecent().args[0].type).toBe('UNIT');
  });

  it('search() chuyển từ khoá tìm nhanh xuống service (backend quét gộp mã OR tên)', () => {
    facade.init();

    facade.search({ keyword: 'GDS' });

    expect(service.search.calls.mostRecent().args[0].keyword).toBe('GDS');
  });

  it('resetFilter() xoá điều kiện lọc và trả sort về mặc định', () => {
    facade.init();
    facade.search({ type: 'UNIT', keyword: 'GDS' });
    store.setSort('name', 'ASC');

    facade.resetFilter();

    const params = service.search.calls.mostRecent().args[0];
    expect(params.type).toBeUndefined();
    expect(params.keyword).toBeUndefined();
    expect(params.sortField).toBe(AP_DOMAIN_DEFAULT_SORT.sortField);
    expect(params.sortDirection).toBe(AP_DOMAIN_DEFAULT_SORT.sortDirection);
  });

  it('resetFilter(keep) — nút Làm mới bỏ lọc nâng cao nhưng giữ từ khoá tìm nhanh', () => {
    facade.init();
    facade.search({ type: 'UNIT', keyword: 'GDS' });
    store.setSort('name', 'ASC');

    facade.resetFilter({ keyword: 'GDS' });

    const params = service.search.calls.mostRecent().args[0];
    expect(params.type).toBeUndefined();
    expect(params.keyword).toBe('GDS');
    expect(params.sortField).toBe(AP_DOMAIN_DEFAULT_SORT.sortField);
  });

  it('search lỗi thì tắt cờ loading', () => {
    service.search.and.returnValue(throwError(() => new Error('boom')));

    facade.init();

    expect(store.getLoading()).toBeFalse();
  });

  it('mở ở chế độ Xem rồi bấm Sửa -> báo "cập nhật", KHÔNG phải "thêm mới"', () => {
    // Đây là lý do dialog trả `savedMode`: `mode` lúc mở vẫn là 'view', bám nó là báo sai câu.
    dialog.openDialog.and.returnValue(of({ record: row, savedMode: 'edit' }));

    facade.openFormDialog('view', row);

    expect(feedback.showSuccess).toHaveBeenCalledWith('apDomain.message.updateSuccess');
  });

  it('thêm mới xong -> báo "thêm mới thành công"', () => {
    dialog.openDialog.and.returnValue(of({ record: row, savedMode: 'add' }));

    facade.openFormDialog('add');

    expect(feedback.showSuccess).toHaveBeenCalledWith('apDomain.message.createSuccess');
  });

  it('thêm mới / nhân bản xong -> bỏ lọc, về trang 1, sort mặc định, gọi onCreated', () => {
    for (const savedMode of ['add', 'copy'] as const) {
      dialog.openDialog.and.returnValue(of({ record: row, savedMode }));
      facade.search({ type: 'UNIT', keyword: 'GDS' });
      store.setCurrentPage(3);
      store.setSort('name', 'ASC');
      const onCreated = jasmine.createSpy('onCreated');

      facade.openFormDialog(savedMode, savedMode === 'copy' ? row : undefined, onCreated);

      const params = service.search.calls.mostRecent().args[0];
      expect(onCreated).toHaveBeenCalledTimes(1);
      expect(params.page).toBe(1);
      expect(params.type).toBeUndefined();
      expect(params.keyword).toBeUndefined();
      expect(params.sortField).toBe(AP_DOMAIN_DEFAULT_SORT.sortField);
      expect(params.sortDirection).toBe(AP_DOMAIN_DEFAULT_SORT.sortDirection);
    }
  });

  it('sửa xong -> giữ nguyên lọc + trang hiện tại, KHÔNG gọi onCreated', () => {
    dialog.openDialog.and.returnValue(of({ record: row, savedMode: 'edit' }));
    facade.search({ type: 'UNIT' });
    store.setCurrentPage(3);
    const onCreated = jasmine.createSpy('onCreated');

    facade.openFormDialog('edit', row, onCreated);

    const params = service.search.calls.mostRecent().args[0];
    expect(onCreated).not.toHaveBeenCalled();
    expect(params.page).toBe(4);
    expect(params.type).toBe('UNIT');
  });

  it('popup Xem đóng lại -> KHÔNG hộp xác nhận xoá nào (Xem chỉ còn nút Đóng)', () => {
    // 2026-09-23 bỏ 2 nút Sửa/Xóa khỏi popup Xem, nên lối "Xem bấm Xóa" không còn.
    // Xoá chỉ đi qua cột Thao tác của lưới -> `confirmDelete()`.
    dialog.openDialog.and.returnValue(of(null));

    facade.openFormDialog('view', row);

    expect(feedback.confirmSoftDelete).not.toHaveBeenCalled();
    expect(service.delete).not.toHaveBeenCalled();
  });

  it('confirmDelete dùng câu chữ chung, không tự chế cho màn (§11.7)', () => {
    facade.confirmDelete(row);

    const cfg = feedback.confirmSoftDelete.calls.mostRecent().args[0];
    expect(cfg.successKey).toBe('apDomain.message.deleteSuccess');
    // delete$ là hàm -> chỉ gọi API khi người dùng xác nhận, không gọi lúc mở hộp thoại.
    expect(service.delete).not.toHaveBeenCalled();
    cfg.delete$();
    expect(service.delete).toHaveBeenCalledWith(row.id);
  });

  it('đóng popup không lưu gì -> không toast, không gọi lại danh sách', () => {
    dialog.openDialog.and.returnValue(of(null));
    facade.init();
    service.search.calls.reset();

    facade.openFormDialog('edit', row);

    expect(feedback.showSuccess).not.toHaveBeenCalled();
    expect(service.search).not.toHaveBeenCalled();
  });

  it('setList() đẩy được dữ liệu và tổng số bản ghi vào store', () => {
    const row = { id: 1, type: 'UNIT', code: 'KG', name: 'Ki-lô-gam', status: 1 };
    service.search.and.returnValue(of({ ...emptyPage, content: [row], totalElements: 1 }));

    facade.init();

    expect(facade.list()).toHaveSize(1);
    expect(facade.totalRecords()).toBe(1);
    expect(store.getLoading()).toBeFalse();
  });
  // Facade khai ở providers của ROUTE ⇒ Angular giữ nguyên instance khi rời màn (đo bằng
  // RouterTestingHarness 29/09). Trước bản sửa, quay lại màn ô tìm kiếm trống mà vẫn gửi từ khoá cũ.
  it('rời màn (destroy) rồi quay lại (init) thì KHÔNG còn điều kiện lọc cũ', () => {
    facade.init();
    facade.search({ keyword: 'KHONG_CO' });
    facade.destroy();

    facade.init();

    expect(service.search.calls.mostRecent().args[0].keyword).toBeUndefined();
  });
});
