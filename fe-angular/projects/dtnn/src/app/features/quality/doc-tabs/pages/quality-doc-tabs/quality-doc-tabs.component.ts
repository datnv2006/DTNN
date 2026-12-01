import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  computed,
  DestroyRef,
  inject,
  linkedSignal,
  type OnInit,
  signal,
  type TemplateRef,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import {
  CDTNNPaginatorModule,
  type CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmMessageComponent,
  CmmMultiselectComponent,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmSelectbuttonComponent,
  CmmTabComponent,
  CmmTabListComponent,
  CmmTabsComponent,
  CmmTextDirective,
  type ColumnDefinition,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  StatusBadgeDirective,
  type StatusType,
  ToastService,
} from '@cdtnn-core/ui';
import { type BulkAction, BulkActionBarComponent } from '@components/bulk-action-bar/bulk-action-bar.component';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { ApDomainService } from '@features/category/ap-domain/services/ap-domain.service';
import type { DocType } from '@features/category/doc-type/dto/doc-type.dto';
import { DocTypeService } from '@features/category/doc-type/services/doc-type.service';
import { DocTypeConfigChangeService } from '@features/category/doc-type/services/doc-type-config-change.service';
import type {
  DocHeaderDto,
  DocHeaderSearchParams,
  DocRefLinkDto,
} from '@features/document-dynamic/dto/document-dynamic.dto';
import {
  cancelReservedForOther,
  currentUsername,
  type DocumentRowActionSet,
} from '@features/document-dynamic/pages/document-list/document-list-row-actions';
import { TokenService } from '@core/services/token.service';
import {
  DocumentListActionsService,
  type DocumentRowAction,
} from '@features/document-dynamic/services/document-list-actions.service';
import { DocumentDynamicService } from '@features/document-dynamic/services/document-dynamic.service';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import { debounceTime, finalize, forkJoin, map } from 'rxjs';
import { QUALITY_PAGE_SIZE_OPTIONS } from '../../../shared/constants/quality-common.const';
// Ánh xạ APPSTATUS (mã số 0..4) ↔ mã trạng thái duyệt dùng chung của QLCL (nhãn mã 4 theo md QLCL: "Đã hủy")
import {
  PRESERVATION_BOOK_STATUS_DOMAIN as APP_STATUS_DOMAIN,
  toStatusOptions,
} from '../../../preservation-book/constants/preservation-book.const';
import {
  adHocDateRange,
  currentQuarter,
  defaultInspectionFilter,
  inspectionFilterForProfile,
  inspectionFilterFromQuery,
  inspectionFilterToQuery,
  isQualityInspectionKind,
  needsInspectionPeriod,
  normalizeAdHocDate,
  parseIsoDate,
  QLCL_DOC_DIRECTION,
  QUALITY_DOC_SCREENS,
  QUALITY_INSPECTION_KIND,
  QUALITY_INSPECTION_PROFILES,
  type QualityDocScreenKey,
  type QualityDocTab,
  type QualityInspectionFilter,
  type QualityInspectionKindOption,
  type QualityInspectionProfileKey,
  type QualityMilestoneOption,
  qlclTabDomainType,
  qualityAddQueryParams,
  qualityExcludedApprovalStatuses,
  qualityInspectionSearchParams,
  filterPlaceholderSubject,
  qualityQuickPlaceholderKey,
  qualityTabGroup,
  qualityTabListBehavior,
  qualityTabsForInspectionKind,
  toIsoDate,
  toQualityInspectionKinds,
  toQualityMilestones,
} from '../../quality-doc-tabs.const';
import { keepSelectButtonValue } from '../../../shared/utils/select-button.util';
import { QualityDocTabsService } from '../../services/quality-doc-tabs.service';
import {
  betweenControlNames,
  buildFilterDefs,
  filterControlNames,
  isGroupedNumberColumn,
  type QualityFilterDef,
  refLinkKey,
  resolveClickUrl,
  sortPropOf,
  toFieldFilters,
  visibleListCols,
} from './quality-doc-list-config';
import { getQualityRowActionSet } from './quality-doc-row-actions';
import { restoreQualityFilters, serializeQualityFilters } from './quality-list-state.util';
import { qualityKind } from '@features/document-dynamic/utils/quality-document-policy.util';
import {
  isQualityDocEditable,
  labeledListField,
  labelLookupKey,
  labelParams,
  QUALITY_DOC_APPROVAL,
  QUALITY_DOC_LIST_COLUMNS,
  qualityRowCellText,
} from './quality-doc-tabs.const';

/**
 * Màn chứng từ QLCL: **Kiểm tra chất lượng** (2 nhóm Lương thực, muối / Vật tư - thiết bị) và
 * **Quy trình kiểm tra kho** — cùng 1 component, tách bằng `data.screen` của route.
 *
 * Khuôn prototype: hàng nút Loại hàng → dãy tab biên bản → danh sách của tab đang chọn. Tab đọc từ
 * AP_DOMAIN ({@link qlclTabDomainType}); danh sách, lập, xem, sửa đi chung máy chứng từ động
 * (`/document-dynamic/{chiều}`) theo `DOC_TYPE_CODE` của tab.
 *
 * Nhóm + tab đang chọn giữ trên query (`?group=&tab=`) để F5 / quay lại vẫn đúng chỗ.
 *
 * Lương thực, Muối và Vật tư - thiết bị còn có thanh lọc LOẠI KIỂM TRA (bắt buộc) — MD Tổng quan §1.1: chưa chọn Loại kiểm tra
 * thì ẩn dải tab, khung tìm kiếm và danh sách; đã chọn thì dải tab chỉ gồm biên bản của Loại đó (§3.1, §3.2) và danh sách chỉ
 * gồm bản ghi đúng Loại. Lương thực, Muối thêm Quý (Định kỳ) + Ngày kiểm tra (Đột xuất). Giữ trên query `?lkt=&lktDk=&lktNgay=`.
 * Vật tư - thiết bị chưa có ô Mốc định kỳ. Màn Quy trình kiểm tra kho chưa có thanh lọc này.
 */
/** Một khóa tra nhãn cột chọn của danh sách. */
interface LabelLookup {
  fieldKey: string;
  params: Record<string, string>;
  apDomain: string | null;
}

@Component({
  selector: 'dtnn-quality-doc-tabs',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmButtonComponent,
    CmmSearchInputComponent,
    CmmInputText,
    CmmTextDirective,
    CmmMessageComponent,
    CmmSelectComponent,
    CmmSelectbuttonComponent,
    CmmTabsComponent,
    CmmTabListComponent,
    CmmTabComponent,
    CmmMultiselectComponent,
    CmmDatepickerComponent,
    StatusBadgeDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    RowActionsComponent,
    BulkActionBarComponent,
  ],
  providers: [QualityDocTabsService],
  templateUrl: './quality-doc-tabs.component.html',
  styleUrl: './quality-doc-tabs.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class QualityDocTabsComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);
  private readonly tabsService = inject(QualityDocTabsService);
  private readonly documentService = inject(DocumentDynamicService);
  private readonly listActions = inject(DocumentListActionsService);
  private readonly tokenService = inject(TokenService);
  private readonly docTypeService = inject(DocTypeService);
  private readonly configChange = inject(DocTypeConfigChangeService);
  private readonly apDomainService = inject(ApDomainService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly dialogService = inject(CommonDialogService);
  private readonly toastService = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);

  @ViewChild('docNoTemplate', { static: true }) docNoTemplate!: TemplateRef<unknown>;
  @ViewChild('dateTemplate', { static: true }) dateTemplate!: TemplateRef<unknown>;
  @ViewChild('statusTemplate', { static: true }) statusTemplate!: TemplateRef<unknown>;
  @ViewChild('actionTemplate', { static: true }) actionTemplate!: TemplateRef<unknown>;
  @ViewChild('attrTemplate', { static: true }) attrTemplate!: TemplateRef<unknown>;

  readonly screen = QUALITY_DOC_SCREENS[(this.route.snapshot.data['screen'] as QualityDocScreenKey) ?? 'KTCL'];
  readonly pageSizeOptions = QUALITY_PAGE_SIZE_OPTIONS;
  readonly isEditable = isQualityDocEditable;

  readonly groupCode = signal(this.screen.groups[0].code);
  /** Giá trị hiển thị của thanh chọn nhóm — đi theo `groupCode`, chỉ lệch tạm khi chặn bỏ chọn. */
  readonly groupPick = linkedSignal<string | null>(() => this.groupCode());
  readonly group = computed(() => this.screen.groups.find((g) => g.code === this.groupCode()) ?? this.screen.groups[0]);

  // ===== Thanh lọc Loại kiểm tra · Quý · Ngày kiểm tra (Lương thực, Muối; Vật tư chỉ có Loại kiểm tra) ===========
  /** Nhóm đang chọn có thanh lọc Loại kiểm tra (Lương thực, Muối, Vật tư - thiết bị). */
  readonly inspectionEnabled = computed(() => this.group().inspectionFilter === true);
  /** Bộ Loại kiểm tra của nhóm đang chọn (Lương thực, Muối: LTM; Vật tư - thiết bị: VT). */
  readonly inspectionProfile = computed<QualityInspectionProfileKey>(() => this.group().inspectionProfile ?? 'LTM');
  /** Giá trị thanh lọc; giữ qua các lần đổi Loại hàng (MD: đổi nút Loại hàng vẫn giữ Loại kiểm tra nếu loại đó có ở nhóm mới). */
  readonly inspection = signal<QualityInspectionFilter>({ kind: null, quarter: null, date: null });
  private readonly inspectionKindsByProfile = signal<
    Record<QualityInspectionProfileKey, QualityInspectionKindOption[]>
  >({
    LTM: toQualityInspectionKinds([], 'LTM'),
    VT: toQualityInspectionKinds([], 'VT'),
  });
  readonly inspectionKindOptions = computed(() =>
    this.inspectionKindsByProfile()[this.inspectionProfile()].map((k) => ({
      value: k.value,
      label: k.label || this.translate.instant(k.labelKey),
    })),
  );
  /** Quý I..IV (Lương thực, Muối) — dựng lúc ô được vẽ (không phải lúc khởi tạo) để nhãn i18n đã nạp xong. */
  readonly quarterOptions = computed(() =>
    [1, 2, 3, 4].map((value) => ({
      value,
      label: this.translate.instant(`qualityDocTabs.inspection.quarter.${value}`),
    })),
  );
  private readonly milestones = signal<QualityMilestoneOption[]>(toQualityMilestones([]));
  /** 3 Mốc định kỳ của Vật tư - thiết bị (MD Tổng quan §1.1). */
  readonly milestoneOptions = computed(() =>
    this.milestones().map((m) => ({ value: m.value, label: m.label || this.translate.instant(m.labelKey) })),
  );
  /** Ô thứ 2 của Định kỳ là Mốc định kỳ (Vật tư) thay vì Quý (Lương thực, Muối). */
  readonly isMilestonePeriod = computed(
    () => QUALITY_INSPECTION_PROFILES[this.inspectionProfile()].periodKind === 'MILESTONE',
  );
  readonly periodOptions = computed(() => (this.isMilestonePeriod() ? this.milestoneOptions() : this.quarterOptions()));
  /** Chưa chọn Loại kiểm tra (hoặc mã lạ) ⇒ ẩn dải tab / tìm kiếm / danh sách và hiện cảnh báo. */
  readonly needsInspectionKind = computed(
    () => this.inspectionEnabled() && !isQualityInspectionKind(this.inspection().kind, this.inspectionProfile()),
  );
  readonly isPeriodic = computed(() => this.inspection().kind === QUALITY_INSPECTION_KIND.periodic);
  readonly isAdHoc = computed(() => this.inspection().kind === QUALITY_INSPECTION_KIND.adHoc);
  /** Ô thứ 2 khi Định kỳ: Quý (Lương thực, Muối) hoặc Mốc định kỳ (Vật tư). */
  readonly showPeriod = computed(() => this.inspectionEnabled() && this.isPeriodic());
  /** Ô NGÀY KIỂM TRA (Đột xuất) chỉ có ở Lương thực, Muối. */
  readonly showAdHocDate = computed(
    () => this.isAdHoc() && QUALITY_INSPECTION_PROFILES[this.inspectionProfile()].adHocDate,
  );
  /** Vật tư - thiết bị chọn Định kỳ mà chưa chọn Mốc định kỳ ⇒ ẩn dải tab / tìm kiếm / danh sách và cảnh báo riêng. */
  readonly needsPeriod = computed(
    () => this.inspectionEnabled() && needsInspectionPeriod(this.inspection(), this.inspectionProfile()),
  );
  /** Ô NGÀY KIỂM TRA chỉ chọn hôm qua / hôm nay (cùng quy tắc Ngày lập). */
  readonly adHocRange = adHocDateRange(new Date());
  readonly inspectionForm = new FormGroup({
    kind: new FormControl<string | null>(null),
    quarter: new FormControl<number | null>(null),
    date: new FormControl<Date | null>(null),
  });

  /** Tab AP_DOMAIN của nhóm (dùng chung Lương thực / Muối) — chưa lọc theo Loại kiểm tra. */
  private readonly allTabs = signal<QualityDocTab[]>([]);
  /** Dải tab đang hiện: Lương thực, Muối ⇒ theo Loại kiểm tra (MD Tổng quan §3.1), chưa chọn ⇒ rỗng; nhóm khác ⇒ đủ. */
  readonly tabs = computed<QualityDocTab[]>(() => {
    if (!this.inspectionEnabled()) {
      return this.allTabs();
    }
    return this.needsPeriod()
      ? []
      : qualityTabsForInspectionKind(this.allTabs(), this.inspection().kind, this.inspectionProfile());
  });
  readonly tabsLoading = signal(false);
  readonly activeTab = signal<string | null>(null);
  readonly activeTabLabel = computed(() => this.tabs().find((t) => t.docTypeCode === this.activeTab())?.label ?? '');
  /** Khóa i18n của placeholder ô tìm nhanh theo tab (MD: "Tìm theo số phiếu, tên hàng"). */
  readonly quickPlaceholderKey = computed(() => qualityQuickPlaceholderKey(this.activeTab()));
  /** Hành vi danh sách riêng của tab đang chọn (md của tab ghi khác cách chung). */
  readonly listBehavior = computed(() => qualityTabListBehavior(this.activeTab()));
  /** Tên loại AP_DOMAIN còn thiếu — hiện ra để người cấu hình biết khai ở đâu. */
  readonly missingDomainType = computed(() =>
    this.tabsLoading() || this.allTabs().length ? null : qlclTabDomainType(this.tabGroupOf(this.groupCode())),
  );

  readonly documents = signal<DocHeaderDto[]>([]);
  /** Dòng của bảng: chỉ bản Dự thảo tích chọn được (cờ `disabled` của `cdtnn-table`; md: ô chọn hàng loạt chỉ bật với dòng Dự thảo). */
  readonly tableRows = computed(() =>
    this.documents().map((d) => ({ ...d, disabled: !isQualityDocEditable(d.approvalStatus) })),
  );
  /** Dòng đang tích chọn (chỉ Dự thảo) — thanh "Dòng đã chọn N" + nút Xóa. */
  readonly selectedRows = signal<DocHeaderDto[]>([]);
  readonly bulkActions: BulkAction[] = [
    { labelKey: 'common.delete', key: 'delete', icon: 'pi pi-trash', severity: 'danger', outlined: true },
  ];
  readonly loading = signal(false);
  readonly totalRecords = signal(0);
  readonly page = signal(0);
  readonly pageSize = signal(QUALITY_PAGE_SIZE_OPTIONS[0].value);

  readonly quickForm = this.fb.group({ keyword: [''] });
  readonly exporting = signal(false);

  columns: ColumnDefinition[][] = [];

  /** Biểu mẫu của tab đang chọn (kèm `listCols`); `null` = chưa nạp / lỗi ⇒ cột mặc định, không có ô lọc. */
  readonly activeDocType = signal<DocType | null>(null);
  /** Ô lọc nâng cao theo `DOC_TYPE_LIST_COL.IN_ADV_FILTER`. */
  readonly filterDefs = computed(() => buildFilterDefs(this.activeDocType()));
  readonly advancedFilterVisible = signal(false);
  filterForm: FormGroup<Record<string, FormControl<unknown>>> = new FormGroup({});
  /** Danh sách chọn của các ô lọc kiểu chọn, theo `fieldKey`. */
  readonly filterOptions = signal<Record<string, { label: string; value: string }[]>>({});
  readonly betweenNames = betweenControlNames;

  /** Cột số của tab đang chọn (định dạng `1.234,56`; không gồm cột năm). */
  private readonly numberKeys = computed(
    () =>
      new Set(
        visibleListCols(this.activeDocType())
          .filter((c) => isGroupedNumberColumn(this.activeDocType(), c.fieldKey))
          .map((c) => c.fieldKey),
      ),
  );
  /** Bảng nhãn đã tra: khoá `labelLookupKey(trường, ô cha)` → (mã → tên). Giữ qua các trang của cùng tab. */
  private readonly labelMaps = signal<ReadonlyMap<string, ReadonlyMap<string, string>>>(new Map());

  /** Đích liên kết của các ô REF_DOC trên trang hiện tại, theo `refLinkKey(dòng, vai)`. */
  private readonly refLinks = signal<ReadonlyMap<string, DocRefLinkDto>>(new Map());

  /** Sắp xếp theo cột (`IS_SORTABLE`); `null` = mặc định mới nhất trước. */
  private readonly sort = signal<{ field: string; direction: 'ASC' | 'DESC' } | null>(null);

  /** Mốc bỏ kết quả về muộn: đổi nhóm/tab nhanh thì lượt tải cũ không được ghi đè lượt mới. */
  private requestSeq = 0;
  /** Bộ Loại kiểm tra của nhóm đang mở — chỉ khi đổi sang bộ khác mới phải chuẩn hóa lại thanh lọc. */
  private appliedProfile: QualityInspectionProfileKey = 'LTM';
  /** Từ khóa của lần tìm gần nhất — để tìm-khi-gõ không tải lại khi nội dung không đổi (vd bấm × sau khi vừa tìm). */
  private lastKeyword = '';
  /** Từ khoá + trang đọc từ URL lúc mở màn; dùng một lần cho tab được chọn sẵn. */
  private restoreList: {
    keyword: string; page: number; pageSize: number; filters: string | null;
    sort: { field: string; direction: 'ASC' | 'DESC' } | null;
  } | null = null;

  ngOnInit(): void {
    this.buildColumns(null);
    // Cấu hình chứng từ vừa lưu (cùng tab hoặc tab khác của trình duyệt) ⇒ nạp lại cột/lọc của tab đang xem.
    this.configChange.changes$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((code) => {
      if (code === this.activeTab()) {
        this.loadColumns(code);
      }
    });
    const q = this.route.snapshot.queryParamMap;
    const group = this.screen.groups.some((g) => g.code === q.get('group')) ? (q.get('group') as string) : null;
    const firstGroup = group ?? this.screen.groups[0].code;
    // Thanh lọc Loại kiểm tra: đọc từ URL (`lkt`, `lktDk`, `lktNgay`) theo bộ Loại kiểm tra của nhóm mở đầu, rồi nghe các ô để tải lại dải tab / danh sách.
    this.appliedProfile = this.profileOf(firstGroup);
    this.applyInspectionToForm(inspectionFilterFromQuery(q, new Date(), this.appliedProfile));
    // MD: ô tìm nhanh tìm NGAY KHI GÕ (cũng chạy khi Enter / bấm nút tìm kiếm).
    this.quickForm.controls.keyword.valueChanges
      .pipe(debounceTime(300), takeUntilDestroyed(this.destroyRef))
      .subscribe((value) => {
        if (this.activeTab() && (value ?? '').trim() !== this.lastKeyword) {
          this.handleSearch();
        }
      });
    this.inspectionForm.controls.kind.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((kind) => this.handleInspectionKindChange(kind));
    this.inspectionForm.controls.quarter.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((quarter) => this.handleInspectionQuarterChange(quarter));
    this.inspectionForm.controls.date.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((date) => this.handleInspectionDateChange(date));
    // Chỉ nạp nhãn Loại kiểm tra của các bộ mà màn này dùng (màn Kiểm tra kho không có thanh lọc ⇒ không nạp).
    const profiles = new Set(
      this.screen.groups.filter((g) => g.inspectionFilter).map((g) => g.inspectionProfile ?? 'LTM'),
    );
    for (const profile of profiles) {
      this.tabsService
        .inspectionKinds(profile)
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe((kinds) => this.inspectionKindsByProfile.update((cur) => ({ ...cur, [profile]: kinds })));
    }
    if (profiles.has('VT')) {
      this.tabsService
        .inspectionMilestones()
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe((milestones) => this.milestones.set(milestones));
    }
    // Quay lại từ màn Xem/Sửa (returnUrl): khôi phục từ khoá tìm nhanh + trang đang xem (MD: giữ điều kiện lọc).
    const page = Number(q.get('p'));
    const pageSize = Number(q.get('ps'));
    const sortField = sortPropOf((q.get('sf') ?? '').replace(/[A-Z]/g, (letter) => `_${letter}`));
    this.restoreList = {
      keyword: q.get('q') ?? '', page: Number.isInteger(page) && page > 1 ? page - 1 : 0,
      pageSize: this.pageSizeOptions.some((option) => option.value === pageSize) ? pageSize : this.pageSize(),
      filters: q.get('af'),
      sort: sortField && ['ASC', 'DESC'].includes(q.get('sd') ?? '')
        ? { field: sortField, direction: q.get('sd') as 'ASC' | 'DESC' } : null,
    };
    this.loadGroup(firstGroup, q.get('tab'));
  }

  /** Đổi LOẠI KIỂM TRA: Quý / Ngày về mặc định của loại mới; dải tab đổi theo, tab đầu được chọn (MD Tổng quan §1.1). */
  handleInspectionKindChange(kind: string | null): void {
    const next = defaultInspectionFilter(kind, new Date(), this.inspectionProfile());
    if (next.kind === this.inspection().kind) {
      return;
    }
    this.applyInspectionToForm(next);
    this.activateFirstTab();
  }

  /**
   * Đổi QUÝ (Lương thực, Muối): chỉ tải lại danh sách, xóa trống ⇒ về quý hiện tại. Đổi MỐC ĐỊNH KỲ (Vật tư): chưa chọn thì ẩn
   * tab + danh sách; từ chưa chọn sang có mốc (hoặc ngược lại) thì dải tab hiện / ẩn theo, tab đầu được chọn.
   */
  handleInspectionQuarterChange(quarter: number | null): void {
    if (!this.isPeriodic()) {
      return;
    }
    const milestone = this.isMilestonePeriod();
    const value = milestone ? quarter : (quarter ?? currentQuarter(new Date()));
    if (value === this.inspection().quarter) {
      return;
    }
    const hadTabs = this.tabs().length > 0;
    this.applyInspectionToForm({ ...this.inspection(), quarter: value });
    if (milestone && this.tabs().length > 0 !== hadTabs) {
      this.activateFirstTab();
    } else {
      this.reloadForInspection();
    }
  }

  /** Đổi NGÀY KIỂM TRA (Đột xuất): chỉ hôm nay / hôm qua, ngoài khoảng hoặc xóa trống ⇒ hôm nay. */
  handleInspectionDateChange(date: Date | null): void {
    if (!this.isAdHoc()) {
      return;
    }
    const value = normalizeAdHocDate(date ? toIsoDate(date) : null, new Date());
    if (value === this.inspection().date) {
      return;
    }
    this.applyInspectionToForm({ ...this.inspection(), date: value });
    this.reloadForInspection();
  }

  /** Ghi thanh lọc vào tín hiệu + 3 ô (không phát lại `valueChanges`). */
  private applyInspectionToForm(filter: QualityInspectionFilter): void {
    this.inspection.set(filter);
    this.inspectionForm.patchValue(
      { kind: filter.kind, quarter: filter.quarter, date: parseIsoDate(filter.date) },
      { emitEvent: false },
    );
  }

  /** Đổi Quý / Ngày: giữ nguyên tab, quay về trang đầu và tải lại. */
  private reloadForInspection(): void {
    this.page.set(0);
    this.syncQuery();
    this.loadDocuments();
  }

  /** Dải tab vừa đổi theo Loại kiểm tra: chọn tab đầu (hoặc không tab nào khi chưa chọn Loại kiểm tra). */
  private activateFirstTab(): void {
    const first = this.tabs()[0]?.docTypeCode ?? null;
    this.page.set(0);
    if (first !== this.activeTab()) {
      this.activeTab.set(first);
      this.resetQuickSearch();
      this.loadColumns(first);
      this.syncQuery();
    } else {
      this.syncQuery();
    }
    this.loadDocuments();
  }

  /** Bấm nút nhóm. Bấm lại nút đang chọn thì nút tự bỏ chọn — giữ nguyên nhóm cũ. */
  handleGroupPick(code: string | null | undefined): void {
    if (code == null) {
      keepSelectButtonValue(this.groupPick, this.groupCode());
      return;
    }
    this.selectGroup(code);
  }

  handleTabChange(code: string | number | undefined): void {
    if (code !== undefined) {
      this.selectTab(String(code));
    }
  }

  selectGroup(code: string): void {
    if (code !== this.groupCode()) {
      this.loadGroup(code, null);
    }
  }

  selectTab(code: string): void {
    if (code === this.activeTab()) {
      return;
    }
    this.activeTab.set(code);
    this.resetQuickSearch();
    this.page.set(0);
    this.loadColumns(code);
    this.syncQuery();
    this.loadDocuments();
  }

  handleSearch(): void {
    this.lastKeyword = this.quickForm.controls.keyword.value?.trim() ?? '';
    this.page.set(0);
    this.syncQuery();
    this.loadDocuments();
  }

  /** Placeholder ô lọc chữ: "Nhập <nhãn>" với tab có `filterPlaceholders`; ô IN giữ gợi ý nhiều giá trị. */
  filterPlaceholder(def: QualityFilterDef): string {
    if (def.op === 'IN') {
      return this.translate.instant('qualityDocTabs.filter.inHint');
    }
    return this.listBehavior().filterPlaceholders
      ? this.translate.instant('qualityDocTabs.filter.textPlaceholder', { label: filterPlaceholderSubject(def.label) })
      : '';
  }

  /** Đặt ô tìm nhanh về trống khi đổi tab / Loại kiểm tra — không phát `valueChanges` để không tìm thêm một lần. */
  private resetQuickSearch(): void {
    this.quickForm.reset({ keyword: '' }, { emitEvent: false });
    this.lastKeyword = '';
  }

  handleSelectionChange(rows: DocHeaderDto[] | null | undefined): void {
    this.selectedRows.set((rows ?? []).filter((r) => isQualityDocEditable(r.approvalStatus)));
  }

  handleClearSelection(): void {
    this.selectedRows.set([]);
  }

  handleBulkAction(key: string): void {
    if (key === 'delete') {
      this.confirmBulkDelete();
    }
  }

  /** Xóa các dòng Dự thảo đang tích: popup "Xác nhận xóa" rồi xóa từng bản ghi, báo "Đã xóa bản ghi đã chọn". */
  private confirmBulkDelete(): void {
    const ids = this.selectedRows()
      .map((r) => r.docHeaderId)
      .filter((id): id is number => !!id);
    if (!ids.length) {
      return;
    }
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('qualityDocTabs.message.deleteTitle'),
        description: this.translate.instant('qualityDocTabs.message.bulkDeleteConfirm'),
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.delete',
        submitHandler: (ref: DynamicDialogRef) => {
          forkJoin(ids.map((id) => this.documentService.deleteDocument(id))).subscribe({
            next: () => {
              ref.close(true);
              this.toastService.success(this.translate.instant('qualityDocTabs.message.bulkDeleteSuccess'));
              this.selectedRows.set([]);
              this.loadDocuments();
            },
            error: () => {
              ref.close(false);
              this.loadDocuments();
            },
          });
        },
        closeHandler: (ref: DynamicDialogRef) => ref.close(false),
      })
      .subscribe();
  }

  /** Tìm kiếm ở khối Lọc nâng cao: áp dụng điều kiện lọc và đóng khối lọc (MD). */
  handleFilterSubmit(): void {
    this.advancedFilterVisible.set(false);
    this.handleSearch();
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((v) => !v);
  }

  handleResetFilter(): void {
    this.filterForm.reset();
    this.page.set(0);
    this.syncQuery();
    this.loadDocuments();
  }

  /** Sắp xếp theo cột (`IS_SORTABLE`): chỉ khoá DOC_HEADER sắp xếp được; bỏ chọn ⇒ về mặc định mới nhất trước. */
  handleSort(event: { field?: string; order?: number }): void {
    const prop = sortPropOf(event.field);
    this.sort.set(prop && event.order ? { field: prop, direction: event.order > 0 ? 'ASC' : 'DESC' } : null);
    this.page.set(0);
    this.syncQuery();
    this.loadDocuments();
  }

  /** Đích liên kết của ô REF_DOC (nếu dòng có liên kết trong hệ thống). */
  private refLinkOf(row: DocHeaderDto, col: { clickTarget?: string | null }): DocRefLinkDto | null {
    const link = this.refLinks().get(refLinkKey(row.docHeaderId, col.clickTarget));
    return link?.linkDocHeaderId && link.linkDocTypeCode ? link : null;
  }

  /**
   * Nội dung ô: giá trị theo khoá trường; ô REF_DOC trống mà dòng có liên kết ngoài hệ thống thì hiện số chứng từ liên kết.
   */
  cellText(
    row: DocHeaderDto,
    col: { fieldKey?: string; field?: string; clickAction?: string | null; clickTarget?: string | null },
  ): string {
    const text = this.listCellDisplay(row, col.fieldKey || col.field || '');
    if (text !== '—' || col.clickAction !== 'REF_DOC') {
      return text;
    }
    return this.refLinks().get(refLinkKey(row.docHeaderId, col.clickTarget))?.linkDocNo || text;
  }

  /** Ô có bấm được không: `DOC_DETAIL` luôn; `URL` khi dựng được đích hợp lệ từ dòng; `REF_DOC` khi dòng có liên kết. */
  isCellClickable(row: DocHeaderDto, col: { clickAction?: string | null; clickTarget?: string | null }): boolean {
    if (col.clickAction === 'DOC_DETAIL') {
      return true;
    }
    if (col.clickAction === 'REF_DOC') {
      return this.refLinkOf(row, col) !== null;
    }
    return col.clickAction === 'URL' && this.cellUrl(row, col.clickTarget) !== null;
  }

  handleCellClick(
    event: Event,
    row: DocHeaderDto,
    col: { clickAction?: string | null; clickTarget?: string | null },
  ): void {
    event.preventDefault();
    if (col.clickAction === 'DOC_DETAIL') {
      this.handleView(row);
      return;
    }
    if (col.clickAction === 'REF_DOC') {
      const link = this.refLinkOf(row, col);
      if (link?.linkDocHeaderId) {
        this.openDetailById(link.linkDocHeaderId, link.linkDocTypeCode || this.activeTab(), 'view');
      }
      return;
    }
    const url = col.clickAction === 'URL' ? this.cellUrl(row, col.clickTarget) : null;
    if (url) {
      window.open(url, '_blank', 'noopener');
    }
  }

  private cellUrl(row: DocHeaderDto, target: string | null | undefined): string | null {
    return resolveClickUrl(target, (key) => {
      const text = this.listCellDisplay(row, key);
      return text === '—' ? '' : text;
    });
  }

  /** Danh sách chọn của ô lọc (rỗng cho tới khi nạp xong). */
  optionsFor(fieldKey: string): { label: string; value: string }[] {
    return this.filterOptions()[fieldKey] ?? [];
  }

  trackFilter(_: number, def: QualityFilterDef): string {
    return def.fieldKey;
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.page.set(event.page ?? 0);
    this.pageSize.set(event.rows ?? this.pageSize());
    this.syncQuery();
    this.loadDocuments();
  }

  readonly totalPages = computed(() => Math.max(1, Math.ceil(this.totalRecords() / Math.max(1, this.pageSize()))));

  /** Ô "Đi đến" trang (MD): số ngoài khoảng thì kẹp về 1 … tổng số trang. */
  handleGoToPage(raw: string | number | null): void {
    const n = Math.trunc(Number(raw));
    if (!Number.isFinite(n) || n < 1) {
      return;
    }
    const target = Math.min(n, this.totalPages()) - 1;
    if (target !== this.page()) {
      this.page.set(target);
      this.syncQuery();
      this.loadDocuments();
    }
  }

  handleAdd(): void {
    const code = this.activeTab();
    if (code) {
      this.router.navigate(['create'], {
        relativeTo: this.route,
        queryParams: qualityAddQueryParams(
          code,
          this.group(),
          this.router.url,
          this.inspectionEnabled() ? this.inspection() : null,
        ),
      });
    }
  }

  handleView(row: DocHeaderDto): void {
    this.openDetail(row, 'view');
  }

  handleEdit(row: DocHeaderDto): void {
    this.openDetail(row, 'edit');
  }

  handleDelete(row: DocHeaderDto): void {
    const id = row.docHeaderId;
    if (!id) {
      return;
    }
    // md 08: xóa xong báo "Đã xóa bản ghi đã chọn" như xóa nhiều dòng.
    const selectedText = this.listBehavior().selectedRecordDeleteText;
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('qualityDocTabs.message.deleteTitle'),
        description: this.translate.instant('qualityDocTabs.message.deleteConfirm', { name: row.docNo || id }),
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.delete',
        submitHandler: (ref: DynamicDialogRef) => {
          this.documentService.deleteDocument(id).subscribe({
            next: () => {
              ref.close(true);
              this.toastService.success(
                this.translate.instant(
                  selectedText ? 'qualityDocTabs.message.bulkDeleteSuccess' : 'qualityDocTabs.message.deleteSuccess',
                ),
              );
              this.loadDocuments();
            },
            error: () => ref.close(false),
          });
        },
        closeHandler: (ref: DynamicDialogRef) => ref.close(false),
      })
      .subscribe();
  }

  /** Nút của cột Thao tác theo trạng thái dòng — bộ của màn chứng từ động (document-list-row-actions.ts), riêng Đã hủy chỉ Xem + Tải file. */
  rowActionsOf(row: DocHeaderDto): DocumentRowActionSet {
    return getQualityRowActionSet(
      row.approvalStatus,
      row.canSign,
      this.activeDocType()?.requireApproval !== 0,
      row.allowCancelWhilePending === true,
      qualityKind(this.activeDocType()),
      row.docTypeCode || this.activeTab(),
      row.cancelLocked === true ||
        cancelReservedForOther(row.cancelUser, currentUsername(this.tokenService?.getAccessToken())),
    );
  }

  /** Mục trong menu ⋮ (Gửi duyệt, Phê duyệt, Từ chối, Hủy, Nhân bản, Tải file); dữ liệu đổi ⇒ tải lại trang. */
  handleRowAction(action: string, row: DocHeaderDto): void {
    this.listActions
      .run(action as DocumentRowAction, row)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((changed) => {
        if (changed) {
          this.loadDocuments();
        }
      });
  }

  /** "Xuất danh sách": BE dựng .xlsx cho TOÀN BỘ danh sách đang lọc của tab, tên tệp theo tên tab. */
  handleExport(): void {
    const params = this.searchParams();
    if (!params || this.exporting()) {
      return;
    }
    this.exporting.set(true);
    this.listActions
      .exportList(params, this.activeTabLabel(), { withDate: !this.listBehavior().exportFileWithoutDate })
      .pipe(
        finalize(() => this.exporting.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe();
  }

  /** Giá trị ô của cột lấy theo cấu hình DOC_TYPE_LIST_COL. */
  listCellDisplay(row: DocHeaderDto, fieldKey: string): string {
    const field = this.listLabelField(fieldKey);
    const labels = field
      ? this.labelMaps().get(labelLookupKey(fieldKey, labelParams(field, row.attrs as Record<string, unknown>)))
      : null;
    return qualityRowCellText(row, fieldKey, (iso) => this.displayDate(iso), {
      number: this.numberKeys().has(fieldKey),
      labels,
    });
  }

  /** Trường cần tra nhãn của cột; cột `plainValueKeys` của tab hiện nguyên giá trị. */
  private listLabelField(fieldKey: string) {
    return this.listBehavior().plainValueKeys.includes(fieldKey) ? null : labeledListField(this.activeDocType(), fieldKey);
  }

  displayDate(value?: string | null): string {
    return (value && formatDate(value, false)) || value || '—';
  }

  approvalBadge(status?: string | null): StatusType {
    return (status && QUALITY_DOC_APPROVAL[status]?.status) || 'disabled';
  }

  approvalLabel(status?: string | null): string {
    const key = status ? QUALITY_DOC_APPROVAL[status]?.labelKey : null;
    return key ? this.translate.instant(key) : status || '—';
  }

  /** Tra đích liên kết cho các cột REF_DOC của trang vừa tải — một lần gọi, không gọi từng dòng. */
  private loadRefLinks(seq: number, rows: DocHeaderDto[]): void {
    const linkTypes = [
      ...new Set(
        (this.columns[0] ?? [])
          .filter((c) => c['clickAction'] === 'REF_DOC' && c['clickTarget'])
          .map((c) => String(c['clickTarget']).trim().toUpperCase()),
      ),
    ];
    const docHeaderIds = rows.map((r) => r.docHeaderId).filter((id): id is number => !!id);
    if (linkTypes.length === 0 || docHeaderIds.length === 0) {
      return;
    }
    this.documentService
      .getRefLinks(docHeaderIds, linkTypes)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((links) => {
        if (seq !== this.requestSeq) {
          return;
        }
        this.refLinks.set(new Map(links.map((l) => [refLinkKey(l.docHeaderId, l.linkType), l])));
        this.cdr.markForCheck();
      });
  }

  private buildColumns(docType: DocType | null): void {
    this.columns = QUALITY_DOC_LIST_COLUMNS(
      {
        docNo: this.docNoTemplate,
        date: this.dateTemplate,
        status: this.statusTemplate,
        action: this.actionTemplate,
        attr: this.attrTemplate,
      },
      docType,
    );
  }

  /**
   * Nạp cấu hình biểu mẫu của tab (kèm `listCols`) rồi dựng lại cột + khối lọc nâng cao. Luôn lấy mới để cấu hình
   * vừa sửa ở màn Cấu hình chứng từ có hiệu lực; chưa nạp xong hoặc lỗi ⇒ cột mặc định, không có ô lọc.
   */
  private loadColumns(code: string | null, onLoaded?: () => void): void {
    this.activeDocType.set(null);
    this.advancedFilterVisible.set(false);
    this.filterOptions.set({});
    this.labelMaps.set(new Map());
    this.sort.set(null);
    this.filterForm = new FormGroup({});
    this.buildColumns(null);
    if (!code) {
      onLoaded?.();
      return;
    }
    this.docTypeService
      .getDocTypeByCode(code, null, true)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (docType) => {
          if (this.activeTab() !== code) {
            return;
          }
          this.activeDocType.set(docType);
          this.buildColumns(docType);
          this.loadRefLinks(this.requestSeq, this.documents());
          this.rebuildFilterForm();
          this.loadFilterOptions(code);
          this.resolveLabels();
          this.cdr.markForCheck();
          onLoaded?.();
        },
        error: () => {
          if (this.activeTab() === code) {
            this.buildColumns(null);
            this.cdr.markForCheck();
            onLoaded?.();
          }
        },
      });
  }

  private rebuildFilterForm(): void {
    const controls: Record<string, FormControl<unknown>> = {};
    for (const name of filterControlNames(this.filterDefs())) {
      controls[name] = new FormControl<unknown>(null);
    }
    this.filterForm = new FormGroup(controls);
  }

  /**
   * Tra nhãn cho các cột dạng chọn của trang đang hiện: mỗi (trường, giá trị ô cha) chỉ tra 1 lần; các lần gọi cùng nhịp
   * được service gom thành MỘT `POST /field-options/batch`. Gọi khi danh sách về VÀ khi cấu hình về (về sau cũng được).
   */
  /** Các (trường, tham số) cần tra nhãn của trang đang hiện mà chưa có trong `labelMaps` — mỗi khóa 1 lần. */
  private pendingLabelLookups(docType: Parameters<typeof visibleListCols>[0]): Map<string, LabelLookup> {
    const known = this.labelMaps();
    const wanted = new Map<string, LabelLookup>();
    for (const col of visibleListCols(docType)) {
      const field = this.listLabelField(col.fieldKey);
      if (!field) {
        continue;
      }
      // Nguồn AP_DOMAIN: API field-options chỉ phân giải SQL/API (trả rỗng) ⇒ tra thẳng danh mục dùng chung.
      const apDomain = String(field.sourceKind ?? '').toUpperCase() === 'AP_DOMAIN' ? field.sourceRef ?? null : null;
      for (const row of this.documents()) {
        const params = apDomain ? {} : labelParams(field, row.attrs as Record<string, unknown>);
        const key = labelLookupKey(col.fieldKey, params);
        if (!(known.has(key) || wanted.has(key))) {
          wanted.set(key, { fieldKey: col.fieldKey, params, apDomain });
        }
      }
    }
    return wanted;
  }

  /** Danh sách {value, label} của 1 khóa tra nhãn: AP_DOMAIN đọc thẳng danh mục dùng chung, còn lại qua field-options. */
  private labelOptions$(code: string, item: LabelLookup) {
    return item.apDomain
      ? this.apDomainService
          .getByTypeActive(item.apDomain)
          .pipe(map((rows) => (rows ?? []).map((r) => ({ value: r.code, label: r.name || r.code }))))
      : this.documentService.getRemoteFieldOptions(code, item.fieldKey, null, item.params);
  }

  private resolveLabels(): void {
    const docType = this.activeDocType();
    const code = this.activeTab();
    if (!(docType && code)) {
      return;
    }
    const wanted = this.pendingLabelLookups(docType);
    if (!wanted.size) {
      return;
    }
    const entries = [...wanted.entries()];
    forkJoin(entries.map(([, item]) => this.labelOptions$(code, item)))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((results) => {
        if (this.activeTab() !== code) {
          return;
        }
        const next = new Map(this.labelMaps());
        entries.forEach(([key], i) => {
          next.set(key, new Map(results[i].map((o) => [String(o.value), o.label || String(o.value)])));
        });
        this.labelMaps.set(next);
        this.cdr.markForCheck();
      });
  }

  /** Danh sách chọn của ô lọc kiểu chọn: trạng thái duyệt cố định; AP_DOMAIN / SQL / API do BE phân giải. */
  private loadFilterOptions(code: string): void {
    const set = (fieldKey: string, options: { label: string; value: string }[]): void => {
      if (this.activeTab() !== code) {
        return;
      }
      this.filterOptions.update((cur) => ({ ...cur, [fieldKey]: options }));
      this.cdr.markForCheck();
    };
    for (const def of this.filterDefs().filter((d) => d.kind === 'select')) {
      if (def.optionSource === 'status' && this.listBehavior().statusFromAppStatus) {
        // md 08: "Lấy từ danh mục dùng chung APPSTATUS"; danh mục lỗi/rỗng ⇒ đủ 5 trạng thái với nhãn dự phòng
        this.apDomainService
          .getByTypeActive(APP_STATUS_DOMAIN)
          .pipe(takeUntilDestroyed(this.destroyRef))
          .subscribe({
            next: (rows) =>
              set(def.fieldKey, toStatusOptions((rows ?? []).map((r) => ({ value: r.code, label: r.name || r.code })))),
            error: () => set(def.fieldKey, toStatusOptions([])),
          });
      } else if (def.optionSource === 'status') {
        set(
          def.fieldKey,
          Object.entries(QUALITY_DOC_APPROVAL).map(([value, v]) => ({
            value,
            label: this.translate.instant(v.labelKey),
          })),
        );
      } else if (def.optionSource === 'ap-domain' && def.sourceRef) {
        this.apDomainService
          .getByTypeActive(def.sourceRef)
          .pipe(takeUntilDestroyed(this.destroyRef))
          .subscribe({
            next: (rows) =>
              set(
                def.fieldKey,
                (rows ?? []).map((r) => ({ value: r.code, label: r.name || r.code })),
              ),
            error: () => set(def.fieldKey, []),
          });
      } else if (def.optionSource === 'remote') {
        this.documentService
          .getRemoteFieldOptions(code, def.fieldKey)
          .pipe(takeUntilDestroyed(this.destroyRef))
          .subscribe((options) =>
            set(
              def.fieldKey,
              options.map((o) => ({ value: o.value, label: o.label || o.value })),
            ),
          );
      }
    }
  }

  /** Hậu tố QLCL_TAB_<…> của nhóm: Lương thực và Muối dùng chung bộ tab LTM. */
  private tabGroupOf(code: string): string {
    const group = this.screen.groups.find((g) => g.code === code);
    return group ? qualityTabGroup(group) : code;
  }

  /** Bộ Loại kiểm tra của nhóm `code` (không khai ⇒ Lương thực, Muối). */
  private profileOf(code: string): QualityInspectionProfileKey {
    return this.screen.groups.find((g) => g.code === code)?.inspectionProfile ?? 'LTM';
  }

  private loadGroup(code: string, presetTab: string | null): void {
    this.groupCode.set(code);
    // Đổi sang nhóm dùng bộ Loại kiểm tra KHÁC: loại không có ở nhóm mới ⇒ coi như chưa chọn (MD Tổng quan §1.1); Quý / Mốc về mặc định.
    const profile = this.profileOf(code);
    if (profile !== this.appliedProfile) {
      this.appliedProfile = profile;
      this.applyInspectionToForm(inspectionFilterForProfile(this.inspection(), profile, new Date()));
    }
    this.allTabs.set([]);
    this.activeTab.set(null);
    this.documents.set([]);
    this.totalRecords.set(0);
    this.tabsLoading.set(true);
    this.tabsService
      .tabs(this.tabGroupOf(code))
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((allTabs) => {
        if (this.groupCode() !== code) {
          return;
        }
        this.allTabs.set(allTabs);
        this.tabsLoading.set(false);
        // Lương thực, Muối chưa chọn Loại kiểm tra ⇒ không có tab nào, màn chỉ hiện thanh lọc + cảnh báo.
        const tabs = this.tabs();
        const tab = tabs.find((t) => t.docTypeCode === presetTab) ?? tabs[0];
        this.activeTab.set(tab?.docTypeCode ?? null);
        const restore = tab?.docTypeCode === presetTab ? this.restoreList : null;
        this.restoreList = null;
        this.page.set(restore?.page ?? 0);
        if (restore?.keyword) {
          this.quickForm.reset({ keyword: restore.keyword }, { emitEvent: false });
          this.lastKeyword = restore.keyword.trim();
        }
        if (restore) {
          this.pageSize.set(restore.pageSize);
          this.loadColumns(tab?.docTypeCode ?? null, () => {
            this.filterForm.patchValue(restoreQualityFilters(restore.filters, this.filterDefs()), { emitEvent: false });
            this.sort.set(restore.sort);
            this.syncQuery();
            this.loadDocuments();
          });
        } else {
          this.loadColumns(tab?.docTypeCode ?? null);
          this.syncQuery();
          this.loadDocuments();
        }
      });
  }

  private loadDocuments(): void {
    const docTypeCode = this.activeTab();
    const seq = ++this.requestSeq;
    this.selectedRows.set([]);
    if (!docTypeCode) {
      this.documents.set([]);
      this.totalRecords.set(0);
      this.loading.set(false);
      return;
    }
    this.loading.set(true);
    this.refLinks.set(new Map());
    this.documentService
      .searchDocuments(this.searchParams() as DocHeaderSearchParams)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((res) => {
        if (seq !== this.requestSeq) {
          return;
        }
        this.documents.set(res.content ?? []);
        this.totalRecords.set(res.totalElements ?? 0);
        this.loading.set(false);
        this.loadRefLinks(seq, res.content ?? []);
        this.resolveLabels();
      });
  }

  /** Điều kiện tìm của tab đang mở — danh sách và "Xuất danh sách" dùng chung để không lệch nhau. */
  private searchParams(): DocHeaderSearchParams | null {
    const docTypeCode = this.activeTab();
    if (!docTypeCode) {
      return null;
    }
    return {
      direction: QLCL_DOC_DIRECTION.toUpperCase(),
      docTypeCode,
      keyword: this.quickForm.controls.keyword.value?.trim() || undefined,
      goodsGroup: this.group().goodsGroup,
      // Chỉ bản ghi đúng Loại kiểm tra (Lương thực, Muối thêm Quý khi Định kỳ, ngày khi Đột xuất); tab độ kín lô hàng, đối chiếu chỉ tiêu không lọc Loại.
      ...qualityInspectionSearchParams(
        this.inspectionEnabled() ? this.inspection() : null,
        docTypeCode,
        this.inspectionProfile(),
      ),
      // MD: bản ghi Đã hủy không hiện trên danh sách (chọn "Đã hủy" ở Lọc nâng cao cho kết quả rỗng).
      excludeApprovalStatuses: qualityExcludedApprovalStatuses(this.screen, docTypeCode),
      // BE phân trang 1-based (backend/CLAUDE.md §13); paginator trả 0-based.
      page: this.page() + 1,
      pageSize: this.pageSize(),
      fieldFilters: toFieldFilters(this.filterDefs(), this.filterForm.getRawValue()),
      sortField: this.sort()?.field ?? 'docHeaderId',
      sortDirection: this.sort()?.direction ?? 'DESC',
    };
  }

  private openDetail(row: DocHeaderDto, mode: 'view' | 'edit'): void {
    if (row.docHeaderId) {
      this.openDetailById(row.docHeaderId, row.docTypeCode || this.activeTab(), mode);
    }
  }

  private openDetailById(docHeaderId: number, docCode: string | null, mode: 'view' | 'edit'): void {
    this.router.navigate([docHeaderId], {
      relativeTo: this.route,
      queryParams: {
        docCode,
        mode,
        direction: QLCL_DOC_DIRECTION,
        goodsGroup: this.groupCode(),
        returnUrl: this.router.url,
        entrySource: 'QUALITY',
      },
    });
  }

  private syncQuery(): void {
    this.router.navigate([], {
      relativeTo: this.route,
      // Nhóm không có thanh lọc Loại kiểm tra ⇒ xóa lkt/lktDk/lktNgay khỏi URL (`merge` bỏ khóa có giá trị null).
      queryParams: {
        group: this.groupCode(),
        tab: this.activeTab(),
        q: this.quickForm.controls.keyword.value?.trim() || null,
        p: this.page() > 0 ? this.page() + 1 : null,
        ps: this.pageSize(),
        af: serializeQualityFilters(this.filterForm.getRawValue()),
        sf: this.sort()?.field ?? null,
        sd: this.sort()?.direction ?? null,
        ...inspectionFilterToQuery(
          this.inspectionEnabled() ? this.inspection() : { kind: null, quarter: null, date: null },
          this.inspectionProfile(),
        ),
      },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }
}
