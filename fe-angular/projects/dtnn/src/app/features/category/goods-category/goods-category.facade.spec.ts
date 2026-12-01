import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { GoodsCategoryFacade } from './goods-category.facade';
import { GOODS_CATEGORY_DEFAULT_SORT } from './constants/goods-category.const';
import { GoodsCategoryService } from './services/goods-category.service';
import { GoodsCategoryStore } from './store/goods-category.store';
import { ApDomainService } from '../ap-domain/services/ap-domain.service';
import { GoodsCategoryDto } from './dto/goods-category.dto';

describe('GoodsCategoryFacade', () => {
  let facade: GoodsCategoryFacade;
  let store: GoodsCategoryStore;
  let service: jasmine.SpyObj<GoodsCategoryService>;
  let apDomainService: jasmine.SpyObj<ApDomainService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;
  let feedback: jasmine.SpyObj<CrudFeedbackService>;
  let toastService: jasmine.SpyObj<ToastService>;

  const row: GoodsCategoryDto = {
    id: 1,
    categoryCode: 'LT',
    goodsClassName: 'Lương thực',
    ministryCode: 'BTC',
    status: 1,
  };

  const emptyPage = {
    content: [],
    totalElements: 0,
  };

  beforeEach(() => {
    service = jasmine.createSpyObj<GoodsCategoryService>('GoodsCategoryService', [
      'search',
      'delete',
      'getActiveGoodsClassNames',
      'exportExcel',
    ]);
    service.search.and.returnValue(of(emptyPage));
    service.getActiveGoodsClassNames.and.returnValue(of([]));

    apDomainService = jasmine.createSpyObj<ApDomainService>('ApDomainService', ['getByTypeActive']);
    apDomainService.getByTypeActive.and.returnValue(of([]));

    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    feedback = jasmine.createSpyObj<CrudFeedbackService>('CrudFeedbackService', [
      'confirmSoftDelete',
      'showSuccess',
      'showLocalError',
    ]);
    toastService = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'info']);

    TestBed.configureTestingModule({
      providers: [
        GoodsCategoryStore,
        GoodsCategoryFacade,
        { provide: GoodsCategoryService, useValue: service },
        { provide: ApDomainService, useValue: apDomainService },
        { provide: CommonDialogService, useValue: dialog },
        { provide: CrudFeedbackService, useValue: feedback },
        { provide: ToastService, useValue: toastService },
        { provide: TranslateService, useValue: { instant: (key: string) => key } },
      ],
    });

    facade = TestBed.inject(GoodsCategoryFacade);
    store = TestBed.inject(GoodsCategoryStore);
  });

  it('init() gọi search với trang 1 và tải danh sách loại hàng, bộ ngành', () => {
    facade.init();

    expect(service.search).toHaveBeenCalledTimes(1);
    expect(service.search.calls.mostRecent().args[0].page).toBe(1);
    expect(apDomainService.getByTypeActive).toHaveBeenCalledWith('MINISTRY');
    expect(service.getActiveGoodsClassNames).toHaveBeenCalledTimes(1);
  });

  it('init() nạp Mục đích từ AP_DOMAIN TYPE=PURPOSE và danh sách hiển thị nhãn, KHAC chỉ hiện "Khác"', () => {
    apDomainService.getByTypeActive.and.callFake((type: string) =>
      of(
        type === 'PURPOSE'
          ? [
              { id: 1, type, code: 'BAO_QUAN', name: 'Bảo quản', status: 1 },
              { id: 2, type, code: 'KHAC', name: 'Khác', status: 1 },
            ]
          : [],
      ),
    );

    facade.init();

    expect(apDomainService.getByTypeActive).toHaveBeenCalledWith('PURPOSE');
    expect(facade.purposeOptions()).toEqual([
      { value: 'BAO_QUAN', label: 'Bảo quản' },
      { value: 'KHAC', label: 'Khác' },
    ]);
    expect(facade.formatPurposeDisplay('BAO_QUAN')).toBe('Bảo quản');
    expect(facade.formatPurposeDisplay('KHAC')).toBe('Khác');
    expect(facade.formatPurposeDisplay('MA_LA')).toBe('MA_LA');
    expect(facade.formatPurposeDisplay(null)).toBe('—');
  });

  it('search() chuyển điều kiện lọc Mục đích sang service; resetFilter() xoá nó', () => {
    facade.init();

    facade.search({ purpose: 'DU_TRU' });
    expect(service.search.calls.mostRecent().args[0].purpose).toBe('DU_TRU');

    facade.resetFilter();
    expect(service.search.calls.mostRecent().args[0].purpose).toBeUndefined();
  });

  it('sort mặc định là createdAt DESC', () => {
    facade.init();

    const params = service.search.calls.mostRecent().args[0];
    expect(params.sortField).toBe(GOODS_CATEGORY_DEFAULT_SORT.sortField);
    expect(params.sortDirection).toBe(GOODS_CATEGORY_DEFAULT_SORT.sortDirection);
  });

  it('search() đổi điều kiện lọc thì về trang 1', () => {
    facade.init();
    store.setCurrentPage(3);

    facade.search({ categoryCode: 'LT' });

    expect(store.getCurrentPage()).toBe(1);
    expect(service.search.calls.mostRecent().args[0].page).toBe(1);
    expect(service.search.calls.mostRecent().args[0].categoryCode).toBe('LT');
  });

  it('resetFilter() xoá điều kiện lọc và trả sort về mặc định', () => {
    facade.init();
    facade.search({ categoryCode: 'LT' });
    store.setSort('goodsClassName', 'ASC');

    facade.resetFilter();

    const params = service.search.calls.mostRecent().args[0];
    expect(params.categoryCode).toBeUndefined();
    expect(params.sortField).toBe(GOODS_CATEGORY_DEFAULT_SORT.sortField);
    expect(params.sortDirection).toBe(GOODS_CATEGORY_DEFAULT_SORT.sortDirection);
  });

  it('resetFilter(keep) — nút Làm mới bỏ lọc nâng cao nhưng giữ từ khoá tìm nhanh', () => {
    facade.init();
    facade.search({ categoryCode: 'LT', keyword: 'gao' });
    store.setSort('goodsClassName', 'ASC');

    facade.resetFilter({ keyword: 'gao' });

    const params = service.search.calls.mostRecent().args[0];
    expect(params.categoryCode).toBeUndefined();
    expect(params.keyword).toBe('gao');
    expect(params.sortField).toBe(GOODS_CATEGORY_DEFAULT_SORT.sortField);
  });

  it('search lỗi thì bật slowResponse và toastService.error với sticky', () => {
    service.search.and.returnValue(throwError(() => new Error('Timeout or network error')));

    facade.init();

    expect(store.getLoading()).toBeFalse();
    expect(facade.slowResponse()).toBeTrue();
    expect(toastService.error).toHaveBeenCalledWith('common.slowResponseOrTimeout', '', { sticky: true });
  });

  it('openImportDialog hoàn tất có số lượng thì hiện toast importSuccessWithCount', () => {
    dialog.openDialog.and.returnValue(of([row, { ...row, id: 2 }]));

    facade.openImportDialog();

    expect(toastService.success).toHaveBeenCalledWith('goodsCategory.message.importSuccessWithCount');
    expect(store.getCurrentPage()).toBe(1);
  });

  it('formatDate trả về dd/MM/yyyy qua format-date utility hoặc gạch ngang nếu rỗng', () => {
    expect(facade.formatDate('2026-08-22T10:30:00')).toBe('22/08/2026');
    expect(facade.formatDate(null)).toBe('—');
  });


  it('confirmDelete gọi feedback.confirmSoftDelete với đúng key deleteSuccess', () => {
    facade.confirmDelete(row);

    expect(feedback.confirmSoftDelete).toHaveBeenCalledTimes(1);
    const cfg = feedback.confirmSoftDelete.calls.mostRecent().args[0];
    expect(cfg.successKey).toBe('goodsCategory.message.deleteSuccess');

    expect(service.delete).not.toHaveBeenCalled();
    service.delete.and.returnValue(of(void 0));
    cfg.delete$();
    expect(service.delete).toHaveBeenCalledWith(row.id!);
  });

  it('openFormDialog chế độ edit hoàn tất thì hiện toast updateSuccess', () => {
    dialog.openDialog.and.returnValue(of({ isEdit: true, ...row }));

    facade.openFormDialog('edit', row);

    expect(toastService.success).toHaveBeenCalledWith('goodsCategory.message.updateSuccess');
  });

  it('openFormDialog chế độ copy hoàn tất thì hiện toast createSuccess', () => {
    dialog.openDialog.and.returnValue(of({ isEdit: false, ...row }));

    facade.openFormDialog('copy', row);

    expect(toastService.success).toHaveBeenCalledWith('goodsCategory.message.createSuccess');
  });
  // Facade khai ở providers của ROUTE ⇒ Angular giữ nguyên instance khi rời màn (đo bằng
  // RouterTestingHarness 29/09). Trước bản sửa, quay lại màn ô tìm kiếm trống mà vẫn gửi từ khoá cũ.
  it('rời màn (destroy) rồi quay lại (init) thì KHÔNG còn điều kiện lọc cũ', () => {
    facade.init();
    facade.search({ categoryCode: 'KHONG_CO' });
    facade.destroy();

    facade.init();

    expect(service.search.calls.mostRecent().args[0].categoryCode).toBeUndefined();
  });
});
