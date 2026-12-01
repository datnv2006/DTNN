import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { NEVER, of, Subject } from 'rxjs';
import { MinistryCatalogService } from '../shared/ministry-catalog.service';
import { MinistryDocumentService } from '../shared/ministry-document.service';
import type { MinistryFilter } from '../shared/ministry.dto';
import { MinistryImportFacade } from './ministry-import.facade';
import { MinistryImportService, toImportRecord } from './services/ministry-import.service';
import { MinistryImportStore } from './store/ministry-import.store';

/**
 * Rule §13 — facade là tầng điều phối nên bắt buộc có spec. Khoá lại các điểm md/Rule đã từng lệch:
 * Bộ mặc định (không hiện tất cả), `Tất cả` → null, Làm mới về Bộ mặc định, trang BE đếm từ 1,
 * kết quả Nhập từ file theo đúng câu của md.
 */
describe('MinistryImportFacade', () => {
  let facade: MinistryImportFacade;
  let service: jasmine.SpyObj<MinistryImportService>;
  let catalog: jasmine.SpyObj<MinistryCatalogService>;
  let feedback: jasmine.SpyObj<CrudFeedbackService>;
  let dialogs: jasmine.SpyObj<CommonDialogService>;
  let toast: jasmine.SpyObj<ToastService>;

  const ministries = [
    { id: null, code: 'BQP', name: 'Bộ Quốc phòng', label: 'BQP — Bộ Quốc phòng', uom: null },
    { id: null, code: 'BCT', name: 'Bộ Công thương', label: 'BCT — Bộ Công thương', uom: null },
  ];
  const emptyPage = { content: [], totalElements: 0 };
  const lastFilter = (): MinistryFilter => service.search.calls.mostRecent().args[0];

  beforeEach(() => {
    service = jasmine.createSpyObj<MinistryImportService>('MinistryImportService', [
      'search',
      'delete',
      'importFile',
      'exportList',
      'downloadTemplate',
    ]);
    service.search.and.returnValue(of(emptyPage));
    catalog = jasmine.createSpyObj<MinistryCatalogService>('MinistryCatalogService', [
      'getMinistries',
      'getMethods',
      'getParams',
    ]);
    catalog.getMinistries.and.returnValue(of(ministries));
    catalog.getMethods.and.returnValue(of([]));
    catalog.getParams.and.returnValue(of({ validDays: 7, lockDays: 7 }));
    feedback = jasmine.createSpyObj<CrudFeedbackService>('CrudFeedbackService', [
      'confirmHardDelete',
      'showSuccess',
      'showLocalError',
    ]);
    dialogs = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warn']);

    TestBed.configureTestingModule({
      providers: [
        MinistryImportStore,
        MinistryImportFacade,
        { provide: MinistryImportService, useValue: service },
        { provide: MinistryCatalogService, useValue: catalog },
        { provide: MinistryDocumentService, useValue: jasmine.createSpyObj('MinistryDocumentService', ['upload']) },
        { provide: CommonDialogService, useValue: dialogs },
        { provide: CrudFeedbackService, useValue: feedback },
        { provide: ToastService, useValue: toast },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    facade = TestBed.inject(MinistryImportFacade);
  });

  it('init() nạp loại NHẬP và lọc sẵn theo Bộ đầu danh sách, gửi trang 1', () => {
    facade.init();
    expect(catalog.getMethods).toHaveBeenCalledWith('IMPORT');
    expect(facade.defaultMinistryCode()).toBe('BQP');
    expect(lastFilter().ministryCode).toBe('BQP');
    expect(service.search.calls.mostRecent().args[1]).toBe(1);
  });

  it('chưa có danh mục Bộ thì chưa tìm (không hiện tất cả khi mở màn)', () => {
    catalog.getMinistries.and.returnValue(NEVER);
    facade.init();
    expect(service.search).not.toHaveBeenCalled();
  });

  it('search() về trang 1; chọn Tất cả → ministryCode null', () => {
    facade.init();
    facade.changePage({ currentPage: 3, recordPerPage: 20 } as never);
    expect(service.search.calls.mostRecent().args[1]).toBe(3);
    facade.search({ ...lastFilter(), ministryCode: null, keyword: 'gạo' });
    expect(lastFilter().ministryCode).toBeNull();
    expect(lastFilter().keyword).toBe('gạo');
    expect(service.search.calls.mostRecent().args[1]).toBe(1);
  });

  it('resetFilter() đưa Bộ về Bộ mặc định (không phải Tất cả) và giữ từ khoá khi được yêu cầu', () => {
    facade.init();
    facade.search({ ...lastFilter(), ministryCode: null, method: 'NHAP_MUA' });
    facade.resetFilter({ keyword: 'lúa' });
    expect(lastFilter().ministryCode).toBe('BQP');
    expect(lastFilter().method).toBeNull();
    expect(lastFilter().keyword).toBe('lúa');
  });

  it('tìm kiếm: response của lượt cũ về muộn không đè kết quả lượt mới', () => {
    const first = new Subject<{ content: never[]; totalElements: number }>();
    const second = new Subject<{ content: never[]; totalElements: number }>();
    service.search.and.returnValues(first, second);
    facade.init();
    facade.search({ ...lastFilter(), keyword: 'b' });
    second.next({ content: [], totalElements: 2 });
    first.next({ content: [], totalElements: 99 });
    expect(facade.totalRecords()).toBe(2);
  });

  it('destroy() xoá điều kiện lọc cũ để lần vào sau không còn Bộ cũ', () => {
    facade.init();
    facade.destroy();
    expect(facade.defaultMinistryCode()).toBeNull();
    expect(facade.list()).toEqual([]);
  });

  it('importFile() từ chối file không phải .xlsx và không gọi backend', () => {
    facade.importFile(new File(['x'], 'a.csv'));
    expect(feedback.showLocalError).toHaveBeenCalledWith('ministryImport.message.importWrongType');
    expect(service.importFile).not.toHaveBeenCalled();
  });

  it('importFile() không lỗi → báo "Đã nhập {n} bản ghi", nạp lại và gọi onDone', () => {
    service.importFile.and.returnValue(of({ total: 2, success: 2, failed: 0, fileName: null, fileBase64: null }));
    facade.init();
    service.search.calls.reset();
    const done = jasmine.createSpy('done');
    facade.importFile(new File(['x'], 'a.xlsx'), done);
    expect(toast.success).toHaveBeenCalledWith('ministryImport.message.importDone');
    expect(service.search).toHaveBeenCalledTimes(1);
    expect(done).toHaveBeenCalled();
    expect(facade.importing()).toBeFalse();
  });

  it('importFile() có dòng lỗi → toast cảnh báo kiểu "Đã nhập n/tổng… dòng lỗi"', () => {
    service.importFile.and.returnValue(of({ total: 5, success: 3, failed: 2, fileName: null, fileBase64: null }));
    facade.importFile(new File(['x'], 'a.xlsx'));
    expect(toast.warn).toHaveBeenCalledWith('ministryImport.message.importResult');
    expect(toast.success).not.toHaveBeenCalled();
  });

  it('confirmDelete() dùng xác nhận xóa cứng và nạp lại danh sách khi xong', () => {
    facade.init();
    service.search.calls.reset();
    feedback.confirmHardDelete.and.callFake((config) => config.onDone?.());
    facade.confirmDelete({ id: 5 } as never);
    expect(feedback.confirmHardDelete).toHaveBeenCalled();
    expect(service.search).toHaveBeenCalledTimes(1);
  });

  it('Thêm mới xong → danh sách chuyển sang Bộ của bản ghi vừa thêm', () => {
    dialogs.openDialog.and.returnValue(of({ savedMode: 'create', ministryCode: 'BCT' }));
    facade.init();
    const created = jasmine.createSpy('created');
    facade.openFormDialog('create', undefined, created);
    expect(feedback.showSuccess).toHaveBeenCalledWith('ministryImport.message.createSuccess');
    expect(created).toHaveBeenCalledWith('BCT');
    expect(lastFilter().ministryCode).toBe('BCT');
  });

  it('exportList() gửi đúng điều kiện lọc đang áp dụng', () => {
    service.exportList.and.returnValue(of(new Blob(['x'])));
    facade.init();
    facade.search({ ...lastFilter(), keyword: 'gạo' });
    facade.exportList();
    expect(service.exportList.calls.mostRecent().args[0].keyword).toBe('gạo');
  });
});

describe('toImportRecord', () => {
  it('ghép nhãn "Mã — Tên" và đổi tên trường về mô hình chung', () => {
    const rec = toImportRecord({
      id: 1,
      ministryCode: 'BQP',
      ministryName: 'Bộ Quốc phòng',
      importDate: '2026-10-20',
      method: 'NHAP_MUA',
      methodName: 'Mua',
      goodsCategoryId: 3,
      goodsCategoryCode: 'LT',
      goodsCategoryName: 'Lương thực',
      goodsId: 9,
      goodsCode: 'GAO',
      goodsName: 'Gạo',
      uom: 'kg',
      qty: 10,
      unitPrice: 5,
      amount: 50,
      warehouseId: 7,
      warehouseCode: 'K1',
      warehouseName: 'Kho 1',
      note: 'n',
      createdAt: null,
      createdBy: null,
      updatedAt: null,
      updatedBy: null,
      locked: false,
      files: [{ documentId: 4, fileId: 5, fileName: 'a.pdf', fileSize: 1, content: 'Hợp đồng' }],
    });
    expect(rec.date).toBe('2026-10-20');
    expect(rec.categoryLabel).toBe('LT — Lương thực');
    expect(rec.goodsLabel).toBe('GAO — Gạo');
    expect(rec.warehouseLabel).toBe('K1 — Kho 1');
    expect(rec.files[0].content).toBe('Hợp đồng');
  });
});
