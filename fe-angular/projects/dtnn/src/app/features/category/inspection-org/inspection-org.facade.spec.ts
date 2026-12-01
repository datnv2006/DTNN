import { TestBed } from '@angular/core/testing';
import { CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { EMPTY, of, throwError } from 'rxjs';
import { ApDomain } from '../ap-domain/dto/ap-domain.dto';
import { ApDomainService } from '../ap-domain/services/ap-domain.service';
import { INSPECTION_ORG_DEFAULT_SORT } from './constants/inspection-org.const';
import { InspectionOrgDto } from './dto/inspection-org.dto';
import { InspectionOrgFacade } from './inspection-org.facade';
import { InspectionOrgService } from './services/inspection-org.service';
import { InspectionOrgStore } from './store/inspection-org.store';

describe('InspectionOrgFacade', () => {
  let facade: InspectionOrgFacade;
  let store: InspectionOrgStore;
  let service: jasmine.SpyObj<InspectionOrgService>;
  let apDomainService: jasmine.SpyObj<ApDomainService>;
  let dialog: jasmine.SpyObj<CommonDialogService>;
  let feedback: jasmine.SpyObj<CrudFeedbackService>;
  let toastService: jasmine.SpyObj<ToastService>;

  const row: InspectionOrgDto = {
    id: 7,
    taxCode: '0100108456',
    name: 'Công ty CP Giám định Vinacontrol',
    orgTypes: ['GiamDinh'],
    representative: 'Nguyễn Văn Hùng',
    representativeIdNo: '001087012345',
    province: 'Hải Phòng',
    ward: 'Phường Ngô Quyền',
    address: '80 Phạm Minh Đức',
    phone: '0225.3836.814',
    registrationNo: '1024/GCN-TĐC',
    registrationEffectiveDate: '2022-01-15',
    foundedDate: '1957-03-04',
    status: 1,
  };

  const orgTypeRows = [
    { code: 'ThuNghiem', name: 'Thử nghiệm' },
    { code: 'GiamDinh', name: 'Giám định' },
    { code: 'KiemDinh', name: 'Kiểm định' },
  ] as ApDomain[];

  beforeEach(() => {
    service = jasmine.createSpyObj<InspectionOrgService>('InspectionOrgService', ['search', 'delete', 'exportExcel']);
    service.search.and.returnValue(of({ content: [], totalElements: 0 }));

    apDomainService = jasmine.createSpyObj<ApDomainService>('ApDomainService', ['getByTypeActive']);
    apDomainService.getByTypeActive.and.callFake((type: string) => of(type === 'ORG_TYPE' ? orgTypeRows : []));

    dialog = jasmine.createSpyObj<CommonDialogService>('CommonDialogService', ['openDialog']);
    dialog.openDialog.and.returnValue(of(undefined));
    feedback = jasmine.createSpyObj<CrudFeedbackService>('CrudFeedbackService', ['showSuccess']);
    toastService = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error', 'warn']);

    TestBed.configureTestingModule({
      providers: [
        InspectionOrgStore,
        InspectionOrgFacade,
        { provide: InspectionOrgService, useValue: service },
        { provide: ApDomainService, useValue: apDomainService },
        { provide: CommonDialogService, useValue: dialog },
        { provide: CrudFeedbackService, useValue: feedback },
        { provide: ToastService, useValue: toastService },
        {
          provide: TranslateService,
          useValue: { instant: (key: string, params?: object) => (params ? `${key}${JSON.stringify(params)}` : key) },
        },
      ],
    });

    facade = TestBed.inject(InspectionOrgFacade);
    store = TestBed.inject(InspectionOrgStore);
  });

  it('init() tải trang 1 và nạp đủ 4 danh mục: Loại tổ chức, Trạng thái, Tỉnh, Phường/Xã', () => {
    facade.init();

    expect(service.search).toHaveBeenCalledTimes(1);
    expect(service.search.calls.mostRecent().args[0].page).toBe(1);
    const types = apDomainService.getByTypeActive.calls.allArgs().map((a) => a[0]);
    expect(types).toEqual(jasmine.arrayContaining(['ORG_TYPE', 'CATSTATUS', 'VN_PROVINCE', 'VN_WARD']));
    expect(facade.orgTypeOptions()).toEqual([
      { value: 'ThuNghiem', label: 'Thử nghiệm' },
      { value: 'GiamDinh', label: 'Giám định' },
      { value: 'KiemDinh', label: 'Kiểm định' },
    ]);
  });

  it('sort mặc định là createdAt DESC', () => {
    facade.init();

    const params = service.search.calls.mostRecent().args[0];
    expect(params.sortField).toBe(INSPECTION_ORG_DEFAULT_SORT.sortField);
    expect(params.sortDirection).toBe(INSPECTION_ORG_DEFAULT_SORT.sortDirection);
  });

  it('search() đổi điều kiện lọc thì về trang 1 và gửi đúng điều kiện', () => {
    facade.init();
    store.setCurrentPage(3);

    facade.search({ keyword: 'vina', orgType: 'GiamDinh', registrationEffectiveFrom: '2022-01-01' });

    const params = service.search.calls.mostRecent().args[0];
    expect(params.page).toBe(1);
    expect(params.keyword).toBe('vina');
    expect(params.orgType).toBe('GiamDinh');
    expect(params.registrationEffectiveFrom).toBe('2022-01-01');
  });

  it('resetFilter() xoá điều kiện lọc và trả sort về mặc định', () => {
    facade.init();
    facade.search({ keyword: 'vina' });
    store.setSort('name', 'ASC');

    facade.resetFilter();

    const params = service.search.calls.mostRecent().args[0];
    expect(params.keyword).toBeUndefined();
    expect(params.sortField).toBe(INSPECTION_ORG_DEFAULT_SORT.sortField);
    expect(params.sortDirection).toBe(INSPECTION_ORG_DEFAULT_SORT.sortDirection);
  });

  it('search lỗi thì bật slowResponse và toast lỗi sticky', () => {
    service.search.and.returnValue(throwError(() => new Error('Timeout')));

    facade.init();

    expect(store.getLoading()).toBeFalse();
    expect(facade.slowResponse()).toBeTrue();
    expect(toastService.error).toHaveBeenCalledWith('common.slowResponseOrTimeout', '', { sticky: true });
  });

  it('changeSort() đổi cột/chiều thì nạp lại ở trang 1; trùng sort hiện tại thì bỏ qua', () => {
    facade.init();
    service.search.calls.reset();

    facade.changeSort({ field: 'name', order: 1 });
    expect(service.search).toHaveBeenCalledTimes(1);
    expect(service.search.calls.mostRecent().args[0].sortField).toBe('name');
    expect(service.search.calls.mostRecent().args[0].sortDirection).toBe('ASC');

    facade.changeSort({ field: 'name', order: 1 });
    facade.changeSort(null);
    expect(service.search).toHaveBeenCalledTimes(1);
  });

  describe('formatOrgTypes()', () => {
    beforeEach(() => facade.init());

    it('rỗng thì hiện gạch ngang', () => {
      expect(facade.formatOrgTypes([])).toBe('—');
      expect(facade.formatOrgTypes(null)).toBe('—');
    });

    it('tối đa 2 nhãn nối bằng "; "', () => {
      expect(facade.formatOrgTypes(['GiamDinh'])).toBe('Giám định');
      expect(facade.formatOrgTypes(['ThuNghiem', 'GiamDinh'])).toBe('Thử nghiệm; Giám định');
    });

    it('quá 2 nhãn thì hiện 2 đầu rồi "; ..."', () => {
      expect(facade.formatOrgTypes(['ThuNghiem', 'GiamDinh', 'KiemDinh'])).toBe('Thử nghiệm; Giám định; ...');
    });

    it('mã không có trong danh mục thì hiện nguyên mã', () => {
      expect(facade.formatOrgTypes(['MaLa'])).toBe('MaLa');
    });
  });

  it('formatDate trả về dd/MM/yyyy hoặc gạch ngang nếu rỗng', () => {
    expect(facade.formatDate('2026-08-22')).toBe('22/08/2026');
    expect(facade.formatDate(null)).toBe('—');
  });

  it('exportExcel() gửi điều kiện lọc hiện tại (không kèm trang) rồi nhả cờ exporting', () => {
    service.exportExcel.and.returnValue(EMPTY);
    facade.init();
    facade.search({ keyword: 'vina', status: 1 });

    facade.exportExcel();

    const args = service.exportExcel.calls.mostRecent().args[0];
    expect(args.keyword).toBe('vina');
    expect(args.status).toBe(1);
    expect(args.page).toBeUndefined();
    expect(facade.exporting()).toBeFalse();
  });

  describe('confirmDelete()', () => {
    it('hộp xác nhận nêu rõ MST + Tên tổ chức', () => {
      facade.confirmDelete(row);

      const config = dialog.openDialog.calls.mostRecent().args[1] as { description: string };
      expect(config.description).toContain(row.taxCode);
      expect(config.description).toContain(row.name);
    });

    it('chưa xác nhận thì không xóa; xác nhận thì xóa, báo thành công và nạp lại danh sách', () => {
      service.delete.and.returnValue(of(void 0));
      facade.init();
      service.search.calls.reset();

      facade.confirmDelete(row);
      expect(service.delete).not.toHaveBeenCalled();

      const config = dialog.openDialog.calls.mostRecent().args[1] as {
        submitHandler: (ref: { close: (v: boolean) => void }) => void;
      };
      const ref = jasmine.createSpyObj('DynamicDialogRef', ['close']);
      config.submitHandler(ref);

      expect(service.delete).toHaveBeenCalledWith(7);
      expect(ref.close).toHaveBeenCalledWith(true);
      expect(feedback.showSuccess).toHaveBeenCalledWith('inspectionOrg.message.deleteSuccess');
      expect(service.search).toHaveBeenCalledTimes(1);
    });

    it('xóa lỗi thì đóng hộp (false) và không báo thành công', () => {
      service.delete.and.returnValue(throwError(() => new Error('fail')));
      facade.confirmDelete(row);

      const config = dialog.openDialog.calls.mostRecent().args[1] as {
        submitHandler: (ref: { close: (v: boolean) => void }) => void;
      };
      const ref = jasmine.createSpyObj('DynamicDialogRef', ['close']);
      config.submitHandler(ref);

      expect(ref.close).toHaveBeenCalledWith(false);
      expect(feedback.showSuccess).not.toHaveBeenCalled();
    });

    it('bản ghi chưa có id thì không mở hộp xác nhận', () => {
      facade.confirmDelete({ ...row, id: undefined });
      expect(dialog.openDialog).not.toHaveBeenCalled();
    });
  });

  describe('openFormDialog()', () => {
    it('Sửa xong thì toast updateSuccess và nạp lại danh sách', () => {
      dialog.openDialog.and.returnValue(of({ isEdit: true }));
      facade.init();
      service.search.calls.reset();

      facade.openFormDialog('edit', row);

      expect(toastService.success).toHaveBeenCalledWith('inspectionOrg.message.updateSuccess');
      expect(service.search).toHaveBeenCalledTimes(1);
    });

    it('Thêm mới xong thì toast createSuccess, xoá bộ lọc và về trang 1', () => {
      dialog.openDialog.and.returnValue(of({ isEdit: false }));
      facade.init();
      facade.search({ keyword: 'abc' });
      const onCreated = jasmine.createSpy('onCreated');

      facade.openFormDialog('create', undefined, onCreated);

      expect(toastService.success).toHaveBeenCalledWith('inspectionOrg.message.createSuccess');
      expect(onCreated).toHaveBeenCalled();
      expect(service.search.calls.mostRecent().args[0].keyword).toBeUndefined();
      expect(service.search.calls.mostRecent().args[0].page).toBe(1);
    });

    it('đóng dialog không lưu (không có kết quả) thì không làm gì', () => {
      dialog.openDialog.and.returnValue(of(undefined));
      facade.openFormDialog('create');
      expect(toastService.success).not.toHaveBeenCalled();
    });

    it('truyền các danh mục đã nạp sang dialog', () => {
      facade.init();
      facade.openFormDialog('view', row);

      const data = dialog.openDialog.calls.mostRecent().args[1] as { mode: string; orgTypeOptions: unknown[] };
      expect(data.mode).toBe('view');
      expect(data.orgTypeOptions).toHaveSize(3);
    });
  });

  describe('openImportDialog()', () => {
    it('có dòng thành công thì toast importSuccessWithCount kèm số lượng, và nạp lại', () => {
      dialog.openDialog.and.returnValue(of({ totalRows: 3, successCount: 2, errorCount: 1 }));
      facade.init();
      service.search.calls.reset();

      facade.openImportDialog();

      expect(toastService.success).toHaveBeenCalledWith('inspectionOrg.message.importSuccessWithCount{"count":2}');
      expect(toastService.warn).toHaveBeenCalledWith('inspectionOrg.message.importHasErrors{"errorCount":1}');
      expect(service.search).toHaveBeenCalledTimes(1);
    });

    it('toàn bộ dòng lỗi thì toast lỗi, không nạp lại', () => {
      dialog.openDialog.and.returnValue(of({ totalRows: 2, successCount: 0, errorCount: 2 }));
      facade.init();
      service.search.calls.reset();

      facade.openImportDialog();

      expect(toastService.error).toHaveBeenCalledWith('inspectionOrg.message.importFailedAll{"errorCount":2}');
      expect(service.search).not.toHaveBeenCalled();
    });

    it('hủy dialog (false) thì không làm gì', () => {
      dialog.openDialog.and.returnValue(of(false));
      facade.openImportDialog();
      expect(toastService.success).not.toHaveBeenCalled();
      expect(toastService.error).not.toHaveBeenCalled();
    });
  });

  // Facade khai ở providers của ROUTE ⇒ Angular giữ nguyên instance khi rời màn: quay lại phải không còn từ khoá cũ.
  it('rời màn (destroy) rồi quay lại (init) thì KHÔNG còn điều kiện lọc cũ', () => {
    facade.init();
    facade.search({ keyword: 'KHONG_CO' });
    facade.destroy();

    facade.init();

    expect(service.search.calls.mostRecent().args[0].keyword).toBeUndefined();
  });
});
