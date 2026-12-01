import type { ComponentFixture } from '@angular/core/testing';
import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { TranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';
import type { QualityOption } from '../../../shared/dto/quality-common.dto';
import { QualityOptionService } from '../../../shared/services/quality-option.service';
import { PreservationLogDialogComponent } from '../../components/preservation-log-dialog/preservation-log-dialog.component';
import type {
  PreservationBook,
  PreservationBookSearchParams,
  PreservationLogDialogData,
} from '../../dto/preservation-book.dto';
import { PreservationBookFacade } from '../../preservation-book.facade';
import { PreservationBookService } from '../../services/preservation-book.service';
import { PreservationBookStore } from '../../store/preservation-book.store';
import { PreservationBookListComponent } from './preservation-book-list.component';

/**
 * Logic của trang danh sách Sổ theo dõi bảo quản — bỏ template (cùng cách spec form dialog) để khỏi kéo cả bộ
 * cmm-* của core. Dùng facade + store THẬT, chỉ giả service: nhờ đó kiểm được điều kiện lọc đến tận tham số gửi
 * `PreservationBookService.search`.
 */
describe('PreservationBookListComponent — logic (bỏ template)', () => {
  let service: jasmine.SpyObj<PreservationBookService>;
  let optionService: jasmine.SpyObj<QualityOptionService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;
  let fixture: ComponentFixture<PreservationBookListComponent>;
  let cmp: PreservationBookListComponent;

  /** Danh mục APPSTATUS mã số 0..4 như DEV (nhãn riêng để thấy được là lấy từ danh mục). */
  const appStatusRows: QualityOption<string>[] = [
    { value: '0', label: 'Dự thảo' },
    { value: '1', label: 'Chờ duyệt' },
    { value: '2', label: 'Từ chối' },
    { value: '3', label: 'Đã duyệt' },
    { value: '4', label: 'Đã hủy' },
  ];

  const openBook: PreservationBook = {
    id: 7,
    bookNo: 'STD-0001/2026',
    approvalStatus: 'DaDuyet',
    logStatus: 'da-mo',
    warehouseId: 40,
    goodsCategoryId: 1,
    goodsId: 11,
  };
  const closedBook: PreservationBook = { ...openBook, id: 8, logStatus: 'da-dong' };

  function create(rows: PreservationBook[] = [openBook], domainRows: QualityOption<string>[] = appStatusRows): void {
    // Một test có thể dựng lại màn nhiều lần (vd. thử nhiều trạng thái sổ) nên phải đặt lại TestBed trước.
    TestBed.resetTestingModule();
    service = jasmine.createSpyObj<PreservationBookService>('PreservationBookService', [
      'search',
      'logs',
      'clusterSource',
      'addLog',
      'criteria',
      'stockInfo',
    ]);
    service.search.and.returnValue(of({ content: rows, totalElements: rows.length, totalPages: 1, pageSize: 10 }));
    service.logs.and.returnValue(of([]));
    service.clusterSource.and.returnValue(of({ categories: [], assignments: new Map<string, string>() }));

    optionService = jasmine.createSpyObj<QualityOptionService>('QualityOptionService', ['warehouseTree', 'domainOptions']);
    optionService.warehouseTree.and.returnValue(of([]));
    optionService.domainOptions.and.callFake((type: string, fallback: QualityOption<string>[]) =>
      of(type === 'APPSTATUS' ? domainRows : fallback),
    );

    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    dialog.openDialog.and.returnValue(of(null));

    TestBed.configureTestingModule({
      providers: [
        PreservationBookStore,
        PreservationBookFacade,
        { provide: PreservationBookService, useValue: service },
        { provide: QualityOptionService, useValue: optionService },
        { provide: CommonDialogService, useValue: dialog },
        { provide: ToastService, useValue: jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'info', 'warn']) },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });
    TestBed.overrideComponent(PreservationBookListComponent, { set: { template: '', imports: [] } });
    fixture = TestBed.createComponent(PreservationBookListComponent);
    fixture.detectChanges(); // ngOnInit → nạp danh mục cụm → tìm lần đầu
    cmp = fixture.componentInstance;
  }

  /** Tham số của lần gọi `service.search` gần nhất — nơi nhìn thấy điều kiện lọc đã dựng. */
  const lastParams = (): PreservationBookSearchParams => service.search.calls.mostRecent().args[0];

  describe('ô tìm nhanh — tìm ngay khi gõ (md dòng 13)', () => {
    it('gõ chữ thì tự tìm sau khi ngừng gõ (300ms), không cần bấm kính lúp / Enter', fakeAsync(() => {
      create();
      service.search.calls.reset();

      cmp.quickForm.controls.keyword.setValue('gạo');
      tick(299);
      expect(service.search).not.toHaveBeenCalled();
      tick(1);

      expect(service.search).toHaveBeenCalledTimes(1);
      expect(lastParams().keyword).toBe('gạo');
    }));

    it('gõ liên tục chỉ gọi API MỘT lần, với từ khóa cuối — không bắn mỗi phím một lần', fakeAsync(() => {
      create();
      service.search.calls.reset();

      for (const text of ['g', 'gạ', 'gạo', 'gạo t']) {
        cmp.quickForm.controls.keyword.setValue(text);
        tick(100);
      }
      tick(300);

      expect(service.search).toHaveBeenCalledTimes(1);
      expect(lastParams().keyword).toBe('gạo t');
    }));

    it('bấm Enter / kính lúp (tìm ngay) rồi hết thời gian chờ: KHÔNG gọi lại API cho cùng từ khóa', fakeAsync(() => {
      create();
      service.search.calls.reset();

      cmp.quickForm.controls.keyword.setValue('muối');
      cmp.handleSearch();
      expect(service.search).toHaveBeenCalledTimes(1);
      tick(500);

      expect(service.search).toHaveBeenCalledTimes(1);
    }));

    it('bấm × (xóa từ khóa) tìm lại đúng một lần dù cả (onClear) lẫn gõ tự động cùng chạy', fakeAsync(() => {
      create();
      cmp.quickForm.controls.keyword.setValue('gạo');
      cmp.handleSearch();
      tick(500);
      service.search.calls.reset();

      cmp.quickForm.controls.keyword.setValue('');
      cmp.handleSearch(); // (onClear)="handleSearch()" trên cmm-search-input
      tick(500);

      expect(service.search).toHaveBeenCalledTimes(1);
      expect(lastParams().keyword).toBe('');
    }));

    it('gõ rồi xóa về đúng từ khóa của lần tìm trước thì không tìm lại', fakeAsync(() => {
      create();
      cmp.quickForm.controls.keyword.setValue('gạo');
      cmp.handleSearch();
      tick(500);
      service.search.calls.reset();

      cmp.quickForm.controls.keyword.setValue('gạo x');
      tick(100);
      cmp.quickForm.controls.keyword.setValue('gạo');
      tick(500);

      expect(service.search).not.toHaveBeenCalled();
    }));

    it('tìm tự động giữ nguyên điều kiện lọc nâng cao đang áp dụng', fakeAsync(() => {
      create();
      cmp.filterForm.controls.approvalStatus.setValue('DaDuyet');
      cmp.handleAdvancedSearch();
      tick(500);
      service.search.calls.reset();

      cmp.quickForm.controls.keyword.setValue('std');
      tick(300);

      expect(lastParams().approvalStatus).toBe('DaDuyet');
    }));
  });

  describe('lọc nâng cao (md dòng 16-25)', () => {
    it('thứ tự trường: Trạng thái → Số lô/ngăn/kho → Điểm kho → Tên hàng → Loại kiểm tra → Số lượng → Thủ kho → Phương thức → Thời gian nhập', () => {
      create();

      expect(Object.keys(cmp.filterForm.controls)).toEqual([
        'approvalStatus',
        'binName',
        'siteId',
        'goodsName',
        'checkType',
        'qty',
        'keeper',
        'preservationMethod',
        'fromDate',
        'toDate',
      ]);
    });

    it('"Số lượng" là MỘT ô chữ: gõ "50.000" gửi qtyKeyword "50000" (khớp cách số hiển thị ở danh sách), không còn qtyFrom/qtyTo', () => {
      create();

      cmp.filterForm.controls.qty.setValue('50.000');
      cmp.handleAdvancedSearch();

      expect(lastParams().qtyKeyword).toBe('50000');
      expect('qtyFrom' in lastParams()).toBeFalse();
      expect('qtyTo' in lastParams()).toBeFalse();
    });

    it('ô Số lượng để trống thì không lọc', () => {
      create();

      cmp.filterForm.controls.qty.setValue('  ');
      cmp.handleAdvancedSearch();

      expect(lastParams().qtyKeyword).toBeFalsy();
    });

    it('Trạng thái "Đã hủy" được gửi lên như các trạng thái khác', () => {
      create();

      cmp.filterForm.controls.approvalStatus.setValue('DaHuy');
      cmp.handleAdvancedSearch();

      expect(lastParams().approvalStatus).toBe('DaHuy');
    });

    it('Làm mới điều kiện lọc xóa cả Số lượng và Trạng thái', () => {
      create();
      cmp.filterForm.controls.qty.setValue('500');
      cmp.filterForm.controls.approvalStatus.setValue('TuChoi');
      cmp.handleAdvancedSearch();

      cmp.handleReset();

      expect(cmp.filterForm.controls.qty.value).toBe('');
      expect(cmp.filterForm.controls.approvalStatus.value).toBeNull();
      expect(lastParams().qtyKeyword).toBeFalsy();
      expect(lastParams().approvalStatus).toBeNull();
    });

    it('Trạng thái lấy từ danh mục dùng chung APPSTATUS (md dòng 17): 5 lựa chọn theo thứ tự md, nhãn của danh mục, có "Đã hủy"', () => {
      create([openBook], appStatusRows.map((row) => ({ ...row, label: `${row.label} (DM)` })));

      expect(optionService.domainOptions).toHaveBeenCalledWith('APPSTATUS', jasmine.any(Array));
      expect(cmp.statusOptions()).toEqual([
        { value: 'DuThao', label: 'Dự thảo (DM)' },
        { value: 'ChoDuyet', label: 'Chờ duyệt (DM)' },
        { value: 'DaDuyet', label: 'Đã duyệt (DM)' },
        { value: 'TuChoi', label: 'Từ chối (DM)' },
        { value: 'DaHuy', label: 'Đã hủy' }, // nhãn md QLCL, không theo danh mục ("Hủy")
      ]);
    });

    it('APPSTATUS chưa khai hoặc lỗi thì vẫn có đủ 5 trạng thái dự phòng (không bao giờ hiện ô trống)', () => {
      create([openBook], []);

      expect(cmp.statusOptions().map((option) => option.value)).toEqual([
        'DuThao',
        'ChoDuyet',
        'DaDuyet',
        'TuChoi',
        'DaHuy',
      ]);
    });
  });

  describe('danh sách — bug tester 27/10', () => {
    it('ô chọn CHỈ bật với sổ Dự thảo; sổ khác bị khóa (TC_QLCL_STDBQ_0095)', () => {
      const draft: PreservationBook = { ...openBook, id: 9, approvalStatus: 'DuThao', logStatus: 'chua-mo' };
      const pending: PreservationBook = { ...openBook, id: 10, approvalStatus: 'ChoDuyet', logStatus: 'chua-mo' };
      create([openBook, draft, pending]);

      expect(cmp.tableRows().map((row) => [row.id, row.disabled])).toEqual([
        [7, true],
        [9, false],
        [10, true],
      ]);
    });

    it('cột Thời gian nhập: "dd/mm/yyyy - dd/mm/yyyy"; một ngày thì ngày đó; trống "—" (TC_QLCL_STDBQ_0051)', () => {
      create();

      expect(cmp.displayImportPeriod({ ...openBook, importFromDate: '2026-10-23', importToDate: '2026-10-23' }))
        .toBe('23/10/2026 - 23/10/2026');
      expect(cmp.displayImportPeriod({ ...openBook, importToDate: '2026-10-21' })).toBe('21/10/2026');
      expect(cmp.displayImportPeriod({ ...openBook, importFromDate: '2026-10-06' })).toBe('06/10/2026');
      expect(cmp.displayImportPeriod(openBook)).toBe('—');
    });

    it('lọc nâng cao: Tìm kiếm áp điều kiện rồi ĐÓNG bảng lọc (md dòng 16)', () => {
      create();
      cmp.toggleAdvancedFilter();
      cmp.filterForm.controls.approvalStatus.setValue('ChoDuyet');
      service.search.calls.reset();

      cmp.handleAdvancedSearch();

      expect(service.search).toHaveBeenCalledTimes(1);
      expect(cmp.advancedFilterVisible()).toBeFalse();
    });
  });

  describe('panel Nhật ký theo dõi bảo quản (md dòng 62-63)', () => {
    it('tiêu đề kèm "Trạng thái sổ" của sổ đang mở: Đã mở / Đã đóng / Chưa mở', () => {
      create([openBook]);
      expect(cmp.logsPanelStatusLabel()).toBe('Đã mở');

      create([closedBook]);
      expect(cmp.logsPanelStatusLabel()).toBe('Đã đóng');

      create([{ ...openBook, approvalStatus: 'DuThao', logStatus: 'chua-mo' }]);
      expect(cmp.logsPanelStatusLabel()).toBe('Chưa mở');
    });

    it('chưa mở dòng nào thì không có nhãn trạng thái', () => {
      create([]);

      expect(cmp.logsPanelStatusLabel()).toBe('');
    });

    it('"Thêm chi tiết sổ" CHỈ hiện khi Trạng thái sổ = Đã mở (bìa Đã duyệt)', () => {
      create([openBook]);
      expect(cmp.canAddLogToSelected()).toBeTrue();

      for (const book of [
        closedBook,
        { ...openBook, approvalStatus: 'DuThao' as const, logStatus: 'chua-mo' as const },
        { ...openBook, approvalStatus: 'ChoDuyet' as const, logStatus: 'chua-mo' as const },
        { ...openBook, approvalStatus: 'TuChoi' as const, logStatus: 'chua-mo' as const },
      ]) {
        create([book]);
        expect(cmp.canAddLogToSelected()).toBeFalse();
      }
    });

    it('bấm "Thêm chi tiết sổ" mở popup Ghi chép bảo quản (thêm mới) cho sổ đang mở, với danh sách Loại kiểm tra của màn', () => {
      create([openBook]);

      cmp.handleAddLog();

      const [component, data] = dialog.openDialog.calls.mostRecent().args as [unknown, PreservationLogDialogData];
      expect(component).toBe(PreservationLogDialogComponent);
      expect(data.mode).toBe('add');
      expect(data.book?.id).toBe(7);
      expect(data.checkTypeOptions).toEqual(cmp.checkTypeOptions());
    });

    it('sổ chưa Đã mở thì bấm (nếu có) cũng không mở popup', () => {
      create([closedBook]);

      cmp.handleAddLog();

      expect(dialog.openDialog).not.toHaveBeenCalled();
    });
  });

  describe('menu ⋮ của dòng — Mở lại sổ (md dòng 49)', () => {
    const actionsOf = (book: PreservationBook): (string | undefined)[] => cmp.rowMenuItems(book).map((item) => item.action);

    it('sổ Đã đóng chưa có sổ hiệu lực khác: có "Mở lại sổ", không có "Đóng sổ"', () => {
      create([closedBook]);

      expect(actionsOf(closedBook)).toContain('reopen');
      expect(actionsOf(closedBook)).not.toContain('close');
    });

    it('sổ Đã đóng mà đã có sổ hiệu lực khác (reopenBlocked): ẨN "Mở lại sổ"', () => {
      create([closedBook]);

      expect(actionsOf({ ...closedBook, id: 9, reopenBlocked: true })).not.toContain('reopen');
    });

    it('menu được cache theo dòng nhưng cờ reopenBlocked đổi trên cùng đối tượng dòng thì menu dựng lại', () => {
      create([closedBook]);
      const row: PreservationBook = { ...closedBook, id: 10, reopenBlocked: false };
      expect(actionsOf(row)).toContain('reopen');

      row.reopenBlocked = true;

      expect(actionsOf(row)).not.toContain('reopen');
    });

    it('sổ Đã mở: có "Đóng sổ", không có "Mở lại sổ"', () => {
      create([openBook]);

      expect(actionsOf(openBook)).toContain('close');
      expect(actionsOf(openBook)).not.toContain('reopen');
    });
  });

  describe('cụm Loại hàng → popup Nhập kết quả xử lý sự cố (md 28/10: khối Phụ kiện chỉ có ở sổ Vật tư - thiết bị)', () => {
    it('đổi cụm thì báo cho facade; mặc định Lương thực', () => {
      create();
      const facade = TestBed.inject(PreservationBookFacade);
      const store = TestBed.inject(PreservationBookStore);
      expect(store.getCluster()).toBe('LUONG_THUC');

      cmp.handleClusterChange('VAT_TU');
      expect(store.getCluster()).toBe('VAT_TU');
      expect(facade).toBeTruthy();

      cmp.handleClusterChange('MUOI');
      expect(store.getCluster()).toBe('MUOI');
    });

    it('dữ liệu trang chi tiết mang cụm đang chọn (CHI TIẾT SỔ cần để mở đúng popup sự cố)', () => {
      create();
      expect(cmp.formData().cluster).toBe('LUONG_THUC');

      cmp.handleClusterChange('VAT_TU');
      expect(cmp.formData().cluster).toBe('VAT_TU');
    });
  });
});
