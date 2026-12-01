import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  ElementRef,
  EventEmitter,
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
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmInputText,
  CmmTextareaDirective,
  CmmTextDirective,
  CmmTreeSelectComponent,
  type ColumnDefinition,
  CommonDialogService,
} from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';
import { formatDate, toApiDate } from '@utils/format-date';
import { catchError, forkJoin, of, startWith } from 'rxjs';
import { CurrentUserService } from '@core/services/current-user.service';
import { BinCardPageHeaderComponent } from '../../components/bin-card-page-header/bin-card-page-header.component';
import { getBinCardApprovalStatusLabel } from '../../constants/bin-card-common.const';
import { ApprovalStatusBadgeDirective } from '../../../shared/directives/approval-status-badge.directive';
import {
  APPROVAL_STATUS,
  STORAGE_DIALOG_WIDTH,
  VOUCHER_DIRECTION,
} from '../../../shared/constants/storage.const';
import type { BinCardOption } from '../../dto/bin-card-common.dto';
import { BinCardOptionService, type WarehouseTreeNode } from '../../services/bin-card-option.service';
import {
  expandPathTo,
  findLocationNode,
  type LocationNode,
} from '@features/quality/preservation-book/constants/preservation-location.util';
import {
  buildStorageLocationTree,
  locationPathLabel,
  STORAGE_LOCATION_PANEL_CLASS,
} from '../../../shared/utils/storage-location.util';
import { BinCardWarehouseTreeIndex, BIN_CARD_WH_LEVEL } from '../../utils/warehouse-tree.util';
import { formatQty } from '../../../stock-card/utils/stock-card.util';
import { BinCardPrintDialogComponent } from '../../components/bin-card-print-dialog/bin-card-print-dialog.component';
import {
  BinCardSubmitDialogComponent,
  type BinCardSubmitResult,
} from '../../components/bin-card-submit-dialog/bin-card-submit-dialog.component';
import {
  BIN_CARD_LABEL,
  BIN_CARD_MAX_LENGTH,
  BIN_CARD_PERMISSION,
  directionLabel,
} from '../../constants/bin-card.const';
import type {
  BinCardFormData,
  BinCardLine,
  BinCardPrintData,
  BinCardPrintInfo,
  BinCardRecord,
  BinCardRequest,
  BinCardSavedResult,
  BinCardVoucher,
} from '../../dto/bin-card.dto';
import { BinCardService } from '../../services/bin-card.service';
import { BIN_CARD_LINE_COLUMNS } from './bin-card-detail.const';

/**
 * TRANG chi tiết **Thẻ kho** (prototype `#viewDetail`) — xem / sửa.
 *
 * Thẻ do hệ thống tổng hợp từ phiếu (the-kho.md §Chỉnh sửa, BA chốt I-6.1): chế độ sửa (chỉ khi Dự thảo) CHỈ mở
 * ô **Diễn giải**; Đơn vị/vị trí lưu kho, Loại phiếu, Số phiếu và các ô theo phiếu đều chỉ đọc, lấy từ bản ghi.
 * Ô cây vị trí chỉ để hiện đường dẫn đầy đủ; Chi cục / Điểm kho / Nhà kho / Ngăn / Lô suy từ nút của thẻ
 * (dùng khi in văn bản).
 *
 * Lệch prototype, CỐ Ý (cùng cách màn Thẻ kiểm kê):
 * 1. **Ngày lập thẻ** do backend set lúc tạo, sửa không đổi.
 * 2. Luồng duyệt (Gửi duyệt / Lưu và gửi duyệt / Phê duyệt / Từ chối / Hủy) — nút bấm ở đây, popup +
 *    gọi API nằm ở `BinCardFacade` (component chỉ emit request kèm bản ghi, facade quyết định mở
 *    popup nào và gọi endpoint nào — cùng cách Thẻ kiểm kê).
 */
@Component({
  selector: 'dtnn-bin-card-detail',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmInputText,
    CmmButtonComponent,
    CmmTextDirective,
    CmmTextareaDirective,
    ApprovalStatusBadgeDirective,
    CmmTreeSelectComponent,
    CDTNNTableModule,
    BinCardPageHeaderComponent,
  ],
  templateUrl: './bin-card-detail.component.html',
  styleUrl: './bin-card-detail.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BinCardDetailComponent implements OnInit, OnChanges {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(BinCardService);
  private readonly optionService = inject(BinCardOptionService);
  private readonly currentUserService = inject(CurrentUserService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  /** Ghi vào signal để `computed` theo kịp khi facade đổi chế độ (lưu xong → xem, Xem → Chỉnh sửa). */
  @Input({ required: true }) set data(value: BinCardFormData) {
    this.dataSig.set(value);
  }
  get data(): BinCardFormData {
    return this.dataSig();
  }
  private readonly dataSig = signal<BinCardFormData>({ mode: 'add', goodsCategoryId: null });

  @Output() readonly saved = new EventEmitter<BinCardSavedResult>();
  @Output() readonly cancelled = new EventEmitter<void>();
  @Output() readonly editRequested = new EventEmitter<void>();
  @Output() readonly submitRequested = new EventEmitter<BinCardRecord>();
  @Output() readonly approveRequested = new EventEmitter<BinCardRecord>();
  @Output() readonly rejectRequested = new EventEmitter<BinCardRecord>();
  @Output() readonly cancelApprovedRequested = new EventEmitter<BinCardRecord>();

  @ViewChild('uomColTemplate', { static: true }) uomColTemplate!: TemplateRef<unknown>;
  @ViewChild('qtyColTemplate', { static: true }) qtyColTemplate!: TemplateRef<unknown>;

  readonly label = BIN_CARD_LABEL;
  readonly maxLength = BIN_CARD_MAX_LENGTH;
  readonly formatQty = formatQty;
  lineColumns: ColumnDefinition[][] = [];

  readonly record = signal<BinCardRecord | null>(null);
  readonly submitting = signal(false);

  readonly uomOptions = signal<BinCardOption[]>([]);

  /** Cây "Đơn vị / vị trí lưu kho" và nút đang chọn (cmm-treeselect giữ cả nút, form chỉ giữ id). */
  readonly locationNodes = signal<LocationNode[]>([]);
  readonly locationNode = signal<LocationNode | null>(null);
  /** Nhãn trên ô = đường dẫn đầy đủ (prototype) — nút cây chỉ mang tên ngắn nên ô không tự hiện được. */
  readonly locationPath = computed(() => locationPathLabel(this.locationNodes(), this.locationNode()?.data?.id));
  readonly locationPanelClass = STORAGE_LOCATION_PANEL_CLASS;

  private roots: WarehouseTreeNode[] = [];
  /** Điểm kho của người đăng nhập — null: chưa xác định được, cây hiện đủ Điểm kho theo phân quyền dữ liệu. */
  private lockedSiteId: number | null = null;
  private tree = new BinCardWarehouseTreeIndex([]);
  private readonly treeVersion = signal(0);

  readonly form = this.fb.group({
    /**
     * Nút kho của thẻ (Lô, hoặc Ngăn khi phiếu bỏ trống Lô) — chỉ đọc, giữ ở form để cây hiện đường dẫn và
     * bản in suy tên từng cấp. Cây không phải ControlValueAccessor nên nút cây nằm ở `locationNode`.
     */
    warehouseId: [{ value: null as number | null, disabled: true }],
    /** Trường DUY NHẤT sửa được (the-kho.md §Chỉnh sửa). */
    description: ['', Validators.maxLength(BIN_CARD_MAX_LENGTH.description)],
  });

  private readonly warehouseId = toSignal(
    this.form.controls.warehouseId.valueChanges.pipe(startWith(this.form.controls.warehouseId.value)),
  );

  readonly isView = computed(() => this.dataSig().mode === 'view');
  readonly approvalStatus = computed(() => this.record()?.approvalStatus ?? APPROVAL_STATUS.DRAFT);
  readonly canEditRecord = computed(() => !!this.record()?.id && BIN_CARD_PERMISSION.canEdit(this.approvalStatus()));
  readonly canSubmitRecord = computed(
    () => !!this.record()?.id && BIN_CARD_PERMISSION.canSubmit(this.approvalStatus()),
  );
  readonly isPendingRecord = computed(() => BIN_CARD_PERMISSION.isPending(this.approvalStatus()));
  readonly canCancelRecord = computed(() =>
    BIN_CARD_PERMISSION.canCancel(this.approvalStatus(), this.record()?.cancellable),
  );

  /** Phiếu nguồn của thẻ — xem lẫn sửa đều lấy thẳng số liệu đã chốt trên bản ghi (không chọn lại phiếu). */
  readonly selectedVoucher = computed<BinCardVoucher | null>(() => {
    const record = this.record();
    return record?.voucherNo ? this.voucherOfRecord(record) : null;
  });

  readonly directionText = computed(() => directionLabel(this.record()?.voucherDirection));

  readonly lines = computed<BinCardLine[]>(() => this.selectedVoucher()?.lines ?? []);

  /** Phiếu nhiều đơn giá: nối các đơn giá khác nhau (theo thứ tự dòng) bằng "; ". */
  readonly unitPriceText = computed(() => {
    const prices = this.lines().map((line) => line.unitPrice).filter((price) => price != null);
    const distinct = [...new Set(prices.map(Number))];
    return distinct.length > 0 ? distinct.map((price) => formatQty(price)).join('; ') : formatQty(this.selectedVoucher()?.unitPrice);
  });

  /** Chi cục = tổ tiên cấp BRANCH của nút kho đang chọn. */
  readonly branchName = computed(() => {
    this.treeVersion();
    return this.tree.ancestorName(this.warehouseId(), BIN_CARD_WH_LEVEL.BRANCH) || this.record()?.branchName || '';
  });

  /** Ngày lập thẻ: bản ghi đã có thì lấy của nó, thêm mới hiển thị hôm nay (backend set khi lưu). */
  readonly cardDate = computed(() => formatDate(this.record()?.cardDate ?? toApiDate(new Date()), false));

  readonly title = computed(() => {
    const record = this.record();
    return record?.id ? `${this.label.title} ${record.voucherNo ?? ''}`.trim() : this.label.addTitle;
  });

  readonly approvalLabel = computed(() => getBinCardApprovalStatusLabel(this.approvalStatus()));

  ngOnInit(): void {
    this.lineColumns = BIN_CARD_LINE_COLUMNS({ uom: this.uomColTemplate, qty: this.qtyColTemplate });
    this.loadOptions();
    this.applyData();
  }

  /** Cùng một instance đi qua view → edit: áp lại bản ghi + khóa/mở ô Diễn giải mỗi lần đổi. */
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
      this.record.set(null);
      this.form.patchValue({ description: '' }, { emitEvent: false });
    }
    const { description } = this.form.controls;
    if (this.isView()) {
      description.disable({ emitEvent: false });
    } else {
      description.enable({ emitEvent: false });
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
          this.tree = new BinCardWarehouseTreeIndex(roots);
          this.treeVersion.update((v) => v + 1);
          const sites = this.tree.optionsByLevel(BIN_CARD_WH_LEVEL.SITE);
          const userSiteId = this.tree.ancestorId(user?.warehouseId, BIN_CARD_WH_LEVEL.SITE);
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
      .subscribe({ next: (options) => this.uomOptions.set(options), error: () => this.uomOptions.set([]) });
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
    expandPathTo(nodes, savedId);
    this.locationNodes.set(nodes);
    this.locationNode.set(findLocationNode(nodes, savedId));
  }

  private applyRecord(record: BinCardRecord): void {
    this.record.set(record);
    this.form.patchValue({ description: record.description ?? '' }, { emitEvent: false });
    // Không patch im lặng: signal `warehouseId` (toSignal(valueChanges)) nuôi Chi cục / bản in.
    this.form.controls.warehouseId.setValue(record.warehouseId ?? record.lotId ?? record.compartmentId ?? null);
    this.rebuildLocationTree();
  }

  private voucherOfRecord(record: BinCardRecord): BinCardVoucher {
    return {
      voucherId: record.voucherId ?? 0,
      voucherNo: record.voucherNo ?? '',
      direction: record.voucherDirection ?? VOUCHER_DIRECTION.IMPORT,
      voucherDate: record.voucherDate,
      voucherIoDate: record.voucherIoDate,
      contractNo: record.contractNo,
      contractDate: record.contractDate,
      warehouseId: record.warehouseId,
      unitPrice: record.unitPrice,
      lines: record.lines ?? [],
    };
  }

  // ----- Hiển thị -----------------------------------------------------------------------------

  displayDate(value?: string | null): string {
    return formatDate(value, false);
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
  /**
   * Xem văn bản S21-H. Thẻ đã lưu (chế độ xem): hiện PDF backend lưu lúc gửi duyệt / sinh từ mẫu MinIO; chưa
   * có mẫu hoặc backend lỗi thì rơi về bản dựng HTML. Thẻ đang nhập (chưa lưu): dựng HTML từ form, lấy Mã QHNS
   * + Thủ kho theo Ngăn/Lô đang chọn qua `printInfo` (chỉ backend tra được).
   */
  handlePreview(): void {
    const record = this.record();
    if (this.isView() && record?.id != null) {
      this.service
        .render(record.id)
        .pipe(catchError(() => of(null)))
        .subscribe((blob) => this.openPreview(null, blob));
      return;
    }
    const raw = this.form.getRawValue();
    const warehouseId = raw.warehouseId;
    const info$ = warehouseId == null ? of(null) : this.service.printInfo(warehouseId).pipe(catchError(() => of(null)));
    info$.subscribe((info) => this.openPreview(info, null));
  }

  private openPreview(info: BinCardPrintInfo | null, pdfBlob: Blob | null): void {
    const raw = this.form.getRawValue();
    const record = this.record();
    const voucher = this.selectedVoucher();
    // Tên từng cấp suy từ nút kho đang chọn; cây chưa nạp thì dùng tên đã lưu — chỉ khi chưa đổi vị trí.
    const nameAt = (level: string, fallback?: string | null): string =>
      this.tree.ancestorName(raw.warehouseId, level) ||
      (raw.warehouseId != null && raw.warehouseId === record?.warehouseId ? (fallback ?? '') : '');
    const data: BinCardPrintData = {
      branchName: this.branchName(),
      siteName: nameAt(BIN_CARD_WH_LEVEL.SITE, record?.siteName),
      buildingName: nameAt(BIN_CARD_WH_LEVEL.BUILDING, record?.buildingName),
      compartmentName: nameAt(BIN_CARD_WH_LEVEL.COMPARTMENT, record?.compartmentName),
      lotName: nameAt(BIN_CARD_WH_LEVEL.LOT, record?.lotName),
      budgetRelCode: info?.budgetRelCode ?? record?.budgetRelCode ?? null,
      cardDate: record?.cardDate ?? toApiDate(new Date()),
      voucherDirection: record?.voucherDirection ?? null,
      voucherNo: voucher?.voucherNo ?? null,
      voucherDate: voucher?.voucherDate ?? null,
      voucherIoDate: voucher?.voucherIoDate ?? null,
      contractNo: voucher?.contractNo ?? null,
      contractDate: voucher?.contractDate ?? null,
      description: raw.description ?? null,
      keeper: info?.keeper ?? record?.keeper ?? null,
      lines: this.lines().map((line) => ({ ...line, uom: this.uomLabel(line.uom) })),
      pdfBlob,
    };
    this.dialogService.openDialog(BinCardPrintDialogComponent, data, { width: STORAGE_DIALOG_WIDTH.BIN_CARD_PRINT }).subscribe();
  }

  /**
   * `submitAfterSave` = true khi bấm "Lưu và gửi duyệt": theo spec (the-kho.md:134) chọn hình thức trình
   * ký TRƯỚC rồi mới lưu. Bấm Hủy popup thì không lưu gì; chọn xong thì lưu, facade gửi duyệt ngay.
   */
  handleSave(submitAfterSave = false): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    // Chỉ Diễn giải được sửa — backend giữ nguyên mọi trường khác theo phiếu nguồn.
    const payload: BinCardRequest = {
      stockCardId: this.record()?.id ?? null,
      description: this.form.getRawValue().description ?? null,
    };

    if (!submitAfterSave) {
      this.persist(payload);
      return;
    }
    this.dialogService
      .openDialog(BinCardSubmitDialogComponent, {}, { width: STORAGE_DIALOG_WIDTH.SUBMIT })
      .subscribe((value) => {
        const submit = value as BinCardSubmitResult | null;
        if (submit) {
          this.persist(payload, submit);
        }
      });
  }

  /** Tạo / cập nhật thẻ; `submit` (nếu có) đi kèm kết quả để facade gửi duyệt ngay sau khi lưu. */
  private persist(payload: BinCardRequest, submit?: BinCardSubmitResult): void {
    this.submitting.set(true);
    // Thẻ do hệ thống tự tạo (the-kho.md) — màn chỉ cập nhật thẻ Dự thảo có sẵn, không tạo mới.
    const savedMode = 'edit';
    this.service.update(payload).subscribe({
      next: (saved) => {
        this.submitting.set(false);
        this.saved.emit({ record: saved, savedMode, submit });
      },
      // AppInterceptor đã hiện toast lỗi từ backend.
      error: () => this.submitting.set(false),
    });
  }
}
