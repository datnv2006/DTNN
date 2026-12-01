import { CommonModule } from '@angular/common';
import {
  AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  effect,
  inject,
  OnInit,
  TemplateRef,
  ViewChild,
  signal,
  untracked,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDialogComponent,
  CmmHeadingDirective,
  CmmTextDirective,
  ColumnDefinition,
  CommonDialogService,
  StatusBadgeDirective,
  StatusType,
  ToastService,
} from '@cdtnn-core/ui';
import { HasPermissionDirective } from '@core/directives/has-permission.directive';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { fromApiDate } from '@utils/format-date';
import { sameParamValue } from '../../utils/param-value-text';
import {
  isDateElementType,
  isSearchUsage,
  PARAM_ELEMENT_TYPE,
} from '../../../report-management/constants/report-management.const';
import { ReportParameter } from '../../../report-management/dto/report-parameter.dto';
import { ExportFormat, REPORT_PAGE_SIZE_OPTIONS } from '../../../shared/constants/report-shared.const';
import { DynamicParamFieldComponent } from '../../components/dynamic-param-field/dynamic-param-field.component';
import {
  ReportCreateDialogComponent,
  ReportCreateDialogData,
} from '../../components/report-create-dialog/report-create-dialog.component';
import { RowActionsComponent, RowActionMenuItem } from '@components/row-actions/row-actions.component';
import {
  EXPORT_BUTTONS,
  REPORT_VIEWER_ALL_DEFAULT_PARAM_KEYS,
  REPORT_INSTANCE_ACTION,
  REPORT_INSTANCE_STATUS_META,
} from '../../constants/report-viewer.const';
import { detailRowActions, instanceRowActions } from '../../utils/report-instance-row-actions';
import { NoticeDialogComponent, NoticeDialogData } from '../../components/notice-dialog/notice-dialog.component';
import { ReportForm, ReportInstance } from '../../dto/report-viewer.dto';
import { DraftInstance, ReportInstanceActionsFacade } from '../../report-instance-actions.facade';
import {
  createRequestParams,
  isCreateParam,
  isOrgParam,
  optionLabel,
} from '../../utils/report-create-params';
import { formatReportParamDate } from '../../utils/report-param-date';
import { ReportViewerFacade } from '../../report-viewer.facade';
import { CurrentUser } from '@core/services/current-user.service';
import { canCreateForUnits, checkedSource, levelOnExport, parameterRules, parameterDefault, reportViewPolicy, validateParameterRules } from '../../utils/report-parameter-rules';

@Component({
  selector: 'cdtnn-report-viewer',
  standalone: true,
  imports: [
    CmmDialogComponent,
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmButtonComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    HasPermissionDirective,
    DynamicParamFieldComponent,
    RowActionsComponent,
  ],
  templateUrl: './report-viewer.component.html',
  styleUrl: './report-viewer.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReportViewerComponent implements OnInit, AfterViewInit {
  readonly facade = inject(ReportViewerFacade);
  private readonly actions = inject(ReportInstanceActionsFacade);
  private readonly dialogService = inject(CommonDialogService);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);
  private readonly sanitizer = inject(DomSanitizer);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);

  readonly exportButtons = EXPORT_BUTTONS;
  readonly pageSizeOptions = REPORT_PAGE_SIZE_OPTIONS;
  readonly statusMeta = REPORT_INSTANCE_STATUS_META;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;
  @ViewChild('codeColTemplate', { static: true }) codeColTemplate!: TemplateRef<unknown>;
  columns: ColumnDefinition[][] = [];

  /** Form tham số dựng lại mỗi lần đổi báo cáo. */
  readonly paramForm = signal<FormGroup>(this.fb.group({}));
  readonly detailDialogVisible = signal(false);
  readonly detailPreviewMode = signal(false);
  readonly detailRow = signal<ReportInstance | null>(null);
  /** `create` = xem trước bản sắp lập (chưa lưu) · `detail` = bản đã lập. */
  readonly dialogMode = signal<'create' | 'detail'>('detail');
  readonly draft = signal<DraftInstance | null>(null);
  /** Tham số sắp theo (dòng, cột) để render đúng lưới người dùng đã cấu hình. */
  readonly orderedParams = signal<ReportParameter[]>([]);
  /** Tham số của bộ lọc Tìm kiếm (`PARAM_USAGE` ≠ `CREATE`) — tham số chỉ dùng khi Lập báo cáo nằm ở popup. */
  readonly searchParams = signal<ReportParameter[]>([]);
  /** Tham số bộ lọc vẽ trong lưới (mọi kiểu trừ checkbox). Chỉ tách để bố trí, không đổi dữ liệu form. */
  readonly fieldParams = computed(() => this.searchParams().filter((param) => param.elementType !== PARAM_ELEMENT_TYPE.CHECKBOX));
  /** Tham số checkbox của bộ lọc, gom một hàng dưới lưới. */
  readonly checkboxParams = computed(() => this.searchParams().filter((param) => param.elementType === PARAM_ELEMENT_TYPE.CHECKBOX));

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
    // Định nghĩa form về -> dựng lại FormGroup + đăng ký nạp lại option khi tham số cha đổi.
    // CHỈ theo dõi `form()`: user nạp muộn mà thay cả FormGroup khi các ô đang sống thì ô lịch
    // (cmm-datepicker gọi onChange trong writeValue) đập vào control cũ ⇒ lỗi "no FormControl instance".
    effect(() => {
      const form = this.facade.form();
      untracked(() => this.rebuildForm(form));
    });
    // User nạp xong SAU form ⇒ điền mặc định theo user (đơn vị, cấp…) vào ô người dùng chưa đụng tới.
    effect(() => {
      this.facade.currentUserService.user();
      untracked(() => this.applyUserDefaults());
    });
  }

  ngOnInit(): void {
    this.initColumns();
    this.facade.init();

    /**
     * Mã báo cáo lấy từ đường dẫn `/report/viewer/:code` — lá menu, bookmark và F5 đều đi lối này.
     *
     * ⚠️ Phải THEO DÕI `paramMap`, không đọc `snapshot` một lần: chuyển từ lá báo cáo này sang lá
     * khác là đổi param trên CÙNG route config, Angular dùng lại component chứ không dựng mới —
     * đọc snapshot thì bấm lá thứ hai không đổi báo cáo mà chẳng báo lỗi gì.
     */
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      const code = params.get('code');
      if (code) {
        this.facade.selectReport(code);
      }
    });

    /**
     * Link thông báo `/report/viewer/:code?instanceId=` — cũng PHẢI theo dõi (không đọc snapshot): bấm
     * thông báo thứ hai khi đang ở viewer chỉ đổi query, component không dựng lại. Khai báo SAU `paramMap`
     * để `selectReport` chạy trước khi mở bản.
     */
    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((query) => {
      const id = Number(query.get('instanceId'));
      if (query.has('instanceId')) {
        this.openInstanceFromLink(id);
      }
    });
  }

  /**
   * Mở đúng bản theo id (id là khoá thật; `:code` chỉ để nạp đúng danh sách). Xoá query ngay để đóng
   * popup rồi F5 không bật lại. Không có / không xem được ⇒ toast, giữ nguyên màn danh sách.
   */
  private openInstanceFromLink(id: number): void {
    this.clearInstanceIdQuery();
    if (!Number.isSafeInteger(id) || id <= 0) {
      this.toastService.warn(this.translate.instant('reportViewer.message.instanceNotFound'));
      return;
    }
    this.facade.loadInstance(id, (row) => this.showInstance(row));
  }

  private clearInstanceIdQuery(): void {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { instanceId: null },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }

  ngAfterViewInit(): void {
    if (!this.columns[0]?.[8]?.customTemplate && this.actionColTemplate) {
      this.initColumns();
    }
  }

  private initColumns(): void {
    this.columns = [
      [
        {
          header: 'reportViewer.instance.column.code',
          field: 'reportCode',
          width: '190px',
          customTemplate: this.codeColTemplate,
          index: 1,
        },
        { header: 'reportViewer.instance.column.org', field: 'orgName', width: '190px', index: 2 },
        { header: 'reportViewer.instance.column.period', field: 'periodLabel', width: '140px', index: 3 },
        { header: 'reportViewer.instance.column.time', field: 'timeLabel', width: '160px', index: 4 },
        { header: 'reportViewer.instance.column.creator', field: 'createdUserName', width: '180px', index: 5 },
        { header: 'reportViewer.instance.column.createdAt', field: 'createdAt', width: '180px', index: 6 },
        { header: 'reportViewer.instance.column.position', field: 'createdUserPosition', width: '160px', index: 7 },
        {
          header: 'reportViewer.instance.column.status',
          field: 'approvalStatus',
          width: '150px',
          customTemplate: this.statusColTemplate,
          index: 8,
        },
        {
          header: 'common.action',
          field: '',
          width: '100px',
          isFrozen: true,
          alignFrozen: 'right',
          customTemplate: this.actionColTemplate,
          index: 9,
        },
      ],
    ];
    if (reportViewPolicy(this.facade.form()?.params ?? []).performerColumns) {
      // Bảng T2: thêm cột "Lý do hủy/từ chối" sau Trạng thái (giá trị FE dựng ở facade, "—" khi trống).
      const fixed = this.columns[0];
      const status = fixed.findIndex((c) => c.field === 'approvalStatus');
      fixed.splice(status + 1, 0, { header: 'reportViewer.instance.column.reason', field: 'reasonText', width: '220px', index: 0 });
      fixed.forEach((column, i) => { column.index = i + 1; });
    }
    const configured = (this.facade.form()?.params ?? [])
      .filter((p) => p.listColOrder != null && p.isOrgUnit !== 1)
      .sort((a, b) => (a.listColOrder ?? 0) - (b.listColOrder ?? 0));
    if (configured.length) {
      const fixed = this.columns[0];
      const dynamic = configured.map((p, i) => ({ header: p.listColLabel || p.name, field: p.hiddenName, width: '160px', index: i + 3 }));
      this.columns = [[...fixed.slice(0, 2), ...dynamic, ...fixed.slice(4)]];
    }
  }

  isViewOnly(): boolean { return !!reportViewPolicy(this.orderedParams()).viewOnly; }
  /**
   * Được Lập báo cáo không: báo cáo bật `reportView.createNotice` thì không được khi đơn vị của người dùng hoặc Đơn vị
   * đang chọn dưới `minimumCreateLevel` (F4, AC-075); cấp lấy theo cột WH_LEVEL của nguồn Đơn vị. Báo cáo không bật
   * ⇒ luôn được, giữ nguyên luồng cũ. Nút Lập vẫn enable (MD chung 3.4) — `handleCreate` hiện popup Thông báo.
   */
  canCreate(): boolean {
    const policy = reportViewPolicy(this.orderedParams());
    if (!policy.createNotice) { return true; }
    const orgParam = this.orderedParams().find(isOrgParam);
    return canCreateForUnits(policy, this.orgLevelOf(orgParam, this.userOrgValue()),
      this.orgLevelOf(orgParam, orgParam ? this.paramForm().get(orgParam.hiddenName)?.value : null));
  }
  canExport(): boolean {
    const policy = reportViewPolicy(this.orderedParams());
    return !!policy.viewOnly || !policy.sourceParams?.length || policy.sourceParams.some((key) => checkedSource(this.paramForm().get(key)?.value));
  }
  handleReset(): void {
    for (const param of this.orderedParams()) { this.paramForm().get(param.hiddenName)?.setValue(this.initialValue(param)); }
    this.facade.clearPreview();
  }

  /**
   * Chọn ở catalog thì điều hướng chứ không gọi thẳng facade: để URL, highlight trên sidebar và
   * báo cáo đang mở luôn nói cùng một thứ — và để người dùng bookmark/chia sẻ được.
   */
  handleSelectReport(code: string): void {
    void this.router.navigate(['/report/viewer', code]);
  }

  handleFilterCatalog(keyword: string): void {
    this.facade.filterCatalog(keyword);
  }

  handleViewOnline(): void {
    if (!(this.canExport() && this.validate('export'))) {
      return;
    }
    this.detailPreviewMode.set(false);
    this.facade.viewOnline(this.collectParams());
  }

  handleSearch(): void {
    if (!this.validate()) {
      return;
    }
    const values = this.collectParams();
    // Chỉ giá trị của ô bộ lọc — tham số chỉ dùng khi Lập báo cáo không phải điều kiện tìm.
    const periodLabel = this.searchParams()
      .map((param) => values[param.hiddenName])
      .filter((value) => value !== null && value !== undefined && typeof value !== 'object')
      .map((value) => String(value).trim())
      .filter(Boolean)
      .join(' ');
    this.facade.searchInstances(periodLabel, values);
  }

  handleExport(format: ExportFormat): void {
    if (!(this.canExport() && this.validate('export'))) {
      return;
    }
    this.facade.exportFile(format, this.collectParams());
  }

  handleExportOffline(format: ExportFormat): void {
    if (!this.validate()) {
      return;
    }
    this.facade.exportOffline(format, this.collectParams());
  }

  handleDetailExport(format: ExportFormat): void {
    const row = this.detailRow();
    if (row) {
      this.facade.exportInstance(row, format);
    }
  }

  handleDetailExportOffline(): void {
    const row = this.detailRow();
    if (row) {
      this.facade.exportOffline('pdf', row.params);
    }
  }

  handleInstancesPageChange(event: CDTNNPaginatorState): void {
    this.facade.changeInstancesPage(event);
  }

  handleRefreshInstances(): void {
    this.facade.refreshInstances();
  }

  statusBadge(status: string): StatusType {
    return this.statusMeta[status as keyof typeof this.statusMeta]?.badge ?? 'disabled';
  }

  statusLabel(status: string): string {
    const key = this.statusMeta[status as keyof typeof this.statusMeta]?.labelKey;
    return key ? this.translate.instant(key) : status;
  }

  /** Menu thao tác của một dòng báo cáo đã lập — xem `instanceRowActions`. */
  rowMenuItems(row?: ReportInstance): RowActionMenuItem[] {
    return instanceRowActions(row, reportViewPolicy(this.orderedParams()));
  }

  /** Nút trong popup chi tiết — xem `detailRowActions` của utils. */
  detailRowActions(row: ReportInstance): RowActionMenuItem[] {
    return detailRowActions(row);
  }

  handleRowAction(action: string, row: ReportInstance): void {
    switch (action) {
      case REPORT_INSTANCE_ACTION.VIEW_DETAIL:
        this.showInstance(row);
        return;
      case REPORT_INSTANCE_ACTION.SUBMIT:
        this.actions.submit(row, (updated) => this.showUpdatedInstance(updated));
        return;
      case REPORT_INSTANCE_ACTION.APPROVE:
        this.actions.approve(row, (updated) => this.showUpdatedInstance(updated));
        return;
      case REPORT_INSTANCE_ACTION.REJECT:
        this.actions.reject(row, () => this.closeDialog());
        return;
      case REPORT_INSTANCE_ACTION.CANCEL:
        this.actions.cancel(row, () => this.closeDialog());
        return;
      case REPORT_INSTANCE_ACTION.DELETE:
        this.actions.delete(row, () => this.closeDialog());
        return;
      default:
        return;
    }
  }

  /**
   * "Lập báo cáo" (prototype `#modalCreate`): popup điều kiện (Đơn vị chọn được) → ghi giá trị ngược vào
   * form màn chính → xem trước bản sắp lập, chưa lưu gì lên server cho tới khi bấm Lưu / Lưu và gửi duyệt.
   */
  handleCreate(): void {
    if (this.isViewOnly()) { return; }
    if (!this.canCreate()) {
      const notice: NoticeDialogData = {
        message: reportViewPolicy(this.orderedParams()).minimumCreateMessage || 'reportViewer.notice.buildingCannotCreate',
      };
      this.dialogService.openDialog(NoticeDialogComponent, notice, { width: '26rem' }).subscribe();
      return;
    }
    // Form màn chính là bộ lọc TÌM KIẾM — Lập báo cáo không kiểm nó; chỉ kiểm các trường trong popup (prototype).
    const orgParam = this.orderedParams().find(isOrgParam) ?? null;
    // Đơn vị lập = đơn vị của user đăng nhập, không cho sửa (MD chung 3.4); user không gắn kho thì giữ giá trị bộ lọc.
    const userOrg = this.userOrgValue();
    const values = {
      ...(this.paramForm().getRawValue() as Record<string, unknown>),
      ...(orgParam && userOrg ? { [orgParam.hiddenName]: userOrg } : {}),
    };
    const orgOptions = orgParam ? this.facade.paramOptions()[orgParam.hiddenName] ?? [] : [];
    const selectedOrg = orgOptions.find((row) => String(row[orgParam?.bindingValue || 'VALUE']) === String(orgParam ? values[orgParam.hiddenName] : ''));
    if (selectedOrg?.['WH_LEVEL'] === 'BUILDING') {
      this.toastService.warn('Kho không được phép lập báo cáo');
      return;
    }
    const orgLabelOf = (source: Record<string, unknown>): string =>
      orgParam ? optionLabel(orgParam, source[orgParam.hiddenName], this.facade.paramOptions()[orgParam.hiddenName]) : '';
    const data: ReportCreateDialogData = {
      // Ô Đơn vị LUÔN khoá (MD chung 3.4): user gắn kho ⇒ kho của user; không gắn kho (vd admin) ⇒ đơn vị đang chọn ở
      // bộ lọc — chọn đơn vị khác thì đổi ở bộ lọc trước khi bấm Lập.
      params: this.orderedParams()
        .filter(isCreateParam)
        .map((param) => (isOrgParam(param) ? { ...param, disable: 1 } : param)),
      options: this.facade.paramOptions(),
      values,
    };
    this.dialogService.openDialog(ReportCreateDialogComponent, data, { width: '640px' }).subscribe((result) => {
      if (!result) {
        return;
      }
      this.paramForm().patchValue(result as Record<string, unknown>);
      const params = createRequestParams(this.orderedParams(), this.collectParams());
      const orgValue = orgParam ? params[orgParam.hiddenName] : null;
      this.draft.set({
        orgId: orgValue === null || orgValue === undefined || orgValue === '' ? null : Number(orgValue),
        orgName: orgLabelOf(this.paramForm().getRawValue() as Record<string, unknown>),
        params,
      });
      this.detailRow.set(null);
      this.facade.viewOnline(params, () => this.openDialog('create'));
    });
  }

  /** Nút trên popup xem trước bản sắp lập: Lưu (`submit=false`) / Lưu và gửi duyệt. */
  handleSaveDraft(submit: boolean): void {
    const draft = this.draft();
    if (draft) {
      this.actions.save(draft, submit, (row) => (submit ? this.showInstance(row) : this.closeDialog()));
    }
  }

  handleDraftExportExcel(): void {
    const draft = this.draft();
    if (draft) {
      this.facade.exportFile('xlsx', draft.params);
    }
  }

  handleDialogShow(): void {
    this.detailDialogVisible.set(true);
  }

  handleDialogHide(): void {
    this.closeDialog();
  }

  dialogTitle(): string {
    if (this.dialogMode() === 'create') {
      return this.translate.instant('reportViewer.create.previewTitle', { org: this.draft()?.orgName ?? '' });
    }
    const code = this.detailRow()?.reportCode;
    return code && code !== '_' ? code : (this.facade.form()?.name ?? '');
  }

  /** Mở bản đã lập: hiện PDF đã lưu (bản hiện hành sau ký, hoặc bản chưa ký khi còn Dự thảo). */
  private showInstance(row: ReportInstance): void {
    this.detailRow.set(row);
    this.draft.set(null);
    this.actions.loadFile(row, () => this.openDialog('detail'));
  }

  /** Gửi duyệt / Phê duyệt giữ popup mở với bản mới (prototype); Từ chối thì đóng (`closeDialog`). */
  private showUpdatedInstance(updated: ReportInstance): void {
    if (this.detailDialogVisible()) {
      this.showInstance(updated);
    } else {
      this.closeDialog();
    }
  }

  private openDialog(mode: 'create' | 'detail'): void {
    this.dialogMode.set(mode);
    this.detailPreviewMode.set(true);
    this.detailDialogVisible.set(true);
  }

  private closeDialog(): void {
    this.detailDialogVisible.set(false);
    this.detailPreviewMode.set(false);
    this.draft.set(null);
    this.facade.clearPreview();
  }

  /** Cờ xuất bật/tắt theo cấu hình báo cáo. */
  isFormatEnabled(flag: string): boolean {
    const form = this.facade.form() as unknown as Record<string, number | null> | null;
    return form?.[flag] === 1;
  }

  /**
   * Khung xem trước dùng blob URL do chính app tạo (URL.createObjectURL) -> bypass an toàn.
   * Chỉ nhận `blob:` cùng origin; URL khác (http, javascript:, data:, blob origin lạ) bị bỏ.
   */
  previewSrc(): SafeResourceUrl | null {
    const url = this.facade.previewUrl();
    if (!url?.startsWith(`blob:${globalThis.location.origin}/`)) {
      return null;
    }
    // Đã rà (typescript:S6268): chỉ tới đây khi url là blob: cùng origin do app tự tạo — xem guard ngay trên.
    return this.sanitizer.bypassSecurityTrustResourceUrl(url); // NOSONAR
  }

  /** Đường dẫn nhóm báo cáo cho breadcrumb. */
  groupPathLabel(): string {
    return (this.facade.form()?.groupPath ?? []).map((item) => item.name).join(' / ');
  }

  private rebuildForm(form: ReportForm | null): void {
    if (!form) {
      this.paramForm.set(this.fb.group({}));
      this.orderedParams.set([]);
      this.searchParams.set([]);
      return;
    }

    const params = [...(form.params ?? [])].sort(
      (a, b) => (a.positionX ?? 0) - (b.positionX ?? 0) || (a.positionY ?? 0) - (b.positionY ?? 0),
    );

    const group = this.fb.group({});
    params.forEach((param) => {
      // Bắt buộc chỉ áp ở bộ lọc khi ô đó HIỆN ở bộ lọc; tham số chỉ dùng khi Lập báo cáo do popup tự kiểm.
      const validators = param.required === 1 && isSearchUsage(param.paramUsage) ? [Validators.required] : [];
      const initial = this.initialValue(param);
      group.addControl(param.hiddenName, this.fb.control({ value: initial, disabled: false }, validators));
    });

    // Tham số có `scriptOnChange` = có tham số con phụ thuộc -> đổi giá trị thì nạp lại option.
    params
      .filter((param) => !!param.scriptOnChange)
      .forEach((param) => {
        // `group` khai rỗng nên `controls[...]` không có index signature -> dùng get().
        group.get(param.hiddenName)?.valueChanges.subscribe(() => {
          const rules = parameterRules(param);
          if (checkedSource(group.get(param.hiddenName)?.value)) {
            for (const other of rules.exclusiveWith ?? []) { group.get(other)?.setValue(false, { emitEvent: false }); }
          }
          for (const child of params.filter((p) => parameterRules(p).periodParam === param.hiddenName)) {
            group.get(child.hiddenName)?.setValue(parameterDefault(child, group.getRawValue()) ?? null, { emitEvent: false });
          }
          this.reloadDependentOptions(params, param.hiddenName);
        });
      });
    this.bindExportLevel(group, params);

    this.paramForm.set(group);
    this.orderedParams.set(params);
    this.searchParams.set(params.filter((param) => isSearchUsage(param.paramUsage)));
    this.initColumns();
  }

  /** Nạp lại option cho MỌI tham số có nguồn API sau khi một tham số cha đổi giá trị. */
  private reloadDependentOptions(params: ReportParameter[], changedName: string): void {
    const current = this.collectParams();
    params
      .filter((param) => !!param.reportApiId && param.hiddenName !== changedName)
      .forEach((param) => {
        this.facade.refreshParamOptions(param.hiddenName, current);
      });
  }

  /**
   * Báo cáo khai luật `levelOf` cho ô Cấp đơn vị: đang check checkbox nguồn (`disableWhenAny`) thì ô lấy cấp của Đơn vị
   * khi đang "Tất cả" / ngoài phạm vi / vừa đổi Đơn vị (`levelOnExport`, giống màn CLGNK); bỏ check thì trả lại giá trị
   * người dùng chọn trước đó. Báo cáo không khai luật ⇒ không làm gì.
   */
  private bindExportLevel(group: FormGroup, params: ReportParameter[]): void {
    const levelParam = params.find((param) => !!parameterRules(param).levelOf);
    const level = levelParam && group.get(levelParam.hiddenName);
    if (!levelParam || !level) { return; }
    const rules = parameterRules(levelParam);
    const orgName = rules.levelOf as string;
    const orgParam = params.find((param) => param.hiddenName === orgName);
    const sources = rules.disableWhenAny ?? [];
    let saved: { value: unknown } | null = null;
    let orgAtLastSync: unknown;
    const sync = (): void => {
      const values = group.getRawValue() as Record<string, unknown>;
      if (!sources.some((key) => checkedSource(values[key]))) {
        if (saved) { level.setValue(saved.value, { emitEvent: false }); saved = null; }
        return;
      }
      const justChecked = !saved;
      if (!saved) { saved = { value: level.value }; }
      const next = levelOnExport(level.value, this.orgLevelOf(orgParam, values[orgName]),
        !justChecked && values[orgName] !== orgAtLastSync);
      orgAtLastSync = values[orgName];
      if (next !== undefined) { level.setValue(next, { emitEvent: false }); }
    };
    [...sources, orgName].forEach((key) => {
      group.get(key)?.valueChanges.subscribe(sync);
    });
  }

  /** Cấp kho (cột WH_LEVEL) của một giá trị Đơn vị trong nguồn đã nạp; không tìm thấy ⇒ undefined. */
  private orgLevelOf(orgParam: ReportParameter | undefined, value: unknown): string | undefined {
    if (!orgParam || value === null || value === undefined || value === '') { return undefined; }
    const row = (this.facade.paramOptions()[orgParam.hiddenName] ?? [])
      .find((option) => String(option[orgParam.bindingValue || 'VALUE']) === String(value));
    return row?.['WH_LEVEL'] as string | undefined;
  }

  /** Kho của user đăng nhập (claim warehouseId) dạng chuỗi như VALUE của nguồn Đơn vị; chưa gắn kho ⇒ null. */
  private userOrgValue(): string | null {
    const id = this.facade.currentUserService.user()?.warehouseId;
    return id === null || id === undefined ? null : String(id);
  }

  /** Điền lại giá trị mặc định (phụ thuộc user) vào ô CHƯA sửa — không dựng lại FormGroup. */
  private applyUserDefaults(): void {
    const group = this.paramForm();
    this.orderedParams().forEach((param) => {
      const control = group.get(param.hiddenName);
      const value = this.initialValue(param);
      if (control && !control.dirty && !sameParamValue(control.value, value)) {
        // emitEvent: false — như lúc dựng form: giá trị mặc định không kích hoạt nạp lại option tham số con.
        control.setValue(value, { emitEvent: false });
      }
    });
  }

  private initialValue(param: ReportParameter): unknown {
    const dynamicDefault = parameterDefault(param, this.paramForm().getRawValue());
    if (dynamicDefault) { return dynamicDefault; }
    // Đơn vị mặc định = đơn vị của user (MD chung 3.1). User nạp muộn ⇒ `applyUserDefaults()` điền lại.
    if (isOrgParam(param) && this.userOrgValue()) {
      return this.userOrgValue();
    }
    const paramKey = param.hiddenName.replace(/[^a-zA-Z0-9]/g, '').toLowerCase();
    if (
      (param.defaultValue == null || param.defaultValue.trim() === '') &&
      REPORT_VIEWER_ALL_DEFAULT_PARAM_KEYS.has(paramKey)
    ) {
      return 'ALL';
    }

    const userValue = this.userValue(param.hiddenName, this.facade.currentUserService.user());
    if (userValue !== undefined) {
      return userValue;
    }
    if (param.elementType === PARAM_ELEMENT_TYPE.CHECKBOX) {
      return param.defaultValue === '1' || param.defaultValue?.toLowerCase() === 'true';
    }
    if (isDateElementType(param.elementType)) {
      // defaultValue lưu dạng chuỗi dd/MM/yyyy; control lịch cần Date.
      return fromApiDate(param.defaultValue) ?? null;
    }
    return param.defaultValue ?? null;
  }

  private userValue(hiddenName: string, user: CurrentUser | null): unknown {
    if (!user) {
      return undefined;
    }
    const normalized = hiddenName.replace(/[^a-zA-Z0-9]/g, '').toLowerCase();
    const values: Record<string, unknown> = {
      fullname: user.fullName,
      status: user.status,
      warehouseid: user.warehouseId,
      orglevel: user.orgLevel,
      whlevel: user.orgLevel,
    };
    return values[normalized.replace(/^p/, '')];
  }

  /**
   * Gom giá trị form thành body gửi API.
   *
   * Ngày đổi sang chuỗi theo `FORMAT` của tham số (mặc định `dd/MM/yyyy` — mẫu backend đọc ngược) NGAY tại đây (biên ra) — Rule §11.2 cấm để `Date` lọt xuống
   * tầng dưới hoặc format rải rác trong template.
   */
  private collectParams(): Record<string, unknown> {
    const raw = this.paramForm().getRawValue() as Record<string, unknown>;
    const result: Record<string, unknown> = {};
    this.orderedParams().forEach((param) => {
      const value = raw[param.hiddenName];
      if (isDateElementType(param.elementType)) {
        result[param.hiddenName] = value instanceof Date ? formatReportParamDate(value, param.format) : (value ?? null);
        return;
      }
      if (param.elementType === PARAM_ELEMENT_TYPE.CHECKBOX) {
        result[param.hiddenName] = value ? 1 : 0;
        return;
      }
      result[param.hiddenName] = value ?? null;
    });
    return result;
  }

  private validate(mode: 'search' | 'export' = 'search'): boolean {
    if (mode === 'export') {
      const message = validateParameterRules(this.orderedParams(), this.collectParams(), 'export');
      if (message) { this.toastService.error(message); return false; }
    }
    const form = this.paramForm();
    if (form.invalid) {
      form.markAllAsTouched();
      this.toastService.error(this.translate.instant('reportViewer.message.paramInvalid'));
      return false;
    }
    return true;
  }
}
