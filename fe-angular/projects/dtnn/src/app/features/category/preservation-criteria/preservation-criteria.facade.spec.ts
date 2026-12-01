import { TestBed } from '@angular/core/testing';
import { CommonDialogService, DialogConfirmComponent, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { PreservationCriteriaFacade } from './preservation-criteria.facade';
import { PRESERVATION_CRITERIA_DEFAULT_SORT } from './constants/preservation-criteria.const';
import { PreservationCriteriaService } from './services/preservation-criteria.service';
import { PreservationCriteriaStore } from './store/preservation-criteria.store';


describe('ApDomainFacade', () => {
  let facade: PreservationCriteriaFacade;
  let store: PreservationCriteriaStore;
  let service: jasmine.SpyObj<PreservationCriteriaService>;
  let toast: jasmine.SpyObj<ToastService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;

  const row = { id: 7, maChiTieu: 'CT001', tenChiTieu: 'Độ ẩm', kieuDuLieu: 'So', trangThaiHl: 1 };

  const emptyPage = { content: [], totalElements: 0, totalPages: 0, pageNumber: 0, pageSize: 10 };

  beforeEach(() => {
    service = jasmine.createSpyObj<PreservationCriteriaService>('PreservationCriteriaService', ['search', 'delete']);
    service.search.and.returnValue(of(emptyPage));
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error']);
    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);

    TestBed.configureTestingModule({
      providers: [
        PreservationCriteriaStore,
        PreservationCriteriaFacade,
        { provide: PreservationCriteriaService, useValue: service },
        { provide: CommonDialogService, useValue: dialog },
        { provide: ToastService, useValue: toast },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });

    facade = TestBed.inject(PreservationCriteriaFacade);
    store = TestBed.inject(PreservationCriteriaStore);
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
    expect(PRESERVATION_CRITERIA_DEFAULT_SORT.sortField).toBe('createdAt');
  });

  it('changePage() nhận trang 1-based của paginator, store giữ 0-based, backend nhận lại 1-based', () => {
    facade.init();
    facade.changePage({ currentPage: 2, recordPerPage: 20 } as never);

    expect(store.getCurrentPage()).toBe(1);
    const params = service.search.calls.mostRecent().args[0];
    expect(params.page).toBe(2);
    expect(params.pageSize).toBe(20);
  });

  it('search() đổi điều kiện lọc thì về trang đầu', () => {
    facade.init();
    store.setCurrentPage(4);

    facade.search({ loaiHang: 'UNIT' });

    expect(store.getCurrentPage()).toBe(0);
    expect(service.search.calls.mostRecent().args[0].page).toBe(1);
    expect(service.search.calls.mostRecent().args[0].loaiHang).toBe('UNIT');
  });

  it('search() chuyển từ khoá tìm nhanh xuống service (backend quét gộp mã OR tên)', () => {
    facade.init();

    facade.search({ keyword: 'GDS' });

    expect(service.search.calls.mostRecent().args[0].keyword).toBe('GDS');
  });

  it('resetFilter() xoá điều kiện lọc và trả sort về mặc định', () => {
    facade.init();
    facade.search({ loaiHang: 'UNIT', keyword: 'GDS' });
    store.setSort('name', 'ASC');

    facade.resetFilter();

    const params = service.search.calls.mostRecent().args[0];
    expect(params.loaiHang).toBeUndefined();
    expect(params.keyword).toBeUndefined();
    expect(params.sortField).toBe(PRESERVATION_CRITERIA_DEFAULT_SORT.sortField);
    expect(params.sortDirection).toBe(PRESERVATION_CRITERIA_DEFAULT_SORT.sortDirection);
  });

  it('resetFilter({ keyword }) bỏ lọc nâng cao nhưng GIỮ từ khoá ô tìm nhanh', () => {
    facade.init();
    facade.search({ loaiHang: 'UNIT', keyword: 'GDS' });

    facade.resetFilter({ keyword: 'GDS' });

    const params = service.search.calls.mostRecent().args[0];
    expect(params.keyword).toBe('GDS');
    expect(params.loaiHang).toBeUndefined();
    expect(params.page).toBe(1);
  });

  it('search lỗi thì tắt cờ loading', () => {
    service.search.and.returnValue(throwError(() => new Error('boom')));

    facade.init();

    expect(store.getLoading()).toBeFalse();
  });

//   it('mở ở chế độ Xem rồi bấm Sửa -> báo "cập nhật", KHÔNG phải "thêm mới"', () => {
//     // Đây là lý do dialog trả `savedMode`: `mode` lúc mở vẫn là 'view', bám nó là báo sai câu.
//     dialog.openDialog.and.returnValue(of({ record: row, savedMode: 'edit' }));

//     facade.openFormDialog('view', row);

//     expect(toast.success).toHaveBeenCalledWith('apDomain.message.updateSuccess');
//   });

//   it('thêm mới xong -> báo "thêm mới thành công"', () => {
//     dialog.openDialog.and.returnValue(of({ record: row, savedMode: 'add' }));

//     facade.openFormDialog('add');

//     expect(toast.success).toHaveBeenCalledWith('apDomain.message.createSuccess');
//   });

//   it('đóng popup không lưu gì -> không toast, không gọi lại danh sách', () => {
//     dialog.openDialog.and.returnValue(of(null));
//     facade.init();
//     service.search.calls.reset();

//     facade.openFormDialog('edit', row);

//     expect(toast.success).not.toHaveBeenCalled();
//     expect(service.search).not.toHaveBeenCalled();
//   });

  it('setList() đẩy được dữ liệu và tổng số bản ghi vào store', () => {
    const row = { id: 1, maChiTieu: 'CT001', tenChiTieu: 'Độ ẩm', kieuDuLieu: 'So', trangThaiHl: 1 };
    service.search.and.returnValue(of({ ...emptyPage, content: [row], totalElements: 1 }));

    facade.init();

    expect(facade.list()).toHaveSize(1);
    expect(facade.totalRecords()).toBe(1);
    expect(store.getLoading()).toBeFalse();
  });
});
