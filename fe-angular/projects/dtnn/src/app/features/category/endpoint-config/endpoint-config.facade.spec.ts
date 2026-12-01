import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { of, Subject, throwError } from 'rxjs';
import { EndpointConfigFacade } from './endpoint-config.facade';
import { EndpointConfigService } from './services/endpoint-config.service';
import { EndpointConfigStore } from './store/endpoint-config.store';

/**
 * Phân trang màn Điểm kết nối.
 *
 * Khóa lỗi tester báo 24/09: bấm "10 bản ghi" / "20 bản ghi" thì bảng trắng, F5 mới hiện lại.
 * `CDTNNPaginatorState.currentPage` là 1-BASED còn store giữ 0-based (fetchList mới +1 lúc gọi
 * API), gán thẳng là lệch MỘT trang — ở trang 1 lại đi hỏi trang 2, danh sách chỉ có 2 bản ghi
 * nên trang 2 rỗng.
 */
describe('EndpointConfigFacade — phân trang', () => {
  let facade: EndpointConfigFacade;
  let store: EndpointConfigStore;
  let service: jasmine.SpyObj<EndpointConfigService>;

  const emptyPage = { content: [], totalElements: 0, totalPages: 0, pageNumber: 0, pageSize: 10 };

  beforeEach(() => {
    service = jasmine.createSpyObj<EndpointConfigService>('EndpointConfigService', [
      'search',
      'deactivate',
      'usedBy',
      'summary',
    ]);
    service.search.and.returnValue(of(emptyPage));
    service.summary.and.returnValue(of({ total: 6, internal: 4, external: 2 }));

    TestBed.configureTestingModule({
      providers: [
        EndpointConfigStore,
        EndpointConfigFacade,
        { provide: EndpointConfigService, useValue: service },
        {
          provide: CommonDialogService,
          useValue: jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']),
        },
        { provide: ToastService, useValue: jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error']) },
        {
          provide: TranslateService,
          // Kèm mã vào chuỗi để kiểm được thông báo "Đã lưu {mã}" / "Đã xoá {mã}".
          useValue: { instant: (key: string, params?: { code?: string }) => (params?.code ? `${key}:${params.code}` : key) },
        },
      ],
    });

    facade = TestBed.inject(EndpointConfigFacade);
    store = TestBed.inject(EndpointConfigStore);
  });

  const lastParams = () => service.search.calls.mostRecent().args[0];

  it('mở màn: hỏi trang 1 (store đếm từ 0, backend đếm từ 1)', () => {
    facade.init();

    expect(lastParams().page).toBe(1);
  });

  it('CA CỦA TESTER: đang ở trang 1, đổi sang "10 bản ghi" thì vẫn hỏi TRANG 1, không nhảy sang trang 2', () => {
    facade.init();

    facade.changePage({ currentPage: 1, recordPerPage: 10 } as never);

    expect(lastParams().page).toBe(1);
    expect(lastParams().pageSize).toBe(10);
  });

  it('đổi "20 bản ghi" ở trang 1 cũng hỏi trang 1', () => {
    facade.init();

    facade.changePage({ currentPage: 1, recordPerPage: 20 } as never);

    expect(lastParams().page).toBe(1);
    expect(lastParams().pageSize).toBe(20);
  });

  it('bấm sang trang 3 thì hỏi đúng trang 3, và store giữ 0-based', () => {
    facade.init();

    facade.changePage({ currentPage: 3, recordPerPage: 20 } as never);

    expect(lastParams().page).toBe(3);
    expect(store.getCurrentPage()).toBe(2);
  });

  it('dòng tổng: nạp cùng danh sách, và đếm lại mỗi lần danh sách nạp lại', () => {
    facade.init();
    expect(facade.summary()).toEqual({ total: 6, internal: 4, external: 2 });

    facade.changePage({ currentPage: 2, recordPerPage: 10 } as never);
    expect(service.summary).toHaveBeenCalledTimes(2);
  });

  it('lỗi đếm tổng thì ẩn dòng tổng, KHÔNG làm hỏng danh sách', () => {
    service.summary.and.returnValue(throwError(() => new Error('500')));

    facade.init();

    expect(facade.summary()).toBeNull();
    expect(service.search).toHaveBeenCalled();
  });

  it('paginator không gửi currentPage thì coi như trang 1, không hỏi trang 0', () => {
    facade.init();

    facade.changePage({ recordPerPage: 50 } as never);

    expect(lastParams().page).toBe(1);
  });
});

/** Thông báo theo diem-ket-noi.md §5: "Đã lưu {mã}", "Đã xoá {mã}", và câu chặn "Đang dùng ở: …" của backend. */
describe('EndpointConfigFacade — lưu / xoá', () => {
  let facade: EndpointConfigFacade;
  let service: jasmine.SpyObj<EndpointConfigService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;
  let toast: jasmine.SpyObj<ToastService>;

  const row = { id: 7, code: 'API_WAREHOUSE_LOOKUP', active: 1 } as never;

  beforeEach(() => {
    service = jasmine.createSpyObj<EndpointConfigService>('EndpointConfigService', ['search', 'deactivate', 'summary']);
    service.search.and.returnValue(of({ content: [], totalElements: 0, totalPages: 0, pageNumber: 0, pageSize: 10 }));
    service.summary.and.returnValue(of({ total: 0, internal: 0, external: 0 }));
    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error']);

    TestBed.configureTestingModule({
      providers: [
        EndpointConfigStore,
        EndpointConfigFacade,
        { provide: EndpointConfigService, useValue: service },
        { provide: CommonDialogService, useValue: dialog },
        { provide: ToastService, useValue: toast },
        {
          provide: TranslateService,
          useValue: { instant: (key: string, params?: { code?: string }) => (params?.code ? `${key}:${params.code}` : key) },
        },
      ],
    });
    facade = TestBed.inject(EndpointConfigFacade);
  });

  /** Mở hộp xác nhận xoá rồi bấm Xác nhận. */
  const confirmDelete = () => {
    dialog.openDialog.and.returnValue(of(undefined) as never);
    facade.confirmDeactivate(row);
    const data = dialog.openDialog.calls.mostRecent().args[1] as {
      description: string;
      submitHandler: (ref: { close: jasmine.Spy }) => void;
    };
    const ref = { close: jasmine.createSpy('close') };
    data.submitHandler(ref);
    return { data, ref };
  };

  it('lưu xong báo "Đã lưu {mã}"', () => {
    dialog.openDialog.and.returnValue(of({ code: 'API_WAREHOUSE_LOOKUP' }) as never);

    facade.openFormDialog('add');

    expect(toast.success).toHaveBeenCalledWith('endpointConfig.message.saveSuccess:API_WAREHOUSE_LOOKUP');
  });

  it('xoá: hỏi đúng câu tài liệu, xoá xong báo "Đã xoá {mã}"', () => {
    service.deactivate.and.returnValue(of(undefined) as never);

    const { data, ref } = confirmDelete();

    expect(data.description).toBe('endpointConfig.message.deactivateConfirm');
    expect(ref.close).toHaveBeenCalledWith(true);
    expect(toast.success).toHaveBeenCalledWith('endpointConfig.message.deactivateSuccess:API_WAREHOUSE_LOOKUP');
  });

  it('điểm đang được dùng: KHÔNG tự hiện lỗi lần 2 (AppInterceptor đã hiện câu "Đang dùng ở"), giữ hộp xác nhận', () => {
    service.deactivate.and.returnValue(throwError(() => ({ error: { message: 'Đang dùng ở: Khoá WAREHOUSE_ID' } })));

    const { ref } = confirmDelete();

    expect(toast.error).not.toHaveBeenCalled();
    expect(ref.close).not.toHaveBeenCalled();
    expect(toast.success).not.toHaveBeenCalled();
  });
});

/**
 * Lọc ngay khi gõ (diem-ket-noi.md §3.1): mỗi lần gõ bắn một lần tìm, mà phản hồi không về đúng
 * thứ tự — kết quả của từ khóa CŨ về muộn không được ghi đè kết quả của từ khóa MỚI.
 */
describe('EndpointConfigFacade — lọc ngay khi gõ', () => {
  let facade: EndpointConfigFacade;
  let service: jasmine.SpyObj<EndpointConfigService>;
  let store: EndpointConfigStore;

  const page = (code: string) => ({
    content: [{ id: 1, code }] as never[],
    totalElements: 1,
    totalPages: 1,
    pageNumber: 0,
    pageSize: 10,
  });

  beforeEach(() => {
    service = jasmine.createSpyObj<EndpointConfigService>('EndpointConfigService', ['search', 'summary']);
    service.summary.and.returnValue(of({ total: 0, internal: 0, external: 0 }));

    TestBed.configureTestingModule({
      providers: [
        EndpointConfigStore,
        EndpointConfigFacade,
        { provide: EndpointConfigService, useValue: service },
        { provide: CommonDialogService, useValue: jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']) },
        { provide: ToastService, useValue: jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error']) },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    facade = TestBed.inject(EndpointConfigFacade);
    store = TestBed.inject(EndpointConfigStore);
  });

  it('phản hồi của lần tìm cũ về MUỘN thì bị bỏ, không ghi đè kết quả lần tìm mới', () => {
    const first = new Subject<ReturnType<typeof page>>();
    const second = new Subject<ReturnType<typeof page>>();
    service.search.and.returnValues(first as never, second as never);

    facade.search({ keyword: 'WARE' });
    facade.search({ keyword: 'WAREHOUSE' });
    second.next(page('API_WAREHOUSE_LOOKUP'));
    first.next(page('KET_QUA_CU'));

    expect(facade.list().map((row) => row.code)).toEqual(['API_WAREHOUSE_LOOKUP']);
    expect(store.getLoading()).toBe(false);
  });

  it('lần tìm mới gửi đúng từ khóa và về trang 1', () => {
    service.search.and.returnValue(of(page('A')) as never);

    facade.search({ keyword: 'abc', endpointType: 'INTERNAL_LOOKUP', active: 1 });

    const params = service.search.calls.mostRecent().args[0];
    expect(params.keyword).toBe('abc');
    expect(params.endpointType).toBe('INTERNAL_LOOKUP');
    expect(params.active).toBe(1);
    expect(params.page).toBe(1);
  });
});
