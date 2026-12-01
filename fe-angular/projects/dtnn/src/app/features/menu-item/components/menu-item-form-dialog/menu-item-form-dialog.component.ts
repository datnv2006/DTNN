import { CommonModule } from '@angular/common';
import { debounceTime, distinctUntilChanged } from 'rxjs';
import {
  type AfterViewInit,
  ChangeDetectionStrategy,
  Component,
  computed,
  ElementRef,
  inject,
  type OnInit,
  signal,
  type TemplateRef,
  viewChild,
} from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CDTNNTableModule,
  CmmAutoFocusDirective,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
  ValidationDirective,
  type ColumnDefinition,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { processMenuRoute } from '@core/services/process-menu.service';
import {
  type ProcessOption,
  ProcessOptionService,
} from '@core/services/process-option.service';
import {
  MENU_ITEM_ACTIVE,
  MENU_ITEM_DEFAULT_SORT_ORDER,
  MENU_ITEM_INACTIVE,
} from '../../constants/menu-item.const';
import { MenuModuleOptionService } from '../../services/menu-module-option.service';
import type {
  MenuItem,
  MenuItemFormDialogData,
  MenuItemProcess,
} from '../../dto/menu-item.dto';
import { MenuItemService } from '../../services/menu-item.service';
import { DocTypeService } from '@features/category/doc-type/services/doc-type.service';
import type {
  DocTypePageResponse,
  DocTypeSearchParams,
} from '@features/category/doc-type/dto/doc-type.dto';

@Component({
  selector: 'cdtnn-menu-item-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmTextDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmButtonComponent,
    ValidationDirective,
    CmmAutoFocusDirective,
    CDTNNTableModule,
  ],
  templateUrl: './menu-item-form-dialog.component.html',
  styleUrl: './menu-item-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MenuItemFormDialogComponent implements OnInit, AfterViewInit {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(MenuItemService);
  private readonly docTypeService = inject(DocTypeService);
  private readonly translate = inject(TranslateService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly dialogService = inject(CommonDialogService);
  private readonly toastService = inject(ToastService);
  private readonly processOptionService = inject(ProcessOptionService);
  private readonly host = inject(ElementRef);

  private readonly closeImmediately = this.dialogRef.close.bind(this.dialogRef);

  private readonly dialogData = this.dialogConfig.data as MenuItemFormDialogData | undefined;

  readonly mode = this.dialogData?.mode ?? 'add';
  readonly editData = this.dialogData?.editData;
  readonly isEdit = this.mode === 'edit';
  readonly isView = this.mode === 'view';

  readonly submitting = signal(false);
  readonly processDraft = signal<MenuItemProcess[]>([]);
  readonly docTypeOptions = signal<{ label: string; value: string }[]>([]);
  readonly existingMenuItems = signal<MenuItem[]>(this.dialogData?.allItems || []);

  readonly childItems = computed(() => {
    const code = this.editData?.code;
    if (!code) {
      return [];
    }
    const cleanCode = code.trim().toUpperCase();
    const all = this.existingMenuItems()?.length ? this.existingMenuItems() : (this.dialogData?.allItems || []);
    return all.filter((m) => (m.parentCode || '').trim().toUpperCase() === cleanCode);
  });

  readonly childCodeCol = viewChild<TemplateRef<unknown>>('childCodeCol');
  readonly childLabelCol = viewChild<TemplateRef<unknown>>('childLabelCol');
  readonly childTargetCol = viewChild<TemplateRef<unknown>>('childTargetCol');

  readonly childColumns = computed<ColumnDefinition[][]>(() => [
    [
      {
        header: 'menuItem.table.childCode',
        field: 'code',
        width: '180px',
        customTemplate: this.childCodeCol(),
        noEllipsis: true,
        index: 1,
      },
      {
        header: 'menuItem.table.childLabel',
        field: 'label',
        customTemplate: this.childLabelCol(),
        index: 2,
      },
      {
        header: 'menuItem.table.childTarget',
        field: '',
        width: '260px',
        customTemplate: this.childTargetCol(),
        noEllipsis: true,
        index: 3,
      },
    ],
  ]);

  readonly procSttCol = viewChild<TemplateRef<unknown>>('procSttCol');
  readonly procGoodsClassCol = viewChild<TemplateRef<unknown>>('procGoodsClassCol');
  readonly procMethodCol = viewChild<TemplateRef<unknown>>('procMethodCol');
  readonly procKeyCol = viewChild<TemplateRef<unknown>>('procKeyCol');
  readonly procLabelCol = viewChild<TemplateRef<unknown>>('procLabelCol');
  readonly procActionCol = viewChild<TemplateRef<unknown>>('procActionCol');

  readonly procColumns = computed<ColumnDefinition[][]>(() => {
    const cols: ColumnDefinition[] = [
      {
        header: 'menuItem.table.stt',
        field: '',
        width: '60px',
        customTemplate: this.procSttCol(),
        thClassName: 'text-center',
        tdClassName: 'text-center',
        index: 1,
      },
      {
        header: 'menuItem.table.goodsClass',
        field: 'categoryCode',
        width: '200px',
        customTemplate: this.procGoodsClassCol(),
        noEllipsis: true,
        index: 2,
      },
      {
        header: 'menuItem.table.method',
        field: 'method',
        width: '230px',
        customTemplate: this.procMethodCol(),
        noEllipsis: true,
        index: 3,
      },
      {
        header: 'menuItem.table.processKey',
        field: 'processKey',
        width: '200px',
        customTemplate: this.procKeyCol(),
        noEllipsis: true,
        required: true,
        index: 4,
      },
      {
        header: 'menuItem.table.processLabel',
        field: 'label',
        customTemplate: this.procLabelCol(),
        noEllipsis: true,
        index: 5,
      },
    ];

    if (!this.isView) {
      cols.push({
        header: '',
        field: '',
        width: '60px',
        customTemplate: this.procActionCol(),
        thClassName: 'text-center',
        tdClassName: 'text-center',
        index: 6,
      });
    }

    return [cols];
  });

  indexOfProc(row: MenuItemProcess): number {
    return this.processDraft().indexOf(row);
  }

  readonly form = this.fb.group({
    // Chỉ chữ không dấu, số, '_' và '-': mã được ghép vào TYPE AP_DOMAIN `{MENU_CODE}_CATEGORY_CODE` và query string (khớp BE).
    code: [
      { value: '', disabled: this.isView || this.isEdit },
      [Validators.required, Validators.maxLength(60), Validators.pattern(/^[A-Za-z0-9_-]+$/)],
    ],
    parentCode: [{ value: '', disabled: this.isView }],
    label: ['', [Validators.required, Validators.maxLength(255)]],
    moduleCode: ['NHAP_HANG', Validators.required],
    icon: [''],
    sortOrder: [MENU_ITEM_DEFAULT_SORT_ORDER as number | string | null, [Validators.required, Validators.min(0)]],
    permission: [''],
    docTypeCode: [null as string | null],
    route: [''],
    status: [MENU_ITEM_ACTIVE, Validators.required],
  });

  readonly sortCustomMessages = computed<Record<string, string>>(() => ({
    min: this.translate.instant('menuItem.validation.sortNonNegative'),
  }));

  /** Cờ cho biết mục có phải nhóm gốc cấp 1 (không có parentCode) hay không. */
  readonly isRootGroup = signal(true);

  readonly title = computed(() => {
    if (this.isView) {
      return this.editData?.code
        ? this.translate.instant('menuItem.form.viewTitleWithCode', { code: this.editData.code })
        : this.translate.instant('menuItem.form.viewTitle');
    }
    if (this.isEdit) {
      return this.editData?.code
        ? this.translate.instant('menuItem.form.editTitleWithCode', { code: this.editData.code })
        : this.translate.instant('menuItem.form.editTitle');
    }
    return this.translate.instant('menuItem.form.addTitle');
  });

  private readonly moduleOptionService = inject(MenuModuleOptionService);
  /** Phân hệ từ AP_DOMAIN TYPE=MODULE_CODE — dùng chung lần nạp với màn danh sách. */
  readonly moduleOptions = this.moduleOptionService.moduleOptions;

  /** Loại hàng = nhóm hàng của MÃ MENU đang sửa: AP_DOMAIN `{MENU_CODE}_CATEGORY_CODE` (cùng nguồn với màn quy trình `document-dynamic`). */
  readonly goodsClassOptions = signal<ProcessOption[]>([]);
  /** Hình thức theo từng nhóm hàng: AP_DOMAIN `{MENU_CODE}_METHOD_{mã nhóm}` — nạp khi dòng cần tới. */
  private readonly methodOptionsByGoods = signal<Record<string, ProcessOption[]>>({});

  readonly statusOptions = [
    { label: this.translate.instant('menuItem.status.active'), value: MENU_ITEM_ACTIVE },
    { label: this.translate.instant('menuItem.status.inactive'), value: MENU_ITEM_INACTIVE },
  ];

  /**
   * Mục làm nhóm cha được (không mở màn nào) — cây nhiều cấp nên gồm cả nhóm cấp 2 ("Lưu kho").
   * Chưa nạp xong thì dùng tạm danh sách nhóm gốc truyền vào dialog. Loại chính nó; chọn con cháu
   * của chính nó thì BE chặn (`menuItem.validation.parent.cycle`).
   */
  private readonly parentCandidates = signal<MenuItem[] | null>(null);

  readonly parentOptions = computed(() => {
    const source = this.parentCandidates() ?? this.dialogData?.rootGroups ?? [];
    const selfCode = this.editData?.code;
    const filtered = source.filter(
      (r) => r.code !== selfCode && (r.status === 1 || r.status === undefined || r.status === null)
    );
    return [
      { label: this.translate.instant('menuItem.field.parentRootOption'), value: '' },
      ...filtered.map((r) => ({
        label: `${r.code} — ${r.label}`,
        value: r.code,
      })),
    ];
  });

  ngOnInit(): void {
    this.moduleOptionService.load();
    this.loadDocTypes();
    this.loadExistingMenuItems();
    this.service.getParentOptions().subscribe({
      next: (items) => this.parentCandidates.set(items ?? []),
      error: () => this.parentCandidates.set(null),
    });
    this.initFormData();
    this.loadGoodsGroups();
    // Loại hàng / Hình thức khai THEO MÃ MENU ⇒ mục mới gõ lại mã là đổi cả 2 bộ lựa chọn, nạp lại.
    if (!this.isEdit && !this.isView) {
      this.form
        .get('code')
        ?.valueChanges.pipe(debounceTime(300), distinctUntilChanged())
        .subscribe(() => this.loadGoodsGroups());
    }
    this.installUnsavedChangesGuard();

    // Lắng nghe thay đổi parentCode để xác định mục là nhóm gốc hay mục con (§4.1, §4.2, §4.3)
    this.form.get('parentCode')?.valueChanges.subscribe((val) => {
      const isRoot = !val || val.trim() === '';
      this.isRootGroup.set(isRoot);
      if (isRoot) {
        this.form.get('docTypeCode')?.setValue(null);
        this.form.get('route')?.setValue('');
        this.processDraft.set([]);
      }
    });

    this.form.get('code')?.valueChanges.subscribe((codeVal) => {
      if (this.processDraft().length > 0) {
        const cleanCode = (codeVal || '').trim().toUpperCase();
        if (cleanCode) {
          this.form.get('route')?.setValue(processMenuRoute(cleanCode), { emitEvent: false });
        }
      }
    });
  }

  ngAfterViewInit(): void {
    if (!this.isView) {
      setTimeout(() => {
        this.focusInitialField();
      }, 150);
      setTimeout(() => {
        this.focusInitialField();
      }, 300);
    }
  }

  /**
   * Tự động focus vào trường đầu tiên có thể thao tác khi mở form:
   * - Thêm mới: focus vào Mã menu (#menu-code)
   * - Chỉnh sửa: focus vào Thuộc nhóm (#menu-parent)
   */
  private focusInitialField(): void {
    const hostEl = this.host.nativeElement as HTMLElement;
    if (this.isEdit) {
      const parentContainer =
        hostEl.querySelector<HTMLElement>('#menu-parent') ??
        hostEl.querySelector<HTMLElement>('[formcontrolname="parentCode"]');
      const focusable =
        parentContainer?.querySelector<HTMLElement>(
          '[role="combobox"], .p-select-label, [tabindex="0"], input'
        ) ?? parentContainer;
      focusable?.focus();
    } else {
      const codeInput = hostEl.querySelector<HTMLElement>('#menu-code');
      codeInput?.focus();
    }
  }

  private initFormData(): void {
    if ((this.isEdit || this.isView) && this.editData) {
      this.populateEditFormData(this.editData);
      return;
    }
    this.populateNewFormData();
  }

  private populateEditFormData(data: MenuItem): void {
    const isRoot = !data.parentCode || data.parentCode.trim() === '';

    this.form.patchValue({
      code: data.code,
      parentCode: data.parentCode ?? '',
      label: data.label,
      moduleCode: data.moduleCode || 'NHAP_HANG',
      icon: data.icon || '',
      sortOrder: data.sortOrder ?? MENU_ITEM_DEFAULT_SORT_ORDER,
      permission: data.permission || '',
      docTypeCode: data.docTypeCode || null,
      route: data.route || '',
      status: data.status ?? MENU_ITEM_ACTIVE,
    });

    this.isRootGroup.set(isRoot);

    if (data.procs && data.procs.length > 0) {
      this.processDraft.set(
        data.procs.map((p) => ({
          ...p,
          categoryCode: p.categoryCode || '',
          method: p.method || '',
          processKey: p.processKey || '',
          label: p.label || '',
          sortOrder: p.sortOrder || 1,
          status: p.status ?? 1,
        }))
      );
      this.syncRouteWithProcess();
    }

    if (this.isView) {
      this.form.disable();
    } else if (this.isEdit) {
      this.form.get('code')?.disable();
    }
  }

  private populateNewFormData(): void {
    this.form.patchValue({
      parentCode: '',
      moduleCode: 'NHAP_HANG',
      sortOrder: MENU_ITEM_DEFAULT_SORT_ORDER,
      status: MENU_ITEM_ACTIVE,
    });
    this.isRootGroup.set(true);
  }

  private installUnsavedChangesGuard(): void {
    this.dialogRef.close = (result?: unknown) => {
      if (!this.hasUnsavedChanges()) {
        this.closeImmediately(result);
        return;
      }
      this.confirmExit(result);
    };
  }

  private hasProcessChanges(): boolean {
    const current = this.processDraft();
    const initial = this.editData?.procs || [];
    return JSON.stringify(current) !== JSON.stringify(initial);
  }

  private hasUnsavedChanges(): boolean {
    return !this.isView && (this.form.dirty || this.hasProcessChanges());
  }

  private confirmExit(result?: unknown): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('menuItem.message.exitConfirmTitle'),
        description: this.translate.instant('menuItem.message.exitConfirmDesc'),
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (ref: DynamicDialogRef) => {
          ref.close(true);
          this.closeImmediately(result ?? false);
        },
        closeHandler: (ref: DynamicDialogRef) => ref.close(false),
      })
      .subscribe();
  }

  private syncRouteWithProcess(): void {
    const code = (this.form.get('code')?.value || '').trim().toUpperCase();
    if (this.processDraft().length > 0) {
      if (code) {
        this.form.get('route')?.setValue(processMenuRoute(code), { emitEvent: false });
      }
      this.form.get('route')?.disable();
      this.form.get('docTypeCode')?.setValue(null);
      this.form.get('docTypeCode')?.disable();
    } else if (!this.isView) {
      const currentRoute = (this.form.get('route')?.value || '').trim();
      const generatedRoute = code ? processMenuRoute(code) : '';
      if (!currentRoute || currentRoute === generatedRoute || currentRoute.startsWith('/document-dynamic/menu/')) {
        this.form.get('route')?.setValue('', { emitEvent: false });
      }
      this.form.get('route')?.enable();
      this.form.get('docTypeCode')?.enable();
    }
  }



  private loadExistingMenuItems(): void {
    this.service.search({ page: 1, pageSize: 1000 }).subscribe({
      next: (res) => {
        if (res?.content?.length) {
          this.existingMenuItems.set(res.content);
        }
      },
    });
  }

  private isDuplicateRoute(routeVal: string, currentCode: string): boolean {
    const cleanRoute = routeVal.trim().toLowerCase();
    const cleanCurrentCode = currentCode.trim().toUpperCase();

    const dynamicPrefix = '/document-dynamic/menu/';
    if (cleanRoute.startsWith(dynamicPrefix)) {
      const targetCode = cleanRoute.substring(dynamicPrefix.length).trim().toUpperCase();
      if (targetCode && targetCode !== cleanCurrentCode) {
        return true;
      }
    }

    const items = this.existingMenuItems();
    return items.some((item) => {
      const itemCode = (item.code || '').trim().toUpperCase();
      if (itemCode === cleanCurrentCode) {
        return false;
      }
      const itemRoute = (item.route || '').trim().toLowerCase();
      if (itemRoute && itemRoute === cleanRoute) {
        return true;
      }
      if (item.procs && item.procs.length > 0) {
        const itemDynamicRoute = processMenuRoute(itemCode).toLowerCase();
        if (itemDynamicRoute === cleanRoute) {
          return true;
        }
      }
      return false;
    });
  }

  private loadDocTypes(): void {
    const params: DocTypeSearchParams = {
      page: 1,
      pageSize: 100,
      sortField: 'code',
      sortDirection: 'ASC',
      status: 1,
    };
    this.docTypeService
      .search(params)
      .subscribe({
        next: (res: DocTypePageResponse) => {
          const list = (res?.content || []).map((t) => ({
            label: `${t.code} — ${t.name}`,
            value: t.code,
          }));
          this.docTypeOptions.set([
            { label: this.translate.instant('menuItem.field.docTypePlaceholder'), value: '' },
            ...list,
          ]);
        },
        error: () => this.docTypeOptions.set([]),
      });
  }

  /**
   * Hình thức của 1 dòng. Giá trị đang lưu mà không còn trong danh mục (mã cũ, loại bị ngừng) vẫn
   * hiện kèm chú thích — không thì `<select>` trắng và bấm Lưu là mất giá trị không ai hay.
   */
  getMethodList(proc: MenuItemProcess): ProcessOption[] {
    const opts = this.methodOptionsByGoods()[proc.categoryCode || ''] ?? [];
    return withCurrent(opts, proc.method);
  }

  getGoodsList(proc: MenuItemProcess): ProcessOption[] {
    return withCurrent(this.goodsClassOptions(), proc.categoryCode);
  }

  /** Mã menu đang sửa (đã chuẩn hoá in hoa) — khoá của các TYPE `{MENU_CODE}_CATEGORY_CODE` / `{MENU_CODE}_METHOD_*`. */
  private currentMenuCode(): string {
    return String(this.form.getRawValue().code ?? '')
      .trim()
      .toUpperCase();
  }

  /** Nạp nhóm hàng của mã menu hiện tại, bỏ bộ hình thức đã nạp (thuộc mã cũ) rồi nạp lại cho mọi dòng. */
  private loadGoodsGroups(): void {
    const menuCode = this.currentMenuCode();
    this.methodOptionsByGoods.set({});
    this.processOptionService.goodsGroups(menuCode).subscribe((opts) => {
      if (menuCode === this.currentMenuCode()) {
        this.goodsClassOptions.set(opts);
        this.loadMethodsForRows();
      }
    });
  }

  private loadMethodsForRows(): void {
    for (const p of this.processDraft()) {
      this.ensureMethods(p.categoryCode);
    }
  }

  private ensureMethods(categoryCode?: string | null): void {
    if (!categoryCode || this.methodOptionsByGoods()[categoryCode]) {
      return;
    }
    const menuCode = this.currentMenuCode();
    this.processOptionService.methodOptions(menuCode, categoryCode).subscribe((opts) => {
      if (menuCode === this.currentMenuCode()) {
        this.methodOptionsByGoods.update((m) => ({ ...m, [categoryCode]: opts }));
      }
    });
  }

  addProcess(): void {
    const current = this.processDraft();
    const categoryCode = this.goodsClassOptions()[0]?.value ?? '';
    this.ensureMethods(categoryCode);

    this.processDraft.set([
      ...current,
      {
        categoryCode,
        method: '',
        processKey: '',
        label: '',
        sortOrder: current.length + 1,
        status: 1,
      },
    ]);
    this.syncRouteWithProcess();
  }

  removeProcess(index: number): void {
    const current = [...this.processDraft()];
    current.splice(index, 1);
    this.processDraft.set(current);
    this.syncRouteWithProcess();
  }

  updateProcField(index: number, field: keyof MenuItemProcess, value: unknown): void {
    const current = [...this.processDraft()];
    if (current[index]) {
      current[index] = {
        ...current[index],
        [field]: value,
        // Đổi loại hàng ⇒ bộ hình thức khác ⇒ hình thức cũ không còn nghĩa.
        ...(field === 'categoryCode' ? { method: '' } : {}),
      };
      if (field === 'categoryCode') {
        this.ensureMethods(value as string);
      }
      this.processDraft.set(current);
    }
  }

  /**
   * Tự động ghép tiêu đề màn từ nhãn của 2 ô chọn: Loại hàng — Hình thức.
   * Áp dụng khi người dùng để trống trường Tiêu đề màn theo đặc tả §4.3.
   */
  resolveProcessLabel(proc: MenuItemProcess): string | undefined {
    const goodsLabel = this.getGoodsList(proc).find((o) => o.value === proc.categoryCode)?.label?.trim();
    const methodLabel = this.getMethodList(proc).find((o) => o.value === proc.method)?.label?.trim();

    if (goodsLabel && methodLabel) {
      return `${goodsLabel} — ${methodLabel}`;
    }
    return goodsLabel || methodLabel || undefined;
  }

  resolveProcessPlaceholder(proc: MenuItemProcess): string {
    return this.resolveProcessLabel(proc) || this.translate.instant('menuItem.field.labelPlaceholder');
  }

  onProcLabelBlur(index: number): void {
    const current = [...this.processDraft()];
    const item = current[index];
    if (item && !item.label?.trim()) {
      const autoLabel = this.resolveProcessLabel(item);
      if (autoLabel) {
        current[index] = { ...item, label: autoLabel };
        this.processDraft.set(current);
      }
    }
  }

  private validateProcs(procs: MenuItemProcess[]): boolean {
    for (const proc of procs) {
      if (!proc.processKey?.trim()) {
        this.toastService.error(
          this.translate.instant('menuItem.validation.missingProcessKey')
        );
        return false;
      }
    }

    const set = new Set<string>();
    for (const p of procs) {
      const key = `${p.categoryCode || ''}###${p.method || ''}`;
      if (set.has(key)) {
        this.toastService.error(
          this.translate.instant('menuItem.validation.duplicateCombination')
        );
        return false;
      }
      set.add(key);
    }
    return true;
  }

  private buildPayload(
    raw: ReturnType<typeof this.form.getRawValue>,
    isRoot: boolean,
    procs: MenuItemProcess[]
  ): Partial<MenuItem> {
    const parentCodeVal = raw.parentCode?.trim() ? raw.parentCode.trim() : null;
    const menuCode = (raw.code || '').trim().toUpperCase();
    let resolvedRoute: string | null = null;
    if (!isRoot) {
      if (procs.length > 0) {
        resolvedRoute = processMenuRoute(menuCode);
      } else {
        resolvedRoute = raw.route?.trim() || null;
      }
    }
    const resolvedDocTypeCode =
      !isRoot && procs.length === 0 && raw.docTypeCode?.trim()
        ? raw.docTypeCode.trim()
        : null;

    return {
      ...(this.isEdit && this.editData ? { id: this.editData.id } : {}),
      code: menuCode,
      parentCode: parentCodeVal,
      label: (raw.label || '').trim(),
      moduleCode: raw.moduleCode || 'NHAP_HANG',
      icon: raw.icon ? raw.icon.trim() : null,
      sortOrder:
        raw.sortOrder != null && !Number.isNaN(Number(raw.sortOrder))
          ? Number(raw.sortOrder)
          : MENU_ITEM_DEFAULT_SORT_ORDER,
      permission: raw.permission ? raw.permission.trim() : null,
      docTypeCode: resolvedDocTypeCode,
      route: resolvedRoute,
      status: raw.status != null ? Number(raw.status) : MENU_ITEM_ACTIVE,
      procs: procs.map((p, idx) => ({
        categoryCode: p.categoryCode || undefined,
        method: p.method || undefined,
        processKey: (p.processKey || '').trim(),
        label: (p.label || '').trim() || this.resolveProcessLabel(p) || undefined,
        sortOrder: p.sortOrder || idx + 1,
        status: p.status ?? 1,
      })),
    };
  }

  /**
   * Chuẩn hoá giá trị thứ tự:
   * - Nếu là số âm: giữ nguyên để kích hoạt validation lỗi inline (Validators.min(0)).
   * - Nếu là ký tự chữ / rỗng / không phải số: tự động chuẩn hoá về giá trị mặc định theo tài liệu đặc tả.
   */
  normalizeSortOrder(): void {
    const rawVal: unknown = this.form.get('sortOrder')?.value;
    if (rawVal === null || rawVal === undefined) {
      this.form.get('sortOrder')?.setValue(MENU_ITEM_DEFAULT_SORT_ORDER);
      return;
    }
    let trimmed = '';
    if (typeof rawVal === 'string') {
      trimmed = rawVal.trim();
    } else if (typeof rawVal === 'number' && !Number.isNaN(rawVal)) {
      trimmed = String(rawVal);
    } else {
      this.form.get('sortOrder')?.setValue(MENU_ITEM_DEFAULT_SORT_ORDER);
      return;
    }

    if (trimmed === '') {
      this.form.get('sortOrder')?.setValue(MENU_ITEM_DEFAULT_SORT_ORDER);
      return;
    }

    const num = Number(trimmed);

    // 1. Nếu là số âm: giữ nguyên giá trị để Validator min(0) kích hoạt lỗi inline
    if (!Number.isNaN(num) && num < 0) {
      this.form.get('sortOrder')?.setValue(num);
      this.form.get('sortOrder')?.markAsTouched();
      return;
    }

    // 2. Nếu là chuỗi ký tự chữ hoặc không phải số nguyên không âm: chuẩn hoá về mặc định
    if (Number.isNaN(num) || !/^\d+$/.test(trimmed)) {
      this.form.get('sortOrder')?.setValue(MENU_ITEM_DEFAULT_SORT_ORDER);
      return;
    }

    // 3. Số nguyên không âm hợp lệ
    this.form.get('sortOrder')?.setValue(num);
  }

  handleSubmit(): void {
    if (this.isView) {
      this.handleCancel();
      return;
    }
    this.normalizeSortOrder();
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.focusFirstInvalid();
      return;
    }

    const raw = this.form.getRawValue();
    const isRoot = this.isRootGroup();
    const procs = isRoot ? [] : this.processDraft();

    if (!this.validateBusinessRules(raw, isRoot, procs)) {
      return;
    }

    const payload = this.buildPayload(raw, isRoot, procs);
    this.submitting.set(true);
    const req = this.isEdit ? this.service.update(payload) : this.service.create(payload);

    req.subscribe({
      next: (result) => {
        this.submitting.set(false);
        this.closeImmediately(result ?? payload);
      },
      error: () => {
        this.submitting.set(false);
      },
    });
  }

  private validateBusinessRules(
    raw: ReturnType<typeof this.form.getRawValue>,
    isRoot: boolean,
    procs: MenuItemProcess[]
  ): boolean {
    if (
      raw.parentCode &&
      raw.code &&
      raw.parentCode.trim().toUpperCase() === raw.code.trim().toUpperCase()
    ) {
      this.toastService.error(
        this.translate.instant('menuItem.validation.parentIsSelf')
      );
      return false;
    }

    if (this.isEdit && Number(raw.status) === MENU_ITEM_INACTIVE) {
      const activeChildren = this.childItems().filter(
        (c) => c.status == null || Number(c.status) === MENU_ITEM_ACTIVE
      );
      if (activeChildren.length > 0) {
        const codeList = activeChildren.map((c) => c.code).join(', ');
        this.toastService.error(
          this.translate.instant('menuItem.validation.hasActiveChildren', {
            count: activeChildren.length,
            codes: codeList,
          })
        );
        const hostEl = this.host.nativeElement as HTMLElement;
        hostEl.querySelector<HTMLElement>('#menu-status')?.focus();
        return false;
      }
    }

    if (!isRoot) {
      return this.validateNonRootRules(raw, procs);
    }

    return true;
  }

  private validateNonRootRules(
    raw: ReturnType<typeof this.form.getRawValue>,
    procs: MenuItemProcess[]
  ): boolean {
    if (raw.docTypeCode && procs.length > 0) {
      this.toastService.error(
        this.translate.instant('menuItem.validation.openBothForbidden')
      );
      return false;
    }
    if (procs.length > 0 && !this.validateProcs(procs)) {
      return false;
    }
    const routeVal = raw.route?.trim();
    if (procs.length === 0 && routeVal && this.isDuplicateRoute(routeVal, raw.code || '')) {
      this.toastService.error(
        this.translate.instant('menuItem.validation.routeDuplicate')
      );
      const hostEl = this.host.nativeElement as HTMLElement;
      hostEl.querySelector<HTMLElement>('#menu-route')?.focus();
      return false;
    }
    return true;
  }

  /** Đưa con trỏ và cuộn tới trường lỗi đầu tiên trên form khi submit thất bại */
  private focusFirstInvalid(): void {
    const fieldOrder = [
      'code',
      'parentCode',
      'label',
      'moduleCode',
      'icon',
      'sortOrder',
      'permission',
      'status',
      'docTypeCode',
      'route',
    ];
    const invalidKey = fieldOrder.find((key) => {
      const ctrl = this.form.get(key);
      return ctrl?.invalid && !ctrl.disabled;
    });

    setTimeout(() => {
      const hostEl = this.host.nativeElement as HTMLElement;
      let target: HTMLElement | null = null;
      if (invalidKey) {
        target =
          hostEl.querySelector<HTMLElement>(`[formcontrolname="${invalidKey}"]`) ??
          hostEl.querySelector<HTMLElement>(`#menu-${invalidKey}`);
      }

      target ??= hostEl.querySelector<HTMLElement>(
        'input.ng-invalid:not([disabled]), textarea.ng-invalid:not([disabled]), .ng-invalid [role="combobox"], .ng-invalid input:not([disabled])',
      );

      if (target) {
        const focusable = target.matches(
          'input, textarea, select, button, [tabindex="0"], [role="combobox"]'
        )
          ? target
          : target.querySelector<HTMLElement>(
              'input:not([disabled]), textarea:not([disabled]), select:not([disabled]), button:not([disabled]), [role="combobox"], [tabindex="0"]:not([disabled]), .p-select-label'
            );
        const el = focusable ?? target;
        el.focus();
        el.scrollIntoView({ behavior: 'smooth', block: 'center' });
      }
    }, 0);
  }

  handleCancel(): void {
    this.dialogRef.close(false);
  }
}

/** Thêm giá trị đang lưu vào đầu danh sách nếu danh mục không còn nó. */
function withCurrent(opts: ProcessOption[], current?: string | null): ProcessOption[] {
  if (!current || opts.some((o) => o.value === current)) {
    return opts;
  }
  return [{ value: current, label: `${current} (không còn trong danh sách)` }, ...opts];
}
