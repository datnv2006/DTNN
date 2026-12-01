import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  ElementRef,
  EventEmitter,
  HostListener,
  Input,
  inject,
  type OnChanges,
  type OnInit,
  Output,
  type SimpleChanges,
  signal,
  type TemplateRef,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators, type ValidatorFn } from '@angular/forms';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmInputText,
  CmmMultiselectComponent,
  CmmTextareaDirective,
  CmmTextDirective,
  CmmTreeSelectComponent,
  type ColumnDefinition,
  CommonDialogService,
  ToastService,
  ValidationDirective,
  ValidationErrorComponent,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { formatDate, fromApiDate, toApiDate, toApiDateTime } from '@utils/format-date';
import { catchError, forkJoin, map, of, startWith, Subject, switchMap } from 'rxjs';
import { CurrentUserService } from '@core/services/current-user.service';
import { StockCardPageHeaderComponent } from '../../components/stock-card-page-header/stock-card-page-header.component';
import { getStockCardApprovalStatusLabel } from '../../constants/stock-card-common.const';
import { ApprovalStatusBadgeDirective } from '../../../shared/directives/approval-status-badge.directive';
import type { StockCardOption } from '../../dto/stock-card-common.dto';
import { StockCardOptionService, type WarehouseTreeNode } from '../../services/stock-card-option.service';
import {
  expandPathTo,
  findLocationNode,
  type LocationNode,
} from '@features/quality/preservation-book/constants/preservation-location.util';
import {
  applyLocationSelectRule,
  closeLocationPanel,
  buildStorageLocationTree,
  locationPathLabel,
  pickedLocationParent,
  STORAGE_LOCATION_PANEL_CLASS,
} from '../../../shared/utils/storage-location.util';
import { isBinCardLocationLevel } from '../../../bin-card/utils/bin-card-location.util';
import { StockCardWarehouseTreeIndex, STOCK_CARD_WH_LEVEL } from '../../utils/warehouse-tree.util';
import { StockCardPrintDialogComponent } from '../../components/stock-card-print-dialog/stock-card-print-dialog.component';
import {
  StockCardSubmitDialogComponent,
  type StockCardSubmitResult,
} from '../../components/stock-card-submit-dialog/stock-card-submit-dialog.component';
import {
  STOCK_CARD_FALLBACK_UOM,
  STOCK_CARD_LABEL,
  STOCK_CARD_MAX_LENGTH,
  STOCK_CARD_PERMISSION,
} from '../../constants/stock-card.const';
import type {
  StockCardFormData,
  StockCardPrintData,
  StockCardRecord,
  StockCardRequest,
  StockCardSavedResult,
  StockLedgerLine,
} from '../../dto/stock-card.dto';
import { StockCardService } from '../../services/stock-card.service';
import { formatDateTimeMinute, formatQty } from '../../utils/stock-card.util';
import { APPROVAL_STATUS, SIGN_SUBMIT_MODE, STORAGE_DIALOG_WIDTH } from '../../../shared/constants/storage.const';
import { STOCK_CARD_LINE_COLUMNS } from './stock-card-detail.const';

/**
 * TRANG chi tiết **Thẻ kiểm kê** (prototype `#viewForm`) — thêm / sửa / xem.
 *
 * Vị trí kho là MỘT ô cây "Đơn vị / vị trí lưu kho" (đúng the-kiem-ke.md): Điểm kho khóa theo user đăng nhập — cây
 * chỉ còn nhánh Điểm kho đó (không xác định được thì cây đủ theo phân quyền dữ liệu); chọn Ngăn hoặc Lô, Lô
 * không bắt buộc (bỏ trống = kiểm kê cả ngăn); ô trống ban đầu, không tự chọn. Đổi vị trí thì nạp lại Đơn giá.
 * Chi cục / Điểm kho / Nhà kho / Ngăn / Lô suy từ nút đã chọn (dùng khi in văn bản).
 *
 * Cây cho chọn nút Ở MỌI CẤP (như prototype và Thẻ kho); bấm nút cha thì giữ panel mở, bấm nút lá mới đóng. Chọn chưa
 * tới Ngăn thì không chặn tại ô — chỉ chặn lúc Lưu bằng lỗi inline (`locationDepthValidator`) và ô Đơn giá chưa nạp,
 * kéo theo Bảng chi tiết rỗng.
 *
 * Lệch prototype, CỐ Ý:
 * 1. **Ngày lập thẻ** do backend set lúc tạo, sửa không đổi (prototype ghi đè mỗi lần lưu).
 * 2. Luồng duyệt (Gửi duyệt / Lưu và gửi duyệt / Phê duyệt / Từ chối / Hủy) — nút bấm ở đây, popup +
 *    gọi API nằm ở `StockCardFacade` (component chỉ emit request kèm bản ghi, facade quyết định mở
 *    popup nào và gọi endpoint nào — cùng cách `deleteRequested` đã có).
 *
 * Bảng chi tiết do hệ thống sinh: hàng tồn tại Ngăn/Lô + các Đơn giá đã chọn (1 thẻ = 1 hàng × 1 hoặc nhiều đơn
 * giá, mỗi đơn giá một dòng) thuộc Loại hàng đang chọn ở màn danh sách; người dùng chỉ nhập Số lượng tồn (thực tế
 * kiểm kê). Backend tự lấy lại danh sách hàng + tồn hệ thống khi lưu.
 */
@Component({
  selector: 'dtnn-stock-card-detail',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmInputText,
    CmmMultiselectComponent,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CmmTextareaDirective,
    ApprovalStatusBadgeDirective,
    ValidationDirective,
    ValidationErrorComponent,
    CmmTreeSelectComponent,
    CDTNNTableModule,
    StockCardPageHeaderComponent,
  ],
  templateUrl: './stock-card-detail.component.html',
  styleUrl: './stock-card-detail.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StockCardDetailComponent implements OnInit, OnChanges {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(StockCardService);
  private readonly optionService = inject(StockCardOptionService);
  private readonly currentUserService = inject(CurrentUserService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly toastService = inject(ToastService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  /** Ghi vào signal để `computed` theo kịp khi facade đổi chế độ (lưu xong → xem, Xem → Chỉnh sửa). */
  @Input({ required: true }) set data(value: StockCardFormData) {
    this.dataSig.set(value);
  }
  get data(): StockCardFormData {
    return this.dataSig();
  }
  private readonly dataSig = signal<StockCardFormData>({ mode: 'add', goodsCategoryId: null, flow: 'BULK' });

  @Output() readonly saved = new EventEmitter<StockCardSavedResult>();
  @Output() readonly cancelled = new EventEmitter<void>();
  @Output() readonly editRequested = new EventEmitter<void>();
  @Output() readonly deleteRequested = new EventEmitter<StockCardRecord>();
  @Output() readonly submitRequested = new EventEmitter<StockCardRecord>();
  @Output() readonly approveRequested = new EventEmitter<StockCardRecord>();
  @Output() readonly rejectRequested = new EventEmitter<StockCardRecord>();
  @Output() readonly cancelApprovedRequested = new EventEmitter<StockCardRecord>();

  @ViewChild('uomColTemplate', { static: true }) uomColTemplate!: TemplateRef<unknown>;
  @ViewChild('unitPriceColTemplate', { static: true }) unitPriceColTemplate!: TemplateRef<unknown>;
  @ViewChild('qtyColTemplate', { static: true }) qtyColTemplate!: TemplateRef<unknown>;
  @ViewChild('actualQtyColTemplate', { static: true }) actualQtyColTemplate!: TemplateRef<unknown>;
  @ViewChild('actualQtyHeaderTemplate', { static: true }) actualQtyHeaderTemplate!: TemplateRef<unknown>;

  readonly label = STOCK_CARD_LABEL;
  readonly maxLength = STOCK_CARD_MAX_LENGTH;
  readonly formatQty = formatQty;
  lineColumns: ColumnDefinition[][] = [];

  readonly record = signal<StockCardRecord | null>(null);
  readonly lines = signal<StockLedgerLine[]>([]);
  readonly linesLoading = signal(false);
  readonly submitting = signal(false);
  /** Đổi Ngăn/Lô → nạp lại ô Đơn giá. `switchMap` bỏ kết quả cũ còn đang tải. */
  private readonly priceRequest$ = new Subject<void>();
  /** Đổi Đơn giá / Thời điểm kiểm kê (hoặc ô Đơn giá vừa nạp) → nạp lại Bảng chi tiết. */
  private readonly stockRequest$ = new Subject<void>();
  /**
   * Bật lúc mở Sửa, tắt khi ô Đơn giá nạp xong lần đầu. Chỉ khi đó mới báo nếu Đơn giá đã lưu không còn
   * hàng tồn (bị bỏ chọn và Bảng chi tiết bị xóa); đổi Ngăn/Lô/Thời điểm thì người dùng tự thấy ô đổi.
   */
  private warnIfSavedPriceGone = false;
  /**
   * Số thực tế đã nhập, khóa theo Mã số hàng + Đơn giá (`lineKey`). Tách khỏi `lines` vì đổi Điểm kho / Nhà kho /
   * Ngăn làm bảng rỗng tạm thời (cấp dưới bị xóa) — đọc lại từ `lines` thì số mất, trái spec the-kiem-ke.md
   * (số đã nhập được giữ cho mặt hàng còn trong danh sách, khớp theo Mã số). Thêm Đơn giá vào khóa vì cùng Mã số
   * ở hai đơn giá là hai dòng.
   */
  private readonly enteredQty = new Map<string, number | null>();

  readonly priceOptions = signal<StockCardOption<number>[]>([]);
  readonly uomOptions = signal<StockCardOption[]>([]);

  /** Cây "Đơn vị / vị trí lưu kho" và nút đang chọn (cmm-treeselect giữ cả nút, form chỉ giữ id). */
  readonly locationNodes = signal<LocationNode[]>([]);
  readonly locationNode = signal<LocationNode | null>(null);
  /** Nhãn trên ô = đường dẫn đầy đủ (prototype) — nút cây chỉ mang tên ngắn nên ô không tự hiện được. */
  readonly locationPath = computed(() => locationPathLabel(this.locationNodes(), this.locationNode()?.data?.id));
  readonly locationPanelClass = STORAGE_LOCATION_PANEL_CLASS;

  private roots: WarehouseTreeNode[] = [];
  /** Điểm kho của người đăng nhập — null: chưa xác định được, cây hiện đủ Điểm kho theo phân quyền dữ liệu. */
  private lockedSiteId: number | null = null;
  private tree = new StockCardWarehouseTreeIndex([]);
  private readonly treeVersion = signal(0);

  /**
   * Nút đã chọn còn ở cấp trên Ngăn (Điểm kho / Nhà kho…) — chưa đủ để lưu thẻ. Cấp tra theo cây; chưa tra được
   * (cây chưa về lúc mở thẻ cũ) thì KHÔNG coi là nông, tránh xoá nhầm Đơn giá đã lưu — backend vẫn chặn ở `validateCommon`.
   */
  private isLocationTooShallow(id: number | null | undefined): boolean {
    const level = id == null ? null : findLocationNode(this.locationNodes(), id)?.data?.level;
    return level != null && !isBinCardLocationLevel(level);
  }

  private readonly locationDepthValidator: ValidatorFn = (control) =>
    this.isLocationTooShallow(control.value as number | null) ? { locationTooShallow: true } : null;

  readonly form = this.fb.group({
    cutoffTime: [null as Date | null, Validators.required],
    /**
     * Nút kho kiểm kê: Lô, hoặc Ngăn khi bỏ trống Lô (bỏ trống Lô = kiểm kê cả ngăn, gộp mọi lô). Cây không phải
     * ControlValueAccessor nên id nằm ở đây, nút cây ở `locationNode`.
     * Nút cấp trên Ngăn vẫn gán được vào đây nhưng làm form không hợp lệ.
     */
    warehouseId: [null as number | null, [Validators.required, this.locationDepthValidator]],
    /** Chọn 1 hoặc nhiều đơn giá — `Validators.required` coi mảng rỗng là chưa nhập. */
    unitPrices: [[] as number[], Validators.required],
    description: ['', Validators.maxLength(STOCK_CARD_MAX_LENGTH.description)],
  });

  private readonly warehouseId = toSignal(
    this.form.controls.warehouseId.valueChanges.pipe(startWith(this.form.controls.warehouseId.value)),
  );

  readonly isView = computed(() => this.dataSig().mode === 'view');
  readonly approvalStatus = computed(() => this.record()?.approvalStatus ?? APPROVAL_STATUS.DRAFT);
  readonly canEditRecord = computed(() => !!this.record()?.id && STOCK_CARD_PERMISSION.canEdit(this.approvalStatus()));
  readonly canDeleteRecord = computed(
    () => !!this.record()?.id && STOCK_CARD_PERMISSION.canDelete(this.approvalStatus()),
  );
  readonly canSubmitRecord = computed(
    () => !!this.record()?.id && STOCK_CARD_PERMISSION.canSubmit(this.approvalStatus()),
  );
  readonly isPendingRecord = computed(() => STOCK_CARD_PERMISSION.isPending(this.approvalStatus()));
  readonly canCancelRecord = computed(() =>
    STOCK_CARD_PERMISSION.canCancel(this.approvalStatus(), this.record()?.cancellable),
  );

  /** Chi cục = tổ tiên cấp BRANCH của nút kho đang chọn. */
  readonly branchName = computed(() => {
    this.treeVersion();
    return this.tree.ancestorName(this.warehouseId(), STOCK_CARD_WH_LEVEL.BRANCH) || this.record()?.branchName || '';
  });

  /** Ngày lập thẻ: bản ghi đã có thì lấy của nó, thêm mới hiển thị hôm nay (backend set khi lưu). */
  readonly cardDate = computed(() => formatDate(this.record()?.cardDate ?? toApiDate(new Date()), false));

  readonly title = computed(() => {
    const record = this.record();
    return record?.id ? `${this.label.title} ${formatDateTimeMinute(record.cutoffTime)}` : this.label.addTitle;
  });

  readonly approvalLabel = computed(() => getStockCardApprovalStatusLabel(this.approvalStatus()));

  ngOnInit(): void {
    this.lineColumns = STOCK_CARD_LINE_COLUMNS({
      uom: this.uomColTemplate,
      unitPrice: this.unitPriceColTemplate,
      qty: this.qtyColTemplate,
      actualQty: this.actualQtyColTemplate,
      actualQtyHeader: this.actualQtyHeaderTemplate,
    });
    this.setupCascade();
    this.setupStockSource();
    this.loadOptions();
    this.applyData();
  }

  /** Cùng một instance đi qua add → view → edit: áp lại bản ghi + khóa/mở form mỗi lần đổi. */
  ngOnChanges(changes: SimpleChanges): void {
    if (changes['data'] && !changes['data'].firstChange) {
      this.applyData();
    }
  }

  private applyData(): void {
    const editData = this.data?.editData;
    if (editData?.id) {
      this.applyRecord(editData);
      // Tải lại bản mới nhất — dòng ở danh sách có thể đã cũ.
      this.service
        .getById(editData.id)
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe({ next: (record) => this.applyRecord(record) });
    } else {
      this.form.patchValue({ cutoffTime: new Date() }, { emitEvent: false });
      this.priceOptions.set([]);
      this.enteredQty.clear();
      this.lines.set([]);
    }
    if (this.isView()) {
      this.form.disable({ emitEvent: false });
    } else {
      this.form.enable({ emitEvent: false });
    }
  }

  // ----- Nguồn dữ liệu ------------------------------------------------------------------------

  private loadOptions(): void {
    // Điểm kho theo user đăng nhập: kho chính phụ trách (`/auth/me`) → tổ tiên cấp Điểm kho. Không xác định được
    // (user gắn kho cấp Chi cục, hoặc không lấy được hồ sơ) thì rơi về cách cũ: chỉ thấy 1 điểm kho thì khóa.
    forkJoin({
      roots: this.optionService.warehouseTree(),
      user: this.currentUserService.load().pipe(catchError(() => of(null))),
    })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: ({ roots, user }) => {
          this.roots = roots;
          this.tree = new StockCardWarehouseTreeIndex(roots);
          this.treeVersion.update((v) => v + 1);
          const sites = this.tree.optionsByLevel(STOCK_CARD_WH_LEVEL.SITE);
          const userSiteId = this.tree.ancestorId(user?.warehouseId, STOCK_CARD_WH_LEVEL.SITE);
          const userSiteVisible = userSiteId != null && sites.some((site) => site.value === userSiteId);
          if (userSiteVisible) {
            this.lockedSiteId = userSiteId;
          } else if (sites.length === 1) {
            this.lockedSiteId = sites[0].value;
          }
          this.rebuildLocationTree();
        },
        error: () => this.locationNodes.set([]),
      });

    this.service
      .uomOptions()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (options) => this.uomOptions.set(options.length ? options : STOCK_CARD_FALLBACK_UOM[this.data.flow]),
        error: () => this.uomOptions.set(STOCK_CARD_FALLBACK_UOM[this.data.flow]),
      });
  }

  /**
   * Đổi vị trí kho → nạp lại Đơn giá (và kéo theo Bảng chi tiết); đổi Đơn giá hoặc Thời điểm kiểm kê → nạp lại
   * Bảng chi tiết. Ô vị trí trống ban đầu; Đơn giá mặc định chọn TẤT CẢ đơn giá đang tồn khi nạp xong (prototype
   * `setDonGiaSelect`).
   */
  private setupCascade(): void {
    const { cutoffTime, warehouseId, unitPrices } = this.form.controls;
    warehouseId.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.priceRequest$.next());
    unitPrices.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.stockRequest$.next());
    // Tồn tính theo phiếu đã duyệt đến Thời điểm kiểm kê nên đổi Thời điểm chỉ nạp lại Bảng chi tiết; danh sách
    // Đơn giá chỉ phụ thuộc Ngăn/Lô (the-kiem-ke.md: Đơn giá "đang có tồn tại Ngăn/Lô đã chọn")
    cutoffTime.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(() => this.stockRequest$.next());
  }

  /** Ô Đơn giá = đơn giá đang có tồn tại Ngăn/Lô; Bảng chi tiết = hàng tồn theo Ngăn/Lô + Đơn giá. */
  private setupStockSource(): void {
    this.priceRequest$
      .pipe(
        switchMap(() => {
          const warehouseId = this.locationId();
          const goodsCategoryId = this.goodsCategoryId();
          // Chưa tới Ngăn thì không nạp: Đơn giá là "đơn giá đang có tồn tại Ngăn/Lô đã chọn" (the-kiem-ke.md), mà
          // backend lọc theo cả cây con nên gọi với Nhà kho sẽ ra giá lẫn nhiều ngăn. Danh sách rỗng kéo theo
          // `unitPrices` về rỗng và Bảng chi tiết rỗng — cùng đường với lúc chưa chọn vị trí.
          if (warehouseId == null || goodsCategoryId == null || this.isLocationTooShallow(warehouseId)) {
            return of<number[]>([]);
          }
          return this.service.lotPrices(warehouseId, goodsCategoryId).pipe(catchError(() => of<number[]>([])));
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((prices) => {
        this.priceOptions.set(prices.map((price) => ({ value: price, label: formatQty(price) })));
        const { unitPrices } = this.form.controls;
        const warn = this.warnIfSavedPriceGone;
        this.warnIfSavedPriceGone = false;
        // Prototype `setDonGiaSelect`: giữ các giá đang chọn còn tồn; không còn giá nào thì chọn tất cả
        const selected = unitPrices.value ?? [];
        const kept = selected.filter((price) => prices.includes(price));
        const gone = selected.filter((price) => !prices.includes(price));
        if (warn && gone.length) {
          this.toastService.warn(this.label.savedPriceGone.replace('{price}', gone.map(formatQty).join(', ')));
        }
        unitPrices.setValue(kept.length ? kept : [...prices], { emitEvent: false });
        this.stockRequest$.next();
      });

    this.stockRequest$
      .pipe(
        switchMap(() => {
          const warehouseId = this.locationId();
          const goodsCategoryId = this.goodsCategoryId();
          const unitPrices = this.form.controls.unitPrices.value ?? [];
          const cutoffTime = this.cutoffTimeParam();
          if (warehouseId == null || goodsCategoryId == null || !unitPrices.length || cutoffTime == null) {
            return of<StockLedgerLine[]>([]);
          }
          this.linesLoading.set(true);
          return this.service
            .lotStock(warehouseId, goodsCategoryId, unitPrices, cutoffTime)
            .pipe(catchError(() => of<StockLedgerLine[]>([])));
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((rows) => {
        this.linesLoading.set(false);
        // Spec: giữ số thực tế đã nhập cho mặt hàng còn trong danh sách, khớp theo Mã số (+ Đơn giá)
        this.lines.set(
          rows.map((row) => ({ ...row, rowKey: lineKey(row), actualQty: this.enteredQty.get(lineKey(row)) ?? null })),
        );
      });
  }

  /**
   * Thời điểm kiểm kê (ngày + giờ) cho query string — so với thời điểm DUYỆT của phiếu. Bỏ phần múi giờ của
   * `toApiDateTime` (`+07:00`): dấu `+` trên query string bị đọc thành dấu cách.
   */
  private cutoffTimeParam(): string | null {
    return toApiDateTime(this.form.controls.cutoffTime.value)?.slice(0, 19) ?? null;
  }

  /** Nút kho kiểm kê: Lô, bỏ trống Lô thì là Ngăn. */
  private locationId(): number | null {
    return this.form.getRawValue().warehouseId;
  }

  /** Loại hàng của thẻ: bản ghi đã lưu thì theo nó, thêm mới theo loại đang chọn ở màn danh sách. */
  private goodsCategoryId(): number | null {
    return this.record()?.goodsCategoryId ?? this.data.goodsCategoryId;
  }

  /**
   * Dựng lại cây vị trí từ cây kho đang có và hiện lại nút đã lưu. Cây có thể về SAU `applyRecord` nên gọi ở cả
   * hai chỗ. Thẻ đã lưu nằm ngoài Điểm kho của user (vd user đổi đơn vị) thì dùng cây đủ — vẫn hiện được vị trí cũ.
   */
  private rebuildLocationTree(): void {
    const savedId = this.form.getRawValue().warehouseId;
    let nodes = buildStorageLocationTree(this.roots, this.lockedSiteId);
    if (savedId != null && findLocationNode(nodes, savedId) == null) {
      nodes = buildStorageLocationTree(this.roots, null);
    }
    applyLocationSelectRule(nodes);
    expandPathTo(nodes, savedId);
    this.locationNodes.set(nodes);
    this.locationNode.set(findLocationNode(nodes, savedId));
  }

  /**
   * Chọn trên cây — như prototype (`kho-tree-select.js`): nút ở MỌI cấp đều chọn được (`applyLocationSelectRule`). Nút
   * LÁ do PrimeNG chọn rồi đóng panel; nút CHA do `handleLocationParentClick` chọn, bung cấp con và giữ panel mở. Nút
   * cấp trên Ngăn không báo lỗi ngay tại ô (chưa `touched`) — lỗi inline chỉ hiện khi bấm Lưu (`markAllAsTouched`).
   */
  handleLocationSelect(node: LocationNode | null | undefined): void {
    const id = node?.data?.id ?? null;
    const { warehouseId } = this.form.controls;
    warehouseId.setValue(id);
    this.locationNode.set(id == null ? null : (node ?? null));
    if (this.isLocationTooShallow(id)) {
      warehouseId.markAsUntouched();
    } else {
      warehouseId.markAsTouched();
    }
  }

  /** Nút "Bỏ chọn" ở chân panel (prototype): bỏ chọn rồi đóng panel. */
  handleLocationClear(): void {
    this.handleLocationSelect(null);
    closeLocationPanel(this.host.nativeElement);
  }

  /** Bấm TÊN nút cha: nhận làm giá trị, bung cấp con, giữ panel mở (PrimeNG bỏ qua nút cha `selectable: false`). */
  @HostListener('document:click', ['$event'])
  handleLocationParentClick(event: MouseEvent): void {
    const parent = pickedLocationParent(event, this.locationNodes());
    if (parent) {
      this.handleLocationSelect(parent);
    }
  }

  private applyRecord(record: StockCardRecord): void {
    this.record.set(record);
    this.form.patchValue(
      {
        cutoffTime: fromApiDate(record.cutoffTime),
        warehouseId: record.warehouseId ?? record.lotId ?? record.compartmentId ?? null,
        unitPrices: savedPrices(record),
        description: record.description ?? '',
      },
      { emitEvent: false },
    );
    this.lines.set((record.lines ?? []).map((line) => ({ ...line, rowKey: lineKey(line) })));
    this.enteredQty.clear();
    for (const line of record.lines ?? []) {
      this.enteredQty.set(lineKey(line), line.actualQty ?? null);
    }
    this.rebuildLocationTree();
    // Số hệ thống không lưu cứng: backend tính lại mỗi lần đọc nên Xem cũng thấy tồn hiện tại. Sửa: nạp lại
    // tồn từ nguồn Bảng chi tiết; số thực tế đã nhập được giữ theo Mã số.
    if (this.isView()) {
      this.priceOptions.set(savedPrices(record).map((price) => ({ value: price, label: formatQty(price) })));
    } else {
      this.warnIfSavedPriceGone = true;
      this.priceRequest$.next();
    }
  }

  // ----- Bảng chi tiết -------------------------------------------------------------------------

  /**
   * Ghi thẳng vào dòng đang nhập, KHÔNG tạo lại mảng `lines`: `cdtnn-table` nhận `lines()` làm nguồn, đổi
   * tham chiếu mỗi lần gõ là bảng dựng lại hàng. `handleSave` đọc `lines()` nên vẫn thấy giá trị mới.
   */
  handleActualQtyChange(row: StockLedgerLine, value: string): void {
    const actualQty = value === '' ? null : Number(value);
    row.actualQty = actualQty;
    this.enteredQty.set(lineKey(row), actualQty);
  }

  /** Nội dung bảng rỗng; trả khóa dịch hoặc câu chữ sẵn, template cho qua `translate`. Giá trị form không phải signal nên là hàm, không phải `computed`. */
  linesEmptyMessage(): string {
    if (this.isView()) {
      return 'EMPTY_RECORD';
    }
    const { warehouseId, unitPrices } = this.form.controls;
    return warehouseId.value == null || !unitPrices.value?.length ? this.label.selectPriceFirst : this.label.noLotStock;
  }

  uomLabel(value?: string | null): string {
    return this.uomOptions().find((option) => option.value === value)?.label ?? value ?? '';
  }

  // ----- Hành động ----------------------------------------------------------------------------

  handleCancel(): void {
    this.cancelled.emit();
  }

  handleEdit(): void {
    this.editRequested.emit();
  }

  handleDelete(): void {
    const current = this.record();
    if (current?.id) {
      this.deleteRequested.emit(current);
    }
  }

  handleSubmit(): void {
    const current = this.record();
    if (current) {
      this.submitRequested.emit(current);
    }
  }

  handleApprove(): void {
    const current = this.record();
    if (current) {
      this.approveRequested.emit(current);
    }
  }

  handleReject(): void {
    const current = this.record();
    if (current) {
      this.rejectRequested.emit(current);
    }
  }

  handleCancelApproved(): void {
    const current = this.record();
    if (current) {
      this.cancelApprovedRequested.emit(current);
    }
  }

  /** Bản đang lưu dùng dữ liệu đã lưu; đang thêm/sửa dùng nội dung form hiện tại. */
  handlePreview(): void {
    const raw = this.form.getRawValue();
    const record = this.record();
    // Tên từng cấp suy từ nút kho đang chọn; cây chưa nạp thì dùng tên đã lưu — chỉ khi chưa đổi vị trí.
    const nameAt = (level: string, fallback?: string | null): string =>
      this.tree.ancestorName(raw.warehouseId, level) ||
      (raw.warehouseId != null && raw.warehouseId === record?.warehouseId ? (fallback ?? '') : '');
    const data: StockCardPrintData = this.isView()
      ? {
          branchName: record?.branchName ?? '',
          siteName: record?.siteName ?? '',
          buildingName: record?.buildingName ?? '',
          compartmentName: record?.compartmentName ?? '',
          lotName: record?.lotName ?? '',
          budgetRelCode: record?.budgetRelCode ?? null,
          cutoffTime: record?.cutoffTime ?? null,
          cardDate: record?.cardDate ?? null,
          description: record?.description ?? null,
          // Cùng cách với nhánh form đang nhập bên dưới: in tên ĐVT chứ không in mã
          lines: (record?.lines ?? []).map((line) => ({ ...line, uom: this.uomLabel(line.uom) })),
        }
      : {
          branchName: this.branchName(),
          siteName: nameAt(STOCK_CARD_WH_LEVEL.SITE, record?.siteName),
          buildingName: nameAt(STOCK_CARD_WH_LEVEL.BUILDING, record?.buildingName),
          compartmentName: nameAt(STOCK_CARD_WH_LEVEL.COMPARTMENT, record?.compartmentName),
          lotName: nameAt(STOCK_CARD_WH_LEVEL.LOT, record?.lotName),
          budgetRelCode: record?.budgetRelCode ?? null,
          cutoffTime: toApiDateTime(raw.cutoffTime),
          cardDate: record?.cardDate ?? toApiDate(new Date()),
          description: raw.description ?? null,
          lines: this.lines().map((line) => ({ ...line, uom: this.uomLabel(line.uom) })),
        };
    this.dialogService.openDialog(StockCardPrintDialogComponent, data, { width: STORAGE_DIALOG_WIDTH.STOCK_CARD_PRINT }).subscribe();
  }

  /**
   * `submitAfterSave` = true khi bấm "Lưu và gửi duyệt": theo spec (the-kiem-ke.md:163) chọn hình thức
   * trình ký TRƯỚC rồi mới lưu. Bấm Hủy popup thì không lưu gì; chọn xong thì lưu + gửi duyệt cùng lúc (xem persist).
   */
  handleSave(submitAfterSave = false): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    // Thẻ không có dòng thì không suy được Loại hàng — backend cũng chặn, báo sớm ở đây
    const lines = this.lines();
    if (!lines.length) {
      this.toastService.error(this.label.noLotStock);
      return;
    }
    const missing = lines.findIndex((line) => line.actualQty == null || Number.isNaN(line.actualQty));
    if (missing >= 0) {
      this.toastService.error(this.label.lineActualRequired.replace('{index}', String(missing + 1)));
      return;
    }
    const negative = lines.findIndex((line) => (line.actualQty ?? 0) < 0);
    if (negative >= 0) {
      this.toastService.error(this.label.lineActualNegative.replace('{index}', String(negative + 1)));
      return;
    }

    const raw = this.form.getRawValue();
    const payload: StockCardRequest = {
      stockCardId: this.record()?.id ?? null,
      goodsCategoryId: this.goodsCategoryId(),
      cutoffTime: toApiDateTime(raw.cutoffTime),
      warehouseId: this.locationId(),
      unitPrices: raw.unitPrices ?? [],
      description: raw.description ?? null,
      lines: lines.map((line) => ({
        goodsId: line.goodsId ?? null,
        unitPrice: line.unitPrice ?? null,
        actualQty: line.actualQty,
      })),
    };

    if (!submitAfterSave) {
      this.persist(payload);
      return;
    }
    this.dialogService
      .openDialog(StockCardSubmitDialogComponent, {}, { width: STORAGE_DIALOG_WIDTH.SUBMIT })
      .subscribe((value) => {
        const submit = value as StockCardSubmitResult | null;
        if (submit) {
          this.persist(payload, submit);
        }
      });
  }

  /**
   * Tạo / cập nhật thẻ. Có `submit` ("Lưu và gửi duyệt"): trình ký ngoài thì upload văn bản TRƯỚC (lấy
   * `documentId`), rồi gửi MỘT request lưu kèm hình thức trình ký — backend lưu + gửi duyệt cùng transaction,
   * lỗi gửi duyệt thì thẻ không được lưu. Upload lỗi thì chưa lưu gì.
   */
  private persist(payload: StockCardRequest, submit?: StockCardSubmitResult): void {
    this.submitting.set(true);
    const documentIds$ =
      submit?.signSubmitMode === SIGN_SUBMIT_MODE.EXTERNAL && submit.file
        ? this.service.uploadApprovalDocument(submit.file).pipe(map((documentId) => [documentId]))
        : of<number[] | null>(null);
    const savedMode = payload.stockCardId ? 'edit' : 'add';
    documentIds$
      .pipe(
        switchMap((documentIds) => {
          const body: StockCardRequest = submit
            ? {
                ...payload,
                submit: {
                  signSubmitMode: submit.signSubmitMode,
                  extApprovalNo: submit.extApprovalNo ?? null,
                  extApprovalDate: submit.extApprovalDate ?? null,
                  documentIds,
                },
              }
            : payload;
          return body.stockCardId ? this.service.update(body) : this.service.create(body);
        }),
      )
      .subscribe({
      next: (saved) => {
        this.submitting.set(false);
        this.saved.emit({ record: saved, savedMode, submitted: !!submit, signSubmitMode: submit?.signSubmitMode });
      },
      // AppInterceptor đã hiện toast lỗi từ backend.
      error: () => this.submitting.set(false),
    });
  }
}

/** Khóa một dòng Bảng chi tiết = Mã số + Đơn giá — cùng mặt hàng ở hai đơn giá là hai dòng. */
const lineKey = (line: Pick<StockLedgerLine, 'goodsCode' | 'unitPrice'>): string =>
  `${line.goodsCode}|${line.unitPrice ?? ''}`;

/** Đơn giá đã lưu của thẻ; bản ghi cũ chưa có `unitPrices` thì lấy `unitPrice`. */
const savedPrices = (record: StockCardRecord): number[] =>
  record.unitPrices?.length ? [...record.unitPrices] : record.unitPrice == null ? [] : [record.unitPrice];
