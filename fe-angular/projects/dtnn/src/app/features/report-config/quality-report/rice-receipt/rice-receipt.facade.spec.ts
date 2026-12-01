import { HttpErrorResponse, HttpHeaders, HttpResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { ToastService } from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { CommonDialogService } from '@cdtnn-core/ui';
import { SilentHttpError } from '@core/silent-error.interceptor';
import type { SimSignOutcome } from '../../../sim-sign/dto/sim-sign.dto';
import { SIM_SIGN_BASE, SimSignLauncher } from '../../../sim-sign/services/sim-sign-launcher.service';
import { of, throwError } from 'rxjs';
import { ReportDomainOptionService } from '../../shared/services/report-domain-option.service';
import { QualityReportRow, QualityReportUnit, ReportCriteria } from './dto/rice-receipt.dto';
import { NoticeDialogComponent } from './components/notice-dialog/notice-dialog.component';
import { RiceReceiptService } from './services/rice-receipt.service';
import { RiceReceiptFacade } from './rice-receipt.facade';
import { RiceReceiptStore } from './store/rice-receipt.store';

/**
 * Facade là tầng điều phối nên bắt buộc có spec. Khóa các điểm dễ sai:
 *  - trang gửi backend đếm từ 1, store đếm từ 0;
 *  - lần tải đầu không lọc theo năm / Đợt nhập; bấm Tìm kiếm mới áp dụng bộ lọc;
 *  - điều kiện sai thì dừng ở trình duyệt, không gọi mạng (E-01, E-02);
 *  - Lập báo cáo: kiểm tra trước, lỗi thì không mở biểu mẫu; Lưu phải qua câu xác nhận;
 *  - bản Dự thảo phải hỏi file `unsigned`.
 */
describe('RiceReceiptFacade', () => {
  let facade: RiceReceiptFacade;
  let store: RiceReceiptStore;
  let service: jasmine.SpyObj<RiceReceiptService>;
  let toast: jasmine.SpyObj<ToastService>;
  let simSign: jasmine.SpyObj<SimSignLauncher>;
  let optionService: jasmine.SpyObj<ReportDomainOptionService>;
  /** `true` = người dùng bấm Xác nhận ở hộp xác nhận; `false` = bấm Quay lại. */
  let acceptConfirm: boolean;
  let confirmDescription: string;
  /** Giá trị popup trả về khi đóng: `{ pin }` của popup ký số, `{ reason }` của popup lý do, `null` = bấm Hủy / ✕. */
  let dialogResult: unknown;
  let dialogData: unknown;
  /** Nội dung các popup "Thông báo" (NoticeDialogComponent của màn) đã mở. */
  let notices: string[];

  const emptyPage = { content: [], totalElements: 0, totalPages: 0, pageNumber: 0, pageSize: 10, numberOfElements: 0 };
  /** Như backend trả: đơn vị của người dùng đứng đầu, rồi các đơn vị con (đọc từ `SYNC_ORG_UNIT`). */
  const units: QualityReportUnit[] = [
    { id: 121, code: 'CCKV1', name: 'Chi cục KV I', level: 'BRANCH', parentId: 120 },
    { id: 122, code: 'DK1', name: 'Điểm kho 1', level: 'SITE', parentId: 121 },
    { id: 123, code: 'K1', name: 'Kho 1', level: 'BUILDING', parentId: 122 },
  ];
  const valid: ReportCriteria = {
    orgId: 121,
    orgLevel: null,
    year: 2025,
    batch: '2',
    approvalStatus: null,
  };
  const pdf = (): HttpResponse<Blob> =>
    new HttpResponse({ body: new Blob(['%PDF'], { type: 'application/pdf' }), headers: new HttpHeaders() });
  const row = (overrides: Partial<QualityReportRow> = {}): QualityReportRow => ({
    reportInstanceId: 7,
    reportCode: 'CLGNK/001/2025/CCKV1-KTBQ',
    reportConfigCode: 'CLGNK',
    reportConfigName: 'Báo cáo chất lượng gạo nhập kho',
    orgId: 121,
    orgCode: 'CCKV1',
    orgName: 'Chi cục KV I',
    periodType: 'N',
    year: 2025,
    batch: '2',
    performerName: 'demo_chicuc',
    performedAt: '07/10/2026 09:00:00',
    performerPosition: null,
    approvalStatus: 'DRAFT',
    canDelete: true,
    ...overrides,
  });

  it('submits only after confirmation and refreshes the list', () => {
    facade.init();
    service.search.calls.reset();
    facade.submitReport(row({ canSubmit: true }));
    expect(service.submit).toHaveBeenCalledWith(7, '1234');
    expect(store.getBusy()).toBeFalse();
    expect(confirmDescription).toContain('qualityReport.confirm.action.submit');
    expect(service.search).toHaveBeenCalled();
  });

  describe('gửi duyệt khi ký số SIM bật', () => {
    beforeEach(() => simSign.isEnabled.and.returnValue(of(true)));

    it('KHÔNG hỏi PIN: gửi duyệt không kèm PIN rồi mở màn ký khi BE báo simSignRequired', () => {
      const submitted = row({ approvalStatus: 'PENDING', canSubmit: false, simSignRequired: true } as never);
      service.submit.and.returnValue(of(submitted));
      simSign.signAfterSubmit.and.returnValue(of<SimSignOutcome | null>('cancelled'));

      facade.submitReport(row({ canSubmit: true }));

      expect(dialogData).toBeUndefined();
      expect(service.submit).toHaveBeenCalledOnceWith(7, undefined);
      expect(simSign.signAfterSubmit).toHaveBeenCalledOnceWith({ baseUrl: SIM_SIGN_BASE.qualityReport, id: 7 }, submitted);
    });

    it('ký xong ⇒ nạp lại chi tiết báo cáo', () => {
      service.submit.and.returnValue(of(row({ canSubmit: false, simSignRequired: true } as never)));
      simSign.signAfterSubmit.and.returnValue(of<SimSignOutcome | null>('signed'));
      service.detail.calls.reset();

      facade.submitReport(row({ canSubmit: true }));

      expect(service.detail).toHaveBeenCalledWith(7);
    });

    it('không lấy được cấu hình ⇒ dừng, không gửi, không rơi về hộp PIN', () => {
      simSign.isEnabled.and.returnValue(of(null));

      facade.submitReport(row({ canSubmit: true }));

      expect(service.submit).not.toHaveBeenCalled();
      expect(dialogData).toBeUndefined();
    });
  });

  it('retains a saved draft if save-and-submit signing fails', () => {
    facade.init();
    facade.startCreate(valid);
    service.submit.and.returnValue(throwError(() => ({ status: 500 })));
    facade.saveAndSubmit();
    expect(service.create).toHaveBeenCalledTimes(1);
    expect(service.submit).toHaveBeenCalledWith(7, '1234');
    expect(facade.viewer()?.mode).toBe('detail');
    expect(facade.viewer()?.row?.approvalStatus).toBe('DRAFT');
    expect(store.getBusy()).toBeFalse();
  });

  it('does not submit without permission or when confirmation is cancelled', () => {
    facade.submitReport(row({ canSubmit: false }));
    acceptConfirm = false;
    facade.submitReport(row({ canSubmit: true }));
    expect(service.submit).not.toHaveBeenCalled();
  });

  it('approves only the assigned row and clears busy on errors', () => {
    facade.approveReport(row({ canApprove: false }));
    expect(service.approve).not.toHaveBeenCalled();
    service.approve.and.returnValue(throwError(() => ({ status: 409 })));
    facade.approveReport(row({ approvalStatus: 'PENDING', canApprove: true }));
    expect(service.approve).toHaveBeenCalledWith(7, '1234');
    expect(store.getBusy()).toBeFalse();
  });

  describe('ký số SIM', () => {
    const pendingRow = () => row({ approvalStatus: 'PENDING', canApprove: true });

    it('SIM bật + ký xong: nạp lại báo cáo, KHÔNG hiện hộp PIN và KHÔNG gọi API duyệt cũ', () => {
      simSign.sign.and.returnValue(of<SimSignOutcome>('signed'));
      service.detail.and.returnValue(of(row({ approvalStatus: 'APPROVED' })));

      facade.approveReport(pendingRow());

      expect(simSign.sign).toHaveBeenCalledOnceWith({ baseUrl: SIM_SIGN_BASE.qualityReport, id: 7 });
      expect(service.approve).not.toHaveBeenCalled();
      expect(service.detail).toHaveBeenCalledWith(7);
      expect(confirmDescription).toBe('');
      expect(store.getBusy()).toBeFalse();
    });

    it('SIM bật, người dùng bỏ ký: không gọi API nào', () => {
      simSign.sign.and.returnValue(of<SimSignOutcome>('cancelled'));
      service.detail.calls.reset();

      facade.approveReport(pendingRow());

      expect(service.approve).not.toHaveBeenCalled();
      expect(service.detail).not.toHaveBeenCalled();
    });

    it('không có quyền duyệt thì không mở màn ký', () => {
      facade.approveReport(row({ canApprove: false }));
      expect(simSign.sign).not.toHaveBeenCalled();
    });
  });

  describe('Từ chối và Hủy (BA chung, nút thao tác theo luồng phê duyệt)', () => {
    it('Từ chối: popup lý do → xác nhận → gọi API với lý do đã bỏ khoảng trắng → đóng chi tiết, tải lại', () => {
      facade.init();
      facade.openDetail(row({ approvalStatus: 'PENDING', canReject: true }));
      service.search.calls.reset();
      dialogResult = { reason: '  Sai số liệu lô C3.N3 ' };

      facade.rejectReport(row({ approvalStatus: 'PENDING', canReject: true }));

      expect(dialogData).toEqual({ kind: 'reject' });
      expect(confirmDescription).toContain('qualityReport.confirm.action.reject');
      expect(service.reject).toHaveBeenCalledWith(7, 'Sai số liệu lô C3.N3');
      expect(facade.viewer()).toBeNull();
      expect(service.search).toHaveBeenCalled();
      expect(toast.success).toHaveBeenCalledWith('qualityReport.message.rejectSuccess');
      expect(store.getBusy()).toBeFalse();
    });

    it('Từ chối: không có quyền, đóng popup lý do hoặc chọn hủy ở câu xác nhận thì không gọi API', () => {
      dialogResult = { reason: 'lý do' };
      facade.rejectReport(row({ approvalStatus: 'PENDING', canReject: false }));

      dialogResult = null;
      facade.rejectReport(row({ approvalStatus: 'PENDING', canReject: true }));

      dialogResult = { reason: '   ' };
      facade.rejectReport(row({ approvalStatus: 'PENDING', canReject: true }));

      dialogResult = { reason: 'lý do' };
      acceptConfirm = false;
      facade.rejectReport(row({ approvalStatus: 'PENDING', canReject: true }));

      expect(service.reject).not.toHaveBeenCalled();
    });

    it('Hủy: chỉ khi canCancel; popup Lý do hủy → xác nhận → gọi API → đóng chi tiết, tải lại', () => {
      facade.init();
      dialogResult = { reason: 'lý do' };
      facade.cancelReport(row({ approvalStatus: 'APPROVED', canCancel: false }));
      expect(service.cancel).not.toHaveBeenCalled();

      facade.openDetail(row({ approvalStatus: 'APPROVED', canCancel: true }));
      service.search.calls.reset();
      dialogResult = { reason: ' Lập nhầm đợt ' };
      facade.cancelReport(row({ approvalStatus: 'APPROVED', canCancel: true }));

      expect(dialogData).toEqual({ kind: 'cancel' });
      expect(confirmDescription).toContain('qualityReport.confirm.action.cancel');
      expect(service.cancel).toHaveBeenCalledWith(7, 'Lập nhầm đợt');
      expect(facade.viewer()).toBeNull();
      expect(service.search).toHaveBeenCalled();
      expect(toast.success).toHaveBeenCalledWith('qualityReport.message.cancelSuccess');
    });

    it('Hủy: chọn hủy ở câu xác nhận hoặc bấm Hủy / ✕ của popup thì không gọi API', () => {
      dialogResult = null;
      facade.cancelReport(row({ approvalStatus: 'APPROVED', canCancel: true }));
      dialogResult = { reason: 'lý do' };
      acceptConfirm = false;
      facade.cancelReport(row({ approvalStatus: 'APPROVED', canCancel: true }));
      expect(service.cancel).not.toHaveBeenCalled();
    });

    it('Hủy lỗi (vd E-12 trạng thái đã đổi): mở khóa nút, tải lại danh sách và chi tiết', () => {
      facade.init();
      facade.openDetail(row({ approvalStatus: 'APPROVED', canCancel: true }));
      service.search.calls.reset();
      service.detail.calls.reset();
      service.cancel.and.returnValue(throwError(() => ({ status: 400 })));
      dialogResult = { reason: 'lý do' };

      facade.cancelReport(row({ approvalStatus: 'APPROVED', canCancel: true }));

      expect(store.getBusy()).toBeFalse();
      expect(service.search).toHaveBeenCalled();
      expect(service.detail).toHaveBeenCalledWith(7);
      expect(toast.success).not.toHaveBeenCalled();
    });
  });

  beforeEach(() => {
    service = jasmine.createSpyObj<RiceReceiptService>('RiceReceiptService', [
      'units',
      'search',
      'preview',
      'checkCreate',
      'create',
      'file',
      'export',
      'delete',
      'submit',
      'approve',
      'reject',
      'cancel',
      'detail',
    ]);
    service.units.and.returnValue(of(units));
    service.search.and.returnValue(of(emptyPage));
    service.preview.and.callFake(() => of(pdf()));
    service.file.and.callFake(() => of(pdf()));
    service.checkCreate.and.returnValue(of({ expectedCode: 'CLGNK/001/2025/CCKV1-KTBQ', source: 'SIGNED' }));
    service.create.and.returnValue(of(row()));
    service.delete.and.returnValue(of(undefined));
    service.detail.and.returnValue(of(row()));
    service.submit.and.returnValue(of(row({ approvalStatus: 'PENDING', canSubmit: false })));
    service.approve.and.returnValue(of(row({ approvalStatus: 'APPROVED', canApprove: false })));
    service.reject.and.returnValue(of(row({ approvalStatus: 'REJECTED', reason: 'Sai số liệu lô C3.N3' })));
    service.cancel.and.returnValue(of(row({ approvalStatus: 'CANCELLED', reason: 'Lập nhầm đợt' })));
    dialogResult = { pin: '1234' };
    dialogData = undefined;
    notices = [];

    // Mặc định như khi danh mục rỗng hoặc lỗi: service thật trả lại đúng danh sách dự phòng được truyền vào.
    optionService = jasmine.createSpyObj<ReportDomainOptionService>(
      'ReportDomainOptionService',
      ['domainOptions', 'domainOptionsByStatus', 'refreshDomainOptions'],
    );
    optionService.domainOptions.and.callFake((type, fallback) =>
      of(
        type === 'DOTNHAP'
          ? [
              { value: '1', label: 'Đợt 1' },
              { value: '2', label: 'Đợt 2' },
              { value: '5', label: 'Đợt 5' },
              { value: 'BATCH-2027', label: 'Đợt nhập thử nghiệm' },
            ]
          : fallback,
      ),
    );
    optionService.domainOptionsByStatus.and.returnValue(of([{ value: 'OLD-BATCH', label: 'Tên đợt đã đổi' }]));

    toast = jasmine.createSpyObj<ToastService>('ToastService', ['success', 'error']);
    // Ký số SIM tắt ⇒ luồng PIN cũ (các ca bên dưới); ca ký SIM đổi giá trị trả về của `simSign.sign`.
    simSign = jasmine.createSpyObj<SimSignLauncher>('SimSignLauncher', ['sign', 'signAfterSubmit', 'isEnabled']);
    simSign.sign.and.returnValue(of<SimSignOutcome>('disabled'));
    simSign.signAfterSubmit.and.returnValue(of(null));
    simSign.isEnabled.and.returnValue(of(false));
    acceptConfirm = true;
    confirmDescription = '';

    TestBed.configureTestingModule({
      providers: [
        {
          provide: CommonDialogService,
          useValue: {
            openDialog: (component: unknown, data: unknown) => {
              if (component === NoticeDialogComponent) {
                notices.push((data as { message: string }).message);
                return of(true);
              }
              dialogData = data;
              return of(dialogResult);
            },
          },
        },
        RiceReceiptStore,
        RiceReceiptFacade,
        { provide: RiceReceiptService, useValue: service },
        { provide: ReportDomainOptionService, useValue: optionService },
        { provide: ToastService, useValue: toast },
        { provide: SimSignLauncher, useValue: simSign },
        {
          provide: CrudFeedbackService,
          useValue: {
            confirm: (config: { descriptionKey: string; onConfirm: () => void }) => {
              confirmDescription = config.descriptionKey;
              if (acceptConfirm) {
                config.onConfirm();
              }
            },
          },
        },
        {
          provide: TranslateService,
          useValue: {
            instant: (key: string, params?: Record<string, unknown>) =>
              params ? `${key}|${JSON.stringify(params)}` : key,
          },
        },
      ],
    });

    facade = TestBed.inject(RiceReceiptFacade);
    store = TestBed.inject(RiceReceiptStore);
  });

  afterEach(() => facade.destroy());

  describe('vào màn', () => {
    it('nạp đơn vị của người dùng rồi tự tải mọi báo cáo một lần, không lọc năm / đợt, trang 1', () => {
      facade.init();

      expect(store.getUnits().map((unit) => unit.value)).toEqual([121, 122, 123]);
      expect(store.getUnits().map((unit) => unit.depth)).toEqual([0, 1, 2]);
      expect(store.getUnits()[0].label).toBe('Chi cục KV I [CCKV1]');
      expect(service.search).toHaveBeenCalledTimes(1);
      const [code, criteria, paging] = service.search.calls.mostRecent().args;
      expect(code).toBe('CLGNK');
      expect(criteria.orgId).toBe(121);
      expect(criteria.year).toBeNull();
      expect(criteria.batch).toBeNull();
      expect(criteria.approvalStatus).toBeNull();
      expect(paging.page).toBe(1);
    });

    it('bộ lọc và popup mặc định năm hiện tại − 1, Đợt nhập Tất cả', () => {
      facade.init();

      const defaults = facade.defaultCriteria();
      expect(defaults.year).toBe(new Date().getFullYear() - 1);
      expect(defaults.batch).toBeNull();
      expect(defaults.orgId).toBe(121);
    });

    it('Làm mới (loadAll) tải lại toàn bộ, bỏ điều kiện đã tìm', () => {
      facade.init();
      facade.search(valid);

      facade.loadAll();

      const [, criteria, paging] = service.search.calls.mostRecent().args;
      expect(criteria.year).toBeNull();
      expect(criteria.batch).toBeNull();
      expect(paging.page).toBe(1);
    });

    it('tài khoản chưa gán đơn vị thì không tìm kiếm và báo thiếu đơn vị (E-16)', () => {
      service.units.and.returnValue(throwError(() => new Error('400')));

      facade.init();

      expect(service.search).not.toHaveBeenCalled();
      expect(facade.noUnit()).toBeTrue();
    });
  });

  describe('nhãn từ Danh mục dùng chung', () => {
    /** Danh mục trả mã số; màn dùng mã chữ của backend nên phải ánh xạ cố định. */
    const catalog: Record<string, { value: string; label: string }[]> = {
      APPSTATUS: [
        { value: '0', label: 'Dự thảo (DM)' },
        { value: '1', label: 'Chờ duyệt (DM)' },
        { value: '2', label: 'Từ chối (DM)' },
        { value: '3', label: 'Đã duyệt (DM)' },
        { value: '4', label: 'Hủy (DM)' },
      ],
      UNITLEVEL: [
        { value: '1', label: 'Cục (DM)' },
        { value: '2', label: 'Chi cục (DM)' },
        { value: '3', label: 'Điểm kho (DM)' },
        { value: '4', label: 'Kho (DM)' },
        { value: '5', label: 'Ngăn (DM)' },
        { value: '6', label: 'Lô (DM)' },
      ],
      CHUKYBC: [
        { value: 'T', label: 'Tháng (DM)' },
        { value: 'N', label: 'Năm (DM)' },
      ],
      DOTNHAP: [
        { value: '1', label: 'Đợt 1' },
        { value: '2', label: 'Đợt 2' },
        { value: '5', label: 'Đợt 5' },
        { value: 'BATCH-2027', label: 'Đợt nhập thử nghiệm' },
      ],
    };

    it('Trạng thái lấy từ APPSTATUS theo ánh xạ DRAFT→0, PENDING→1, REJECTED→2, APPROVED→3, CANCELLED→4', () => {
      optionService.domainOptions.and.callFake((type) => of(catalog[type]));

      facade.init();

      expect(facade.statusOptions()).toEqual([
        { value: 'DRAFT', label: 'Dự thảo (DM)' },
        { value: 'PENDING', label: 'Chờ duyệt (DM)' },
        { value: 'APPROVED', label: 'Đã duyệt (DM)' },
        { value: 'REJECTED', label: 'Từ chối (DM)' },
        { value: 'CANCELLED', label: 'Hủy (DM)' },
      ]);
      expect(facade.statusLabel('REJECTED')).toBe('Từ chối (DM)');
    });

    it('Cấp đơn vị lấy 4 mã đầu của UNITLEVEL; Kỳ báo cáo chỉ lấy mã N của CHUKYBC', () => {
      optionService.domainOptions.and.callFake((type) => of(catalog[type]));

      facade.init();

      expect(facade.levelLabel('DEPT')).toBe('Cục (DM)');
      expect(facade.levelLabel('SITE')).toBe('Điểm kho (DM)');
      expect(facade.levelLabel('BUILDING')).toBe('Kho (DM)');
      expect(facade.periodOptions()).toEqual([{ value: 'N', label: 'Năm (DM)' }]);
    });

    it('nạp lựa chọn đợt từ DOTNHAP và dùng nhãn hiện tại kể cả với mã đã ngừng hiệu lực', () => {
      facade.init();

      expect(optionService.refreshDomainOptions).toHaveBeenCalledWith('DOTNHAP');
      expect(facade.batchOptions()).toEqual([
        { value: '1', label: 'Đợt 1' },
        { value: '2', label: 'Đợt 2' },
        { value: '5', label: 'Đợt 5' },
        { value: 'BATCH-2027', label: 'Đợt nhập thử nghiệm' },
      ]);
      expect(facade.batchLabel('OLD-BATCH')).toBe('Tên đợt đã đổi');
    });

    it('danh mục rỗng hoặc lỗi thì dùng nhãn dự phòng của từ điển', () => {
      facade.init();

      expect(optionService.domainOptions.calls.allArgs().map(([type]) => type)).toEqual([
        'APPSTATUS',
        'UNITLEVEL',
        'CHUKYBC',
        'DOTNHAP',
      ]);
      expect(optionService.domainOptionsByStatus).toHaveBeenCalledWith('DOTNHAP', 0, true);
      expect(facade.statusLabel('DRAFT')).toBe('qualityReport.status.draft');
      expect(facade.levelLabel('BRANCH')).toBe('qualityReport.level.branch');
      expect(facade.periodOptions()).toEqual([{ value: 'N', label: 'qualityReport.period.year' }]);
    });

    it('danh mục thiếu một mã thì riêng mã đó dùng nhãn dự phòng; trạng thái lạ hiện nguyên mã', () => {
      optionService.domainOptions.and.callFake((type) => of(type === 'APPSTATUS' ? catalog['APPSTATUS'].slice(0, 4) : catalog[type]));

      facade.init();

      expect(facade.statusLabel('APPROVED')).toBe('Đã duyệt (DM)');
      expect(facade.statusLabel('CANCELLED')).toBe('qualityReport.status.cancelled');
      expect(facade.statusLabel('UNKNOWN')).toBe('UNKNOWN');
    });
  });

  describe('tìm kiếm', () => {
  beforeEach(() => {
      facade.init();
      service.search.calls.reset();
    });

    it('chưa chọn Thời gian thì báo E-01 và không gọi mạng', () => {
      facade.search({ ...valid, year: null });

      expect(service.search).not.toHaveBeenCalled();
      expect(notices).toContain('qualityReport.validation.periodRequired');
    });

    it('Đợt nhập Tất cả vẫn tìm được và không lọc theo đợt; đổi điều kiện thì về trang đầu', () => {
      store.setCurrentPage(4);

      facade.search({ ...valid, batch: null });

      expect(notices).toEqual([]);
      expect(store.getCurrentPage()).toBe(0);
      const [, criteria, paging] = service.search.calls.mostRecent().args;
      expect(criteria.batch).toBeNull();
      expect(paging.page).toBe(1);
    });

    it('chọn mã đợt động thì gửi nguyên mã đó', () => {
      facade.search({ ...valid, batch: 'BATCH-2027' });

      expect(service.search.calls.mostRecent().args[1].batch).toBe('BATCH-2027');
    });

    it('changePage() nhận trang đếm từ 1 của paginator, gửi đúng trang đó và giữ điều kiện đã tìm', () => {
      facade.search(valid);
      facade.changePage({ currentPage: 2, recordPerPage: 20 } as never);

      const [, criteria, paging] = service.search.calls.mostRecent().args;
      expect(paging.page).toBe(2);
      expect(paging.pageSize).toBe(20);
      expect(facade.currentPage()).toBe(1);
      expect(criteria.batch).toBe('2');
      expect(criteria.year).toBe(2025);
    });

    it('changePage() đổi số bản ghi/trang (paginator emit trang 1) thì gửi trang 1', () => {
      facade.search(valid);
      facade.changePage({ currentPage: 1, recordPerPage: 5 } as never);

      const [, , paging] = service.search.calls.mostRecent().args;
      expect(paging.page).toBe(1);
      expect(paging.pageSize).toBe(5);
    });

    it('API lỗi thì tắt cờ đang tải', () => {
      service.search.and.returnValue(throwError(() => new Error('500')));

      facade.search(valid);

      expect(facade.loading()).toBeFalse();
    });
  });

  describe('Xem báo cáo / Xuất excel', () => {
    beforeEach(() => facade.init());

    it('Đợt nhập Tất cả thì Xem báo cáo báo E-02 và không gọi mạng', () => {
      facade.viewReport({ ...valid, batch: null });

      expect(service.preview).not.toHaveBeenCalled();
      expect(notices).toContain('qualityReport.validation.batchRequired');
    });

    it('mã đợt không có trong danh mục thì báo E-02; thiếu Thời gian thì báo E-01 trước', () => {
      facade.exportExcel({ ...valid, batch: 'UNKNOWN' });
      expect(notices).toContain('qualityReport.validation.batchRequired');

      facade.exportExcel({ ...valid, year: null, batch: null });
      expect(notices).toContain('qualityReport.validation.periodRequired');
      expect(service.preview).not.toHaveBeenCalled();
    });

    it('cho phép xem báo cáo với mã đợt động và gửi đúng điều kiện cho backend', () => {
      facade.viewReport({ ...valid, batch: 'BATCH-2027' });

      expect(notices).toEqual([]);
      expect(service.preview.calls.mostRecent().args[0].criteria.batch).toBe('BATCH-2027');
      expect(facade.viewer()?.mode).toBe('preview');
    });

    it('hợp lệ thì gọi preview với nguồn theo checkbox và mở khung xem', () => {
      store.toggleSource('SIGNED', true);

      facade.viewReport(valid);

      const params = service.preview.calls.mostRecent().args[0];
      expect(params.source).toBe('SIGNED');
      expect(params.format).toBe('PDF');
      expect(params.forCreate).toBeFalse();
      expect(facade.viewer()?.mode).toBe('preview');
    });

    it('lỗi nằm trong blob thì hiện đúng thông báo của backend (E-07)', async () => {
      const body = new Blob([JSON.stringify({ detail: 'Chưa có dữ liệu cấp Điểm kho đã ký' })]);
      service.preview.and.returnValue(throwError(() => ({ error: body })));

      facade.viewReport(valid);
      // Đọc Blob là thao tác bất đồng bộ thật của trình duyệt nên phải chờ một nhịp.
      await new Promise((resolve) => setTimeout(resolve, 50));

      expect(notices).toContain('Chưa có dữ liệu cấp Điểm kho đã ký');
      expect(facade.viewer()).toBeNull();
      expect(facade.busy()).toBeFalse();
    });

    it('lỗi blob không đọc được thì hiện thông báo chung E-13', async () => {
      service.preview.and.returnValue(throwError(() => ({ error: new Blob(['not-json']) })));

      facade.viewReport(valid);
      await new Promise((resolve) => setTimeout(resolve, 50));

      expect(notices).toContain('qualityReport.message.failed');
      expect(facade.busy()).toBeFalse();
    });

    it('mở PDF bằng blob URL và thu hồi URL khi đóng khung xem', () => {
      spyOn(URL, 'createObjectURL').and.returnValue('blob:http://localhost/clgnk-preview');
      const revoke = spyOn(URL, 'revokeObjectURL');

      facade.viewReport(valid);

      expect(facade.viewer()?.url).toBe('blob:http://localhost/clgnk-preview');
      expect(facade.viewer()?.fileName).toBe('CLGNK.pdf');
      facade.closeViewer();
      expect(revoke).toHaveBeenCalledOnceWith('blob:http://localhost/clgnk-preview');
    });
  });

  describe('Lập báo cáo', () => {
    beforeEach(() => facade.init());

    it('Đơn vị là Kho: hiện hộp Thông báo "Kho không được phép lập báo cáo", không gọi check-create', () => {
      facade.notifyBuildingCannotCreate();

      expect(notices).toEqual(['qualityReport.validation.buildingCannotCreate']);
      expect(service.checkCreate).not.toHaveBeenCalled();
    });

    it('điều kiện sai thì dừng, không gọi check-create', () => {
      facade.startCreate({ ...valid, year: null });

      expect(service.checkCreate).not.toHaveBeenCalled();
      expect(notices).toContain('qualityReport.validation.periodRequired');
    });

    it('chưa chọn Đợt nhập thì báo E-02, không gọi check-create', () => {
      facade.startCreate({ ...valid, batch: null });

      expect(service.checkCreate).not.toHaveBeenCalled();
      expect(notices).toContain('qualityReport.validation.batchRequired');
    });

    it('Xuất excel trong popup: gọi preview XLSX với forCreate, không kiểm tra trùng, không mở biểu mẫu', () => {
      facade.exportCreateExcel(valid);

      const params = service.preview.calls.mostRecent().args[0];
      expect(params.format).toBe('XLSX');
      expect(params.forCreate).toBeTrue();
      expect(params.criteria.batch).toBe('2');
      expect(service.checkCreate).not.toHaveBeenCalled();
      expect(facade.viewer()).toBeNull();
    });

    it('Xuất excel trong popup khi chưa chọn Đợt nhập thì báo E-02', () => {
      facade.exportCreateExcel({ ...valid, batch: null });

      expect(service.preview).not.toHaveBeenCalled();
      expect(notices).toContain('qualityReport.validation.batchRequired');
    });

    it('check-create lỗi (E-06, E-07) thì hiện hộp Thông báo với nội dung của backend, không bật toast', async () => {
      const response = new HttpErrorResponse({ status: 400, error: { detail: 'Đã tồn tại báo cáo của Chi cục KV I' } });
      service.checkCreate.and.returnValue(throwError(() => new SilentHttpError(response)));

      facade.startCreate(valid);
      await new Promise((resolve) => setTimeout(resolve, 0));

      expect(notices).toEqual(['Đã tồn tại báo cáo của Chi cục KV I']);
      expect(toast.error).not.toHaveBeenCalled();
    });

    it('check-create lỗi (E-06, E-07) thì không dựng biểu mẫu', () => {
      service.checkCreate.and.returnValue(throwError(() => new Error('400')));

      facade.startCreate(valid);

      expect(service.preview).not.toHaveBeenCalled();
      expect(facade.viewer()).toBeNull();
      expect(facade.busy()).toBeFalse();
    });

    it('qua kiểm tra thì gọi preview với forCreate và mở màn hình lập', () => {
      const opened = jasmine.createSpy('opened');

      facade.startCreate(valid, opened);

      expect(service.preview.calls.mostRecent().args[0].forCreate).toBeTrue();
      expect(facade.viewer()?.mode).toBe('create');
      expect(opened).toHaveBeenCalled();
      // Tiêu đề màn hình lập hiện mã dự kiến (như demo hiện mã báo cáo ở đầu khung xem).
      expect(facade.viewer()?.reportCode).toBe('CLGNK/001/2025/CCKV1-KTBQ');
    });

    it('Lưu: xác nhận → create → đóng khung → tải lại danh sách', () => {
      facade.startCreate(valid);
      service.search.calls.reset();

      facade.save();

      expect(confirmDescription).toContain('qualityReport.confirm.template');
      expect(confirmDescription).toContain('Chi cục KV I');
      expect(confirmDescription).toContain('qualityReport.confirm.batch|{\\"batch\\":\\"Đợt 2\\"}');
      expect(service.create).toHaveBeenCalledTimes(1);
      expect(service.create.calls.mostRecent().args[1].batch).toBe('2');
      expect(facade.viewer()).toBeNull();
      expect(service.search).toHaveBeenCalledTimes(1);
      expect(toast.success).toHaveBeenCalled();
    });

    it('bấm Quay lại ở câu xác nhận thì không lưu', () => {
      acceptConfirm = false;
      facade.startCreate(valid);

      facade.save();

      expect(service.create).not.toHaveBeenCalled();
      expect(facade.viewer()?.mode).toBe('create');
    });

  });

  describe('bản đã lưu', () => {
    beforeEach(() => facade.init());

    it('bản Dự thảo hỏi file unsigned, trạng thái khác hỏi file current', () => {
      facade.openDetail(row({ approvalStatus: 'DRAFT' }));
      expect(service.file.calls.mostRecent().args).toEqual([7, 'unsigned']);
      expect(facade.viewer()?.mode).toBe('detail');

      service.detail.and.returnValue(of(row({ approvalStatus: 'APPROVED' })));
      facade.openDetail(row({ approvalStatus: 'DRAFT' })); // server state wins over a stale list row
      expect(service.file.calls.mostRecent().args).toEqual([7, 'current']);
    });

    it('Xóa: xác nhận → delete → tải lại danh sách', () => {
      service.search.calls.reset();

      facade.deleteDraft(row());

      expect(confirmDescription).toContain('qualityReport.confirm.action.delete');
      expect(confirmDescription).toContain('qualityReport.confirm.batch');
      expect(service.delete).toHaveBeenCalledWith(7);
      expect(service.search).toHaveBeenCalledTimes(1);
    });

    it('bấm Quay lại ở câu xác nhận thì không xóa', () => {
      acceptConfirm = false;

      facade.deleteDraft(row());

      expect(service.delete).not.toHaveBeenCalled();
    });

    it('dòng không có quyền xóa thì không làm gì', () => {
      facade.deleteDraft(row({ canDelete: false }));

      expect(confirmDescription).toBe('');
      expect(service.delete).not.toHaveBeenCalled();
    });
  });
});
