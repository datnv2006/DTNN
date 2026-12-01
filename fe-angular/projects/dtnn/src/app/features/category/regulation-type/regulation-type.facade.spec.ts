import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { REGULATION_TYPE_DEFAULT_SORT } from './constants/regulation-type.const';
import { RegulationType } from './dto/regulation-type.dto';
import { RegulationTypeFacade } from './regulation-type.facade';
import { RegulationTypeService } from './services/regulation-type.service';
import { RegulationTypeStore } from './store/regulation-type.store';


describe('RegulationTypeFacade', () => {
  let facade: RegulationTypeFacade;
  let store: RegulationTypeStore;
  let service: jasmine.SpyObj<RegulationTypeService>;
  let toast: jasmine.SpyObj<ToastService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;
  let feedback: jasmine.SpyObj<CrudFeedbackService>;

  const row: RegulationType = {
    id: 7,
    docCode: 'QCVN-07',
    standardType: 'QCVN',
    symbol: 'QCVN 07:2020/BTC',
    docName: 'Quy chuẩn kỹ thuật quốc gia về thóc dự trữ quốc gia',
    goodClassName: 'LT',
    issuerCode: 'BTC',
    issuedDate: '2020-01-01',
    effectiveDate: '2020-02-01',
    status: 1,
  };

  const emptyPage = { content: [], totalElements: 0, totalPages: 0, pageNumber: 0, pageSize: 10 };

  beforeEach(() => {
    service = jasmine.createSpyObj<RegulationTypeService>('RegulationTypeService', [
      'search',
      'delete',
      'getByTypeActive',
    ]);
    service.search.and.returnValue(of(emptyPage));
    service.getByTypeActive.and.returnValue(of([]));
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error']);
    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    feedback = jasmine.createSpyObj<CrudFeedbackService>('CrudFeedbackService', [
      'confirmSoftDelete',
      'showSuccess',
      'showLocalError',
    ]);

    TestBed.configureTestingModule({
      providers: [
        RegulationTypeStore,
        RegulationTypeFacade,
        { provide: RegulationTypeService, useValue: service },
        { provide: CommonDialogService, useValue: dialog },
        { provide: ToastService, useValue: toast },
        { provide: CrudFeedbackService, useValue: feedback },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });

    facade = TestBed.inject(RegulationTypeFacade);
    store = TestBed.inject(RegulationTypeStore);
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
    expect(REGULATION_TYPE_DEFAULT_SORT.sortField).toBe('createdAt');
  });

  it('changePage() cộng +1 khi gửi lên backend', () => {
    facade.init();
    facade.changePage({ currentPage: 2, recordPerPage: 10 } as never);

    const params = service.search.calls.mostRecent().args[0];
    expect(params.page).toBe(2);
    expect(params.pageSize).toBe(10);
  });

  it('search() đổi điều kiện lọc thì về trang đầu', () => {
    facade.init();
    store.setCurrentPage(4);

    facade.search({ standardType: 'QCVN' });

    expect(store.getCurrentPage()).toBe(0);
    expect(service.search.calls.mostRecent().args[0].page).toBe(1);
    expect(service.search.calls.mostRecent().args[0].standardType).toBe('QCVN');
  });

  it('search() chuyển từ khoá tìm nhanh xuống service (backend quét gộp mã OR tên)', () => {
    facade.init();

    facade.search({ keyword: 'GDS' });

    expect(service.search.calls.mostRecent().args[0].keyword).toBe('GDS');
  });

  it('resetFilter() xoá điều kiện lọc và trả sort về mặc định', () => {
    facade.init();
    facade.search({ standardType: 'QCVN', keyword: 'GDS' });
    store.setSort('name', 'ASC');

    facade.resetFilter();

    const params = service.search.calls.mostRecent().args[0];
    expect(params.standardType).toBeUndefined();
    expect(params.keyword).toBeUndefined();
    expect(params.sortField).toBe(REGULATION_TYPE_DEFAULT_SORT.sortField);
    expect(params.sortDirection).toBe(REGULATION_TYPE_DEFAULT_SORT.sortDirection);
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

//   it('chế độ Xem bấm Xóa -> mở hộp xác nhận, chưa gọi API xoá ngay', () => {
//     dialog.openDialog.and.returnValues(of({ deleteRequested: true }), of(undefined));

//     facade.openFormDialog('view', row);

//     expect(dialog.openDialog).toHaveBeenCalledTimes(2);
//     expect(dialog.openDialog.calls.mostRecent().args[0]).toBe(DialogConfirmComponent);
//     // Xoá chỉ chạy sau khi người dùng bấm xác nhận trong hộp thoại đó.
//     expect(service.delete).not.toHaveBeenCalled();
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
    const mockRow: RegulationType = {
      id: 1,
      docCode: 'QCVN-01',
      standardType: 'QCVN',
      symbol: 'QCVN 01:2020/BTC',
      docName: 'Quy chuẩn kỹ thuật quốc gia về gạo dự trữ quốc gia',
      goodClassName: 'LT',
      issuerCode: 'BTC',
      issuedDate: '2020-01-01',
      effectiveDate: '2020-02-01',
      status: 1,
    };
    service.search.and.returnValue(of({ ...emptyPage, content: [mockRow], totalElements: 1 }));

    facade.init();

    expect(facade.list()).toHaveSize(1);
    expect(facade.totalRecords()).toBe(1);
    expect(store.getLoading()).toBeFalse();
  });

  it('confirmDelete gọi feedback.confirmSoftDelete với đúng key deleteSuccess', () => {
    facade.confirmDelete(row);

    expect(feedback.confirmSoftDelete).toHaveBeenCalledTimes(1);
    const cfg = feedback.confirmSoftDelete.calls.mostRecent().args[0];
    expect(cfg.successKey).toBe('regulationType.message.deleteSuccess');
  });
});
