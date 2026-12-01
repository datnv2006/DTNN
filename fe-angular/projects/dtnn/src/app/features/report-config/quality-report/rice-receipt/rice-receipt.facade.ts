import { HttpResponse } from '@angular/common/http';
import { computed, inject, Injectable, signal } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { SilentHttpError } from '@core/silent-error.interceptor';
import { SIM_SIGN_BASE, SimSignLauncher } from '@features/sim-sign/services/sim-sign-launcher.service';
import { TranslateService } from '@ngx-translate/core';
import { combineLatest, Observable, switchMap } from 'rxjs';
import { SignApproveDialogComponent } from './components/sign-approve-dialog/sign-approve-dialog.component';
import { NoticeDialogComponent, NoticeDialogData } from './components/notice-dialog/notice-dialog.component';
import { ReasonDialogComponent, ReasonDialogData } from './components/reason-dialog/reason-dialog.component';
import { ReportDomainOptionService } from '../../shared/services/report-domain-option.service';
import { SelectOption } from '../../shared/dto/report-shared.dto';
import { openBlobInNewTab, saveBlobResponse } from '../../shared/services/file-download.util';
import {
  CriteriaError,
  CriteriaMode,
  QualityReportRow,
  QualityReportUnit,
  ReportCriteria,
  UnitLevel,
  UnitOption,
  ViewerMode,
} from './dto/rice-receipt.dto';
import { PreviewFormat, RiceReceiptService } from './services/rice-receipt.service';
import {
  APPROVAL_STATUS_DOMAIN_CODE,
  APPROVAL_STATUS_META,
  APPROVAL_STATUS_ORDER,
  CRITERIA_ERROR_MESSAGE_KEY,
  FILE_VARIANT,
  PERIOD_TYPE_YEAR,
  PERIOD_YEAR_LABEL_KEY,
  QUALITY_REPORT_DOMAIN_TYPE,
  ReasonKind,
  RICE_RECEIPT_REPORT_CODE,
  RICE_RECEIPT_REPORT_NAME_KEY,
  UNIT_LEVEL_DOMAIN_CODE,
  UNIT_LEVEL_LABEL_KEY,
  UNIT_LEVELS,
} from './constants/rice-receipt.const';
import { RiceReceiptStore } from './store/rice-receipt.store';

/**
 * Điều phối màn Báo cáo chất lượng gạo nhập kho: nạp đơn vị, tìm kiếm, xem / xuất, lập, lưu, xem và xóa
 * bản đã lưu.
 *
 * Lỗi của các API trả JSON đã được interceptor chung báo bằng toast nên ở đây không báo lại. Riêng lỗi kiểm tra khi
 * Xem / Xuất / Lập (API tắt toast, hoặc API trả file có thông báo nằm trong Blob) hiện bằng popup "Thông báo" của màn —
 * xem `readErrorMessage()` và `notify()` ở cuối file.
 */
@Injectable()
export class RiceReceiptFacade extends FacadeRegistry {
  private readonly service = inject(RiceReceiptService);
  private readonly store = inject(RiceReceiptStore);
  private readonly optionService = inject(ReportDomainOptionService);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly toastService = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly dialog = inject(CommonDialogService);
  private readonly simSign = inject(SimSignLauncher);
  private readonly batchOptionsState = signal<SelectOption<string>[]>([]);
  private readonly batchLabels = signal<Record<string, string>>({});

  /** Điều kiện của lần Tìm kiếm gần nhất — đổi trang và tải lại danh sách dùng lại đúng điều kiện này. */
  private searchedCriteria: ReportCriteria | null = null;

  readonly units = this.store.getUnits;
  readonly userUnit = this.store.getUserUnit;
  readonly noUnit = this.store.getNoUnit;
  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly source = this.store.getSource;
  readonly busy = this.store.getBusy;
  readonly viewer = this.store.getViewer;
  readonly searchEnabled = this.store.getSearchEnabled;
  readonly reportEnabled = this.store.getReportEnabled;
  readonly createEnabled = this.store.getCreateEnabled;
  /** Lựa chọn mã/tên đợt còn hiệu lực từ danh mục dùng chung DOTNHAP. */
  readonly batchOptions = computed(() => this.batchOptionsState());

  /** Các lựa chọn của ô Trạng thái, theo thứ tự cố định của màn. */
  readonly statusOptions = computed<SelectOption<string>[]>(() =>
    APPROVAL_STATUS_ORDER.map((status) => ({ value: status, label: this.statusLabel(status) })),
  );
  /** Ô Kỳ báo cáo: chỉ có một giá trị Năm. */
  readonly periodOptions = computed<SelectOption<string>[]>(() => [
    { value: PERIOD_TYPE_YEAR, label: this.periodLabel() },
  ]);

  /**
   * Nạp đơn vị của người dùng và các đơn vị con cho ô Đơn vị, rồi tự tải toàn bộ danh sách một lần.
   *
   * Backend xác định đơn vị theo đơn vị đã chọn cho tài khoản ở màn Quản lý người dùng. Chỉ kết luận
   * "chưa gán đơn vị" (E-16) sau khi lời gọi trả về: backend báo lỗi hoặc trả danh sách rỗng.
   */
  init(): void {
    this.loadLabels();
    this.service.units().subscribe({
      next: (units) => {
        const options = this.toUnitOptions(units ?? []);
        this.store.setUnits(options);
        if (options.length) {
          this.loadAll();
        }
      },
      error: () => this.store.setUnits([]),
    });
  }

  /** Rời màn: thu hồi blob URL đang giữ và xóa trạng thái. */
  destroy(): void {
    this.revokeViewerUrl();
    this.store.reset();
    this.batchOptionsState.set([]);
    this.batchLabels.set({});
  }

  /** Giá trị mặc định của bộ lọc và của popup Lập báo cáo: năm hiện tại − 1, Đợt nhập Tất cả. */
  defaultCriteria(): ReportCriteria {
    return this.store.defaultCriteria();
  }

  /** Người dùng check / bỏ check một trong hai checkbox nguồn số liệu. */
  toggleSource(kind: 'SYSTEM' | 'SIGNED', checked: boolean): void {
    this.store.toggleSource(kind, checked);
  }

  /** Các cấp của ô Cấp đơn vị: từ cấp của Đơn vị đang chọn trở xuống đến Kho (FR-004a, FR-004b). */
  levelsFrom(level: UnitLevel | null | undefined): UnitLevel[] {
    const index = level ? UNIT_LEVELS.indexOf(level) : -1;
    return index < 0 ? [] : UNIT_LEVELS.slice(index);
  }

  /** Nhãn của một trạng thái: theo Danh mục dùng chung, chưa có thì theo từ điển; trạng thái lạ hiện nguyên mã. */
  statusLabel(status: string): string {
    const key = APPROVAL_STATUS_META[status]?.labelKey;
    return this.store.getStatusLabels()[status] ?? (key ? this.translate.instant(key) : status);
  }

  /** Tên hiện hành của mã đợt, kể cả mã đã ngừng hiệu lực; thiếu danh mục thì hiển thị mã. */
  batchLabel(code: string | null | undefined): string {
    if (!code) {
      return '';
    }
    return this.batchLabels()[code] ?? code;
  }

  /** Nhãn của một cấp đơn vị: theo Danh mục dùng chung, chưa có thì theo từ điển. */
  levelLabel(level: UnitLevel): string {
    return this.store.getLevelLabels()[level] ?? this.translate.instant(UNIT_LEVEL_LABEL_KEY[level]);
  }

  /** Nhãn của kỳ Năm: theo Danh mục dùng chung, chưa có thì theo từ điển. */
  periodLabel(): string {
    return this.store.getPeriodLabel() || this.translate.instant(PERIOD_YEAR_LABEL_KEY);
  }

  /** Nút Làm mới: bỏ check cả hai checkbox; form do component đưa về mặc định. */
  clearSource(): void {
    this.store.clearSource();
  }

  // ---------------------------------------------------------------- danh sách báo cáo đã lập

  /**
   * Tải toàn bộ báo cáo trong phạm vi đơn vị của người dùng, KHÔNG lọc theo năm, Đợt nhập, trạng thái —
   * dùng khi vừa vào màn và khi bấm Làm mới. Giá trị đang hiện ở bộ lọc chỉ được áp dụng khi bấm Tìm kiếm.
   */
  loadAll(): void {
    this.searchedCriteria = { ...this.store.defaultCriteria(), year: null };
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  /** Nút Tìm kiếm: bắt buộc có Thời gian (E-01); Đợt nhập để Tất cả thì không lọc theo đợt. */
  search(criteria: ReportCriteria): void {
    if (!this.isValid(criteria, 'search')) {
      return;
    }
    this.searchedCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  /**
   * `CDTNNPaginatorState.currentPage` đếm từ 1, store giữ trang đếm từ 0 (`fetchList()` cộng 1 khi gửi backend).
   * Đổi số bản ghi/trang thì paginator emit `currentPage: 1` nghĩa là về trang đầu.
   */
  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(Math.max(0, (event.currentPage ?? 1) - 1));
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  // ---------------------------------------------------------------- xem / xuất khi chưa lưu

  /** Nút Xem báo cáo: dựng PDF theo điều kiện đang nhập và checkbox đang chọn, không lưu gì. */
  viewReport(criteria: ReportCriteria): void {
    if (!this.isValid(criteria, 'report')) {
      return;
    }
    this.runFile(this.preview(criteria, 'PDF', false), (response) => this.openViewer('preview', response, { criteria }));
  }

  /** Nút Xuất excel của màn hình chính. */
  exportExcel(criteria: ReportCriteria): void {
    if (!this.isValid(criteria, 'report')) {
      return;
    }
    this.runFile(this.preview(criteria, 'XLSX', false), (response) => this.saveFile(response, 'xlsx'));
  }

  // ---------------------------------------------------------------- lập báo cáo

  /** Nút + Lập báo cáo khi Đơn vị đang chọn là Kho: Kho không lập báo cáo riêng nên chỉ hiện popup Thông báo (FR-006a). */
  notifyBuildingCannotCreate(): void {
    this.notify('qualityReport.validation.buildingCannotCreate');
  }

  /**
   * Nút Lập báo cáo trong popup: kiểm tra ở trình duyệt → `check-create` (trùng, cấp dưới đã duyệt) →
   * dựng biểu mẫu → mở màn hình lập. Bước nào lỗi thì dừng ở đó, không mở biểu mẫu.
   *
   * @param onOpened gọi khi màn hình lập đã mở — component dùng để đóng popup.
   */
  startCreate(criteria: ReportCriteria, onOpened?: () => void): void {
    if (!this.isValid(criteria, 'report')) {
      return;
    }
    let reportCode: string | null = null;
    const request$ = this.service.checkCreate(RICE_RECEIPT_REPORT_CODE, criteria).pipe(
      switchMap((check) => {
        reportCode = check?.expectedCode ?? null;
        return this.preview(criteria, 'PDF', true);
      }),
    );
    this.runFile(request$, (response) => {
      this.openViewer('create', response, { criteria, reportCode });
      onOpened?.();
    });
  }

  /**
   * Nút Xuất excel trong popup Lập báo cáo (mục 3.4 của tài liệu BA): tải biểu mẫu theo điều kiện của popup,
   * cùng nguồn số liệu như khi lập; không kiểm tra trùng và không lưu gì.
   */
  exportCreateExcel(criteria: ReportCriteria): void {
    if (!this.isValid(criteria, 'report')) {
      return;
    }
    this.runFile(this.preview(criteria, 'XLSX', true), (response) => this.saveFile(response, 'xlsx'));
  }

  /** Nút Lưu ở màn hình lập: hỏi xác nhận → lưu Dự thảo → đóng màn hình lập → tải lại danh sách. */
  save(): void {
    const criteria = this.store.getViewer()?.criteria;
    const unit = this.store.getUserUnit();
    if (!criteria || !unit) {
      return;
    }
    this.confirm('qualityReport.confirm.action.save', criteria.year, criteria.batch, unit.name, () => {
      this.store.setBusy(true);
      this.service.create(RICE_RECEIPT_REPORT_CODE, criteria).subscribe({
        next: () => {
          this.store.setBusy(false);
          this.closeViewer();
          this.toastService.success(this.translate.instant('qualityReport.message.saveSuccess'));
          this.fetchList();
        },
        error: () => this.store.setBusy(false),
      });
    });
  }

  // ---------------------------------------------------------------- bản đã lưu

  saveAndSubmit(): void {
    const viewer = this.viewer();
    if (!viewer?.criteria || viewer.mode !== 'create' || this.busy()) {
      return;
    }
    const criteria = viewer.criteria;
    this.confirm('qualityReport.confirm.action.saveSubmit', criteria.year, criteria.batch,
      this.userUnit()?.name ?? '', () => this.withSubmitSigning((pin) => {
        this.store.setBusy(true);
        this.service.create(RICE_RECEIPT_REPORT_CODE, criteria).subscribe({
          next: (draft) => {
            this.store.setBusy(false);
            // Persist the ID before submitting: a failed signature must never trigger another create.
            this.store.setViewer({ ...viewer, mode: 'detail', row: draft });
            this.runWorkflow(this.service.submit(draft.reportInstanceId, pin), true);
          },
          error: () => this.store.setBusy(false),
        });
      }),
    );
  }

  /**
   * Bước PIN của Gửi duyệt. Ký số SIM bật ⇒ KHÔNG hỏi PIN (thu ở màn "Ký số SIM" sau khi gửi); tắt ⇒ hộp PIN như cũ;
   * không lấy được cấu hình ⇒ dừng (launcher đã báo lỗi), không rơi về luồng cũ.
   */
  private withSubmitSigning(action: (pin?: string) => void): void {
    this.simSign.isEnabled().subscribe((enabled) => {
      if (enabled === true) {
        action(undefined);
      } else if (enabled === false) {
        this.withSigningConfirmation(action);
      }
    });
  }

  private withSigningConfirmation(action: (pin: string) => void): void {
    this.dialog.openDialog(SignApproveDialogComponent, {}, { width: '32rem' })
      .subscribe((result: unknown) => {
        if (result && typeof result === 'object' && 'pin' in result
          && typeof result.pin === 'string' && result.pin.trim()) {
          action(result.pin.trim());
        }
      });
  }

  submitReport(row: QualityReportRow): void {
    if (!row.canSubmit || this.busy()) {
      return;
    }
    this.confirm('qualityReport.confirm.action.submit', row.year, row.batch, row.orgName ?? '', () =>
      this.withSubmitSigning((pin) => this.runWorkflow(this.service.submit(row.reportInstanceId, pin), true)),
    );
  }

  approveReport(row: QualityReportRow): void {
    if (!row.canApprove || this.busy()) {
      return;
    }
    // Ký số SIM bật ⇒ màn "Ký số SIM" thay hộp xác nhận + nhập PIN; BE lưu bản ký rồi màn chỉ nạp lại báo cáo.
    this.simSign
      .sign({ baseUrl: SIM_SIGN_BASE.qualityReport, id: row.reportInstanceId })
      .subscribe((outcome) => {
        if (outcome === 'disabled') {
          this.confirm('qualityReport.confirm.action.approve', row.year, row.batch, row.orgName ?? '', () =>
            this.withSigningConfirmation((pin) => this.runWorkflow(this.service.approve(row.reportInstanceId, pin))),
          );
        } else if (outcome === 'signed') {
          this.runWorkflow(this.service.detail(row.reportInstanceId));
        }
      });
  }

  /**
   * Nút Từ chối (bản Chờ duyệt, đúng bước của người dùng): popup Lý do từ chối → câu xác nhận → gọi API → đóng
   * màn hình chi tiết, tải lại danh sách (BA chung, nút Từ chối).
   */
  rejectReport(row: QualityReportRow): void {
    if (!row.canReject || this.busy()) {
      return;
    }
    this.withReason('reject', (reason) =>
      this.confirm('qualityReport.confirm.action.reject', row.year, row.batch, row.orgName ?? '', () =>
        this.runStatusChange(this.service.reject(row.reportInstanceId, reason), 'qualityReport.message.rejectSuccess'),
      ),
    );
  }

  /**
   * Nút Hủy (bản Đã duyệt, chỉ người trong luồng phê duyệt của đơn vị cấp trên trực tiếp — backend bật `canCancel`):
   * popup Lý do hủy → câu xác nhận → gọi API → đóng màn hình chi tiết, tải lại danh sách (BA chung, nút Hủy).
   */
  cancelReport(row: QualityReportRow): void {
    if (!row.canCancel || this.busy()) {
      return;
    }
    this.withReason('cancel', (reason) =>
      this.confirm('qualityReport.confirm.action.cancel', row.year, row.batch, row.orgName ?? '', () =>
        this.runStatusChange(this.service.cancel(row.reportInstanceId, reason), 'qualityReport.message.cancelSuccess'),
      ),
    );
  }

  /** Mở popup lý do; chỉ chạy tiếp khi người dùng bấm Đồng ý với lý do không rỗng. */
  private withReason(kind: ReasonKind, action: (reason: string) => void): void {
    const data: ReasonDialogData = { kind };
    this.dialog.openDialog(ReasonDialogComponent, data, { width: '36rem' }).subscribe((result: unknown) => {
      const reason = result && typeof result === 'object' && 'reason' in result && typeof result.reason === 'string'
        ? result.reason.trim()
        : '';
      if (reason) {
        action(reason);
      }
    });
  }

  /**
   * Chạy Từ chối / Hủy: thành công thì đóng màn hình chi tiết, báo thành công và tải lại danh sách. Lỗi (vd E-12
   * trạng thái đã đổi — interceptor chung đã báo) thì tải lại danh sách và chi tiết đang xem để hiện trạng thái mới.
   */
  private runStatusChange(request$: Observable<QualityReportRow>, successKey: string): void {
    if (this.busy()) {
      return;
    }
    this.store.setBusy(true);
    request$.subscribe({
      next: () => {
        this.store.setBusy(false);
        this.closeViewer();
        this.toastService.success(this.translate.instant(successKey));
        this.fetchList();
      },
      error: () => {
        this.store.setBusy(false);
        this.fetchList();
        const current = this.viewer()?.row;
        if (current) {
          this.openDetail(current);
        }
      },
    });
  }

  /** `afterSubmit`: kết quả của Gửi duyệt ⇒ BE báo `simSignRequired` thì mở màn Ký số SIM ngay. */
  private runWorkflow(request$: Observable<QualityReportRow>, afterSubmit = false): void {
    if (this.busy()) {
      return;
    }
    this.store.setBusy(true);
    request$.subscribe({
      next: (updated) => {
        this.store.setBusy(false);
        this.fetchList();
        // Reload the signed file and updated permissions when the report is being viewed.
        if (this.viewer()?.row?.reportInstanceId === updated.reportInstanceId) {
          this.openDetail(updated);
        }
        if (afterSubmit) {
          this.simSign
            .signAfterSubmit({ baseUrl: SIM_SIGN_BASE.qualityReport, id: updated.reportInstanceId }, updated)
            .subscribe((outcome) => {
              if (outcome === 'signed') {
                this.runWorkflow(this.service.detail(updated.reportInstanceId));
              }
            });
        }
      },
      error: () => {
        this.store.setBusy(false);
        this.fetchList();
        const current = this.viewer()?.row;
        if (current) {
          this.openDetail(current);
        }
      },
    });
  }

  /** Bấm Mã báo cáo hoặc Xem chi tiết: mở PDF của bản đã lưu. */
  openDetail(row: QualityReportRow): void {
    // Giữ dòng mới nhất từ API chi tiết (cờ quyền, trạng thái) để khung xem dùng đúng dữ liệu hiện hành.
    let latest = row;
    this.runFile(this.service.detail(row.reportInstanceId).pipe(
      switchMap((detail) => {
        latest = detail;
        return this.service.file(detail.reportInstanceId,
          detail.approvalStatus === 'DRAFT' ? FILE_VARIANT.UNSIGNED : FILE_VARIANT.CURRENT);
      }),
    ), (response) => this.openViewer('detail', response, { row: latest }));
  }

  /** Thao tác Xóa của dòng Dự thảo do chính người dùng lập: hỏi xác nhận → xóa → tải lại danh sách. */
  deleteDraft(row: QualityReportRow): void {
    if (!row.canDelete) {
      return;
    }
    this.confirm('qualityReport.confirm.action.delete', row.year, row.batch, row.orgName ?? '', () => {
      this.store.setBusy(true);
      this.service.delete(row.reportInstanceId).subscribe({
        next: () => {
          this.store.setBusy(false);
          this.toastService.success(this.translate.instant('qualityReport.message.deleteSuccess'));
          this.fetchList();
        },
        error: () => this.store.setBusy(false),
      });
    });
  }

  // ---------------------------------------------------------------- khung xem biểu mẫu

  /** Nút Xuất PDF: lưu chính file đang hiển thị, không gọi lại backend. */
  downloadViewerPdf(): void {
    const viewer = this.store.getViewer();
    if (!viewer) {
      return;
    }
    const link = document.createElement('a');
    link.href = viewer.url;
    link.download = viewer.fileName;
    link.click();
  }

  /** Nút Xuất Excel trong khung xem: theo đúng thứ đang xem (điều kiện đang nhập, hoặc bản đã lưu). */
  exportViewerExcel(): void {
    const viewer = this.store.getViewer();
    if (!viewer) {
      return;
    }
    const request$ = viewer.row
      ? this.service.export(viewer.row.reportInstanceId)
      : viewer.criteria
        ? this.preview(viewer.criteria, 'XLSX', viewer.mode === 'create')
        : null;
    if (request$) {
      this.runFile(request$, (response) => this.saveFile(response, 'xlsx'));
    }
  }

  /** Đóng khung xem và thu hồi blob URL để không giữ file trong bộ nhớ. */
  closeViewer(): void {
    this.revokeViewerUrl();
    this.store.setViewer(null);
  }

  // ---------------------------------------------------------------- nội bộ

  /**
   * Nạp nhãn Trạng thái, Cấp đơn vị, Kỳ báo cáo từ Danh mục dùng chung (theo tài liệu BA). Danh mục dùng
   * mã số còn màn dùng mã chữ của backend nên phải qua bảng ánh xạ cố định. `domainOptions` tự trả danh sách
   * dự phòng khi danh mục rỗng hoặc lỗi; mã nào danh mục không có thì hàm đọc nhãn rơi về từ điển.
   */
  private loadLabels(): void {
    const statusFallback = APPROVAL_STATUS_ORDER.map((status) => ({
      value: APPROVAL_STATUS_DOMAIN_CODE[status],
      label: this.translate.instant(APPROVAL_STATUS_META[status].labelKey),
    }));
    this.optionService
      .domainOptions(QUALITY_REPORT_DOMAIN_TYPE.STATUS, statusFallback)
      .subscribe((options) => this.store.setStatusLabels(this.labelsByKey(APPROVAL_STATUS_DOMAIN_CODE, options)));

    const levelFallback = UNIT_LEVELS.map((level) => ({
      value: UNIT_LEVEL_DOMAIN_CODE[level],
      label: this.translate.instant(UNIT_LEVEL_LABEL_KEY[level]),
    }));
    this.optionService
      .domainOptions(QUALITY_REPORT_DOMAIN_TYPE.LEVEL, levelFallback)
      .subscribe((options) => this.store.setLevelLabels(this.labelsByKey(UNIT_LEVEL_DOMAIN_CODE, options)));

    const periodFallback = [{ value: PERIOD_TYPE_YEAR, label: this.translate.instant(PERIOD_YEAR_LABEL_KEY) }];
    this.optionService
      .domainOptions(QUALITY_REPORT_DOMAIN_TYPE.PERIOD, periodFallback)
      .subscribe((options) =>
        this.store.setPeriodLabel(options.find((option) => option.value === PERIOD_TYPE_YEAR)?.label ?? ''),
      );

    const batchType = QUALITY_REPORT_DOMAIN_TYPE.BATCH;
    this.optionService.refreshDomainOptions(batchType);
    combineLatest([
      this.optionService.domainOptions(batchType, [], true),
      this.optionService.domainOptionsByStatus(batchType, 0, true),
    ]).subscribe(([activeOptions, inactiveOptions]) => {
      this.batchOptionsState.set(activeOptions);
      this.batchLabels.set(
        Object.fromEntries(
          [...inactiveOptions, ...activeOptions].map((option) => [option.value, option.label]),
        ),
      );
    });
  }

  /** Đổi danh mục (mã của danh mục → nhãn) sang bảng nhãn theo mã của màn; mã không có trong danh mục thì bỏ. */
  private labelsByKey(codeByKey: Record<string, string>, options: SelectOption<string>[]): Record<string, string> {
    const labelByCode = new Map(options.map((option) => [option.value, option.label]));
    const labels: Record<string, string> = {};
    for (const [key, code] of Object.entries(codeByKey)) {
      const label = labelByCode.get(code);
      if (label) {
        labels[key] = label;
      }
    }
    return labels;
  }

  /**
   * Danh sách đơn vị của backend → lựa chọn của ô Đơn vị: nhãn `Tên [MÃ]`, `depth` là số cấp tính từ đơn
   * vị của người dùng (phần tử đầu) để thụt lề. Backend đã sắp từ trên xuống nên cha luôn đứng trước con.
   */
  private toUnitOptions(units: QualityReportUnit[]): UnitOption[] {
    const depthById = new Map<number, number>();
    return units.map((unit) => {
      const parentDepth = unit.parentId == null ? undefined : depthById.get(unit.parentId);
      const depth = parentDepth === undefined ? 0 : parentDepth + 1;
      depthById.set(unit.id, depth);
      return {
        value: unit.id,
        label: `${unit.name} [${unit.code}]`,
        code: unit.code,
        name: unit.name,
        level: unit.level,
        depth,
      };
    });
  }

  /** Kiểm tra E-01, E-02 tại trình duyệt; sai thì hiện lỗi đầu tiên và trả `false`. */
  private isValid(criteria: ReportCriteria, mode: CriteriaMode): boolean {
    const error = this.validateCriteria(criteria, mode);
    if (!error) {
      return true;
    }
    this.notify(CRITERIA_ERROR_MESSAGE_KEY[error]);
    return false;
  }

  /**
   * Trả lỗi ĐẦU TIÊN theo thứ tự E-01 → E-02, hoặc `null` nếu hợp lệ. Thời gian bắt buộc ở mọi thao tác;
   * Đợt nhập phải là mã đang có trong danh mục khi Xem / Xuất / Lập. Backend kiểm tra lại danh mục hiệu lực.
   */
  private validateCriteria(criteria: ReportCriteria, mode: CriteriaMode): CriteriaError | null {
    if (!criteria.year) {
      return 'E01';
    }
    if (mode === 'report' && !this.batchOptions().some((batch) => batch.value === criteria.batch)) {
      return 'E02';
    }
    return null;
  }

  private preview(criteria: ReportCriteria, format: PreviewFormat, forCreate: boolean): Observable<HttpResponse<Blob>> {
    return this.service.preview({
      reportConfigCode: RICE_RECEIPT_REPORT_CODE,
      criteria,
      source: forCreate ? null : this.store.getSource(),
      format,
      forCreate,
    });
  }

  /**
   * Chạy một lời gọi trả file: khóa nút trong lúc chờ; lỗi thì đọc thông báo trong Blob, không đọc được
   * thì hiện câu chung (E-13).
   */
  private runFile(request$: Observable<HttpResponse<Blob>>, onSuccess: (response: HttpResponse<Blob>) => void): void {
    this.store.setBusy(true);
    request$.subscribe({
      next: (response) => {
        this.store.setBusy(false);
        onSuccess(response);
      },
      error: (err: unknown) => {
        this.store.setBusy(false);
        // Lỗi đã được interceptor chung báo bằng toast (JSON, không tắt toast) thì không báo lại.
        const body = err instanceof SilentHttpError ? err.response.error : (err as { error?: unknown } | null)?.error;
        if (!(err instanceof SilentHttpError) && !(body instanceof Blob)) {
          return;
        }
        void this.readErrorMessage(body).then((message) => this.notify(message ?? 'qualityReport.message.failed'));
      },
    });
  }

  private openViewer(
    mode: ViewerMode,
    response: HttpResponse<Blob>,
    context: { criteria?: ReportCriteria; row?: QualityReportRow; reportCode?: string | null },
  ): void {
    const url = openBlobInNewTab(response);
    if (!url) {
      this.notify('qualityReport.message.failed');
      return;
    }
    this.revokeViewerUrl();
    this.store.setViewer({ mode, url, fileName: `${this.baseFileName(context.row)}.pdf`, ...context });
  }

  private saveFile(response: HttpResponse<Blob>, extension: string): void {
    saveBlobResponse(response, `${this.baseFileName(this.store.getViewer()?.row)}.${extension}`);
  }

  /** Tên file dự phòng khi backend không gửi tên: mã báo cáo của bản đã lưu, hoặc mã mẫu. */
  private baseFileName(row?: QualityReportRow): string {
    return row?.reportCode ? row.reportCode.replace(/\//g, '-') : RICE_RECEIPT_REPORT_CODE;
  }

  private revokeViewerUrl(): void {
    const url = this.store.getViewer()?.url;
    if (url) {
      URL.revokeObjectURL(url);
    }
  }

  /**
   * Đọc thông báo nghiệp vụ trong thân lỗi: API trả FILE để JSON trong Blob (interceptor chung không đọc được), API
   * JSON tắt toast thì là object. Backend ghi thông báo ở `detail` (bản cũ ở `message`). Không đọc được thì trả `null`.
   *
   * Phân hệ chứng từ có hàm tương tự (`document-dynamic/utils/blob-error.util.ts`) nhưng chỉ đọc `message`.
   */
  private async readErrorMessage(body: unknown): Promise<string | null> {
    try {
      const parsed = (body instanceof Blob ? JSON.parse(await body.text()) : body) as
        | { detail?: unknown; message?: unknown }
        | null
        | undefined;
      const text = typeof parsed?.detail === 'string' && parsed.detail ? parsed.detail : parsed?.message;
      return typeof text === 'string' && text ? text : null;
    } catch {
      return null;
    }
  }

  /**
   * Popup "Thông báo" của màn (bố cục theo demo, ghép từ component chung) cho lỗi kiểm tra khi Xem / Xuất / Lập:
   * thiếu Thời gian, Đợt nhập, chưa có dữ liệu đã ký, trùng báo cáo.
   *
   * @param message khóa từ điển hoặc nguyên văn thông báo của backend.
   */
  private notify(message: string): void {
    const data: NoticeDialogData = { message };
    this.dialog.openDialog(NoticeDialogComponent, data, { width: '26rem' }).subscribe();
  }

  /**
   * Hộp xác nhận dùng chung của app, với câu ghép theo mẫu của tài liệu BA: "Xác nhận <hành động> biểu mẫu
   * <tên mẫu> Năm <yyyy> đợt nhập <tên danh mục> của <đơn vị lập>?". Bản cũ chưa có mã đợt thì bỏ đoạn này.
   */
  private confirm(
    actionKey: string,
    year: number | null,
    batch: string | null,
    unitName: string,
    onConfirm: () => void,
  ): void {
    const batchText = batch
      ? this.translate.instant('qualityReport.confirm.batch', { batch: this.batchLabel(batch) })
      : '';
    const description = this.translate.instant('qualityReport.confirm.template', {
      action: this.translate.instant(actionKey),
      reportName: this.translate.instant(RICE_RECEIPT_REPORT_NAME_KEY),
      year: year ?? '',
      batch: batchText,
      unit: unitName,
    });
    this.feedback.confirm({ titleKey: 'qualityReport.confirm.title', descriptionKey: description, onConfirm });
  }

  private fetchList(): void {
    const criteria = this.searchedCriteria;
    if (!criteria) {
      return;
    }
    this.store.setLoading(true);
    this.service
      .search(RICE_RECEIPT_REPORT_CODE, criteria, {
        page: this.store.getCurrentPage() + 1,
        pageSize: this.store.getPageSize(),
      })
      .subscribe({
        next: (res) => {
          this.store.setList(res.content ?? [], res.totalElements ?? 0);
          this.store.setLoading(false);
        },
        error: () => this.store.setLoading(false),
      });
  }
}
