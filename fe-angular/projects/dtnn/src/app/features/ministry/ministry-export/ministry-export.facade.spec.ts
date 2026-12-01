import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import { MinistryCatalogService } from '../shared/ministry-catalog.service';
import { MinistryDocumentService } from '../shared/ministry-document.service';
import type { MinistryFilter } from '../shared/ministry.dto';
import { MinistryExportFacade } from './ministry-export.facade';
import { MinistryExportService, toExportRecord } from './services/ministry-export.service';
import { MinistryExportStore } from './store/ministry-export.store';

/** Cùng luật với màn Nhập (md Xuất: "giống hệt") — khoá các điểm riêng của Xuất: loại XUẤT, kết quả nhập file. */
describe('MinistryExportFacade', () => {
  let facade: MinistryExportFacade;
  let service: jasmine.SpyObj<MinistryExportService>;
  let catalog: jasmine.SpyObj<MinistryCatalogService>;
  let feedback: jasmine.SpyObj<CrudFeedbackService>;
  let toast: jasmine.SpyObj<ToastService>;

  const ministries = [{ id: null, code: 'BQP', name: 'Bộ Quốc phòng', label: 'BQP — Bộ Quốc phòng', uom: null }];
  const lastFilter = (): MinistryFilter => service.search.calls.mostRecent().args[0];

  beforeEach(() => {
    service = jasmine.createSpyObj<MinistryExportService>('MinistryExportService', [
      'search',
      'delete',
      'importFile',
      'exportList',
      'downloadTemplate',
    ]);
    service.search.and.returnValue(of({ content: [], totalElements: 0 }));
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
    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'warn']);

    TestBed.configureTestingModule({
      providers: [
        MinistryExportStore,
        MinistryExportFacade,
        { provide: MinistryExportService, useValue: service },
        { provide: MinistryCatalogService, useValue: catalog },
        { provide: MinistryDocumentService, useValue: jasmine.createSpyObj('MinistryDocumentService', ['upload']) },
        { provide: CommonDialogService, useValue: jasmine.createSpyObj('CommonDialogService', ['openDialog']) },
        { provide: CrudFeedbackService, useValue: feedback },
        { provide: ToastService, useValue: toast },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    facade = TestBed.inject(MinistryExportFacade);
  });

  it('init() nạp loại XUẤT, lọc sẵn theo Bộ đầu danh sách, trang 1', () => {
    facade.init();
    expect(catalog.getMethods).toHaveBeenCalledWith('EXPORT');
    expect(lastFilter().ministryCode).toBe('BQP');
    expect(service.search.calls.mostRecent().args[1]).toBe(1);
  });

  it('resetFilter() về Bộ mặc định, bỏ lọc nâng cao', () => {
    facade.init();
    facade.search({ ...lastFilter(), ministryCode: null, dateFrom: '2026-10-01' });
    facade.resetFilter();
    expect(lastFilter().ministryCode).toBe('BQP');
    expect(lastFilter().dateFrom).toBeNull();
  });

  it('importFile() có dòng lỗi → cảnh báo; không lỗi → báo thành công', () => {
    service.importFile.and.returnValues(
      of({ total: 4, success: 3, failed: 1, fileName: 'bn-xuat-hang_ket-qua-nhap.xlsx', fileBase64: null }),
      of({ total: 2, success: 2, failed: 0, fileName: null, fileBase64: null }),
    );
    facade.importFile(new File(['x'], 'a.xlsx'));
    expect(toast.warn).toHaveBeenCalledWith('ministryExport.message.importResult');
    facade.importFile(new File(['x'], 'b.xlsx'));
    expect(toast.success).toHaveBeenCalledWith('ministryExport.message.importDone');
  });

  it('importFile() chặn file quá 10MB', () => {
    const big = new File(['x'], 'a.xlsx');
    Object.defineProperty(big, 'size', { value: 10 * 1024 * 1024 + 1 });
    facade.importFile(big);
    expect(feedback.showLocalError).toHaveBeenCalledWith('ministryExport.message.importTooBig');
    expect(service.importFile).not.toHaveBeenCalled();
  });

  it('confirmDelete() xóa cứng rồi nạp lại; lùi trang khi xóa dòng cuối của trang > 1', () => {
    service.search.and.returnValue(of({ content: [{ id: 1 } as never], totalElements: 11 }));
    facade.init();
    facade.changePage({ currentPage: 2, recordPerPage: 10 } as never);
    feedback.confirmHardDelete.and.callFake((config) => config.onDone?.());
    facade.confirmDelete({ id: 1 } as never);
    expect(service.search.calls.mostRecent().args[1]).toBe(1);
  });
});

describe('toExportRecord', () => {
  it('đổi movementDate/description về mô hình chung, giữ nhãn BE dựng sẵn', () => {
    const rec = toExportRecord({
      movementId: 8,
      ministryCode: 'BQP',
      ministryName: 'Bộ Quốc phòng',
      movementDate: '2026-10-21',
      method: 'XUAT_BAN',
      methodName: 'Bán',
      goodsCategoryId: 1,
      goodsCategoryLabel: 'LT — Lương thực',
      goodsId: 2,
      goodsLabel: 'GAO — Gạo',
      uom: 'kg',
      qty: 3,
      unitPrice: 4,
      amount: 12,
      warehouseId: 5,
      warehouseLabel: 'K1 — Kho 1',
      description: 'ghi chú',
      files: [{ documentId: 1, fileId: 2, fileName: 'x.pdf', fileSize: 3, content: 'Quyết định' }],
      locked: true,
      createdAt: null,
      createdBy: null,
      updatedAt: null,
      updatedBy: null,
    });
    expect(rec.id).toBe(8);
    expect(rec.date).toBe('2026-10-21');
    expect(rec.note).toBe('ghi chú');
    expect(rec.methodLabel).toBe('XUAT_BAN — Bán');
    expect(rec.goodsLabel).toBe('GAO — Gạo');
    expect(rec.locked).toBeTrue();
    expect(rec.files[0].fileName).toBe('x.pdf');
  });
});
