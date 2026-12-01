import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  EventEmitter,
  HostListener,
  Input,
  type OnChanges,
  Output,
  type SimpleChanges,
  type ElementRef,
  type TemplateRef,
  computed,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { debounceTime } from 'rxjs';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  CmmTextareaDirective,
  CmmTreeSelectComponent,
  type ColumnDefinition,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  StatusBadgeDirective,
  type StatusType,
  ToastService,
  ValidationDirective,
  ValidationErrorComponent,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { fromApiDate, toApiDate } from '@utils/format-date';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import { expandPathTo, findLocationNode, type LocationNode } from '../../../preservation-book/constants/preservation-location.util';
import {
  QualityNoticeDialogComponent,
  type QualityNoticeDialogData,
} from '../../../shared/components/notice-dialog/quality-notice-dialog.component';
import { QualityPageHeaderComponent } from '../../../shared/components/quality-page-header/quality-page-header.component';
import { approvalBadgeStatus, getApprovalStatusLabel } from '../../../shared/constants/quality-common.const';
import type { QualityDialogMode, QualityOption } from '../../../shared/dto/quality-common.dto';
import { QualityFileDownloadService } from '../../../shared/services/quality-file-download.service';
import { QualityOptionService, type WarehouseTreeNode } from '../../../shared/services/quality-option.service';
import {
  MAINTENANCE_ATTACHMENT_EXTENSIONS,
  MAINTENANCE_ATTACHMENT_MAX_BYTES,
  MAINTENANCE_MAX_LENGTH,
  MAINTENANCE_OPERATION_TYPE_OPTIONS,
  MAINTENANCE_SERVICE_TYPE,
  MAINTENANCE_WARRANTY_TYPE_OPTIONS,
  WARRANTY_TYPE_CONTRACT,
  addMonths,
  canDeleteMaintenance,
  canEditMaintenance,
  canSubmitMaintenance,
  deriveWarrantyState,
  isPendingMaintenance,
  isReversedDateRange,
  warrantyCoverageLabel,
} from '../../constants/maintenance.const';
import {
  type PartRow,
  SERIAL_TYPE,
  SERIAL_TYPE_FALLBACK_OPTIONS,
  findPartProblem,
  isValidLotQty,
  pickSerialTypeOptions,
  serialNoLabelKey,
  serialNoPlaceholderKey,
  toPartPayload,
} from '../../constants/maintenance-serial.util';
import {
  WARRANTY_LOCATION_PANEL_CLASS,
  buildWarrantyLocationTree,
  toggleWarrantyLocationParent,
  warrantyLocationOf,
  warrantyLocationPath,
} from '../../constants/maintenance-location.util';
import type {
  WarrantyStockInfo,
  MaintenanceFormDialogData,
  MaintenanceRecord,
  MaintenanceRequest,
  MaintenanceSavedResult,
  WarrantyAttachmentRow,
  WarrantyContractOption,
  WarrantySubmitChoice,
} from '../../dto/maintenance.dto';
import { MaintenanceFacade } from '../../maintenance.facade';
import { MaintenanceService } from '../../services/maintenance.service';
import { blockSignKeys } from '../../../shared/utils/number-key.util';

const TITLE_KEYS = {
  warranty: {
    add: 'qualityMaintenance.form.warrantyAddTitle',
    edit: 'qualityMaintenance.form.warrantyEditTitle',
    view: 'qualityMaintenance.form.warrantyViewTitle',
    copy: 'qualityMaintenance.form.warrantyAddTitle',
  },
  maintenance: {
    add: 'qualityMaintenance.form.maintenanceAddTitle',
    edit: 'qualityMaintenance.form.maintenanceEditTitle',
    view: 'qualityMaintenance.form.maintenanceViewTitle',
    copy: 'qualityMaintenance.form.maintenanceAddTitle',
  },
} as const satisfies Record<string, Record<QualityDialogMode, string>>;

const trimOrNull = (value?: string | null): string | null => {
  const cleaned = (value ?? '').trim();
  return cleaned.length ? cleaned : null;
};

const textOf = (value?: string | null): string => value ?? '';

const orNull = <T>(value?: T | null): T | null => value ?? null;

/**
 * Trường bắt buộc chung 2 tab — đặc tả "Validate khi Lưu" (Lô chỉ bắt khi Ngăn đã chia lô). Tên hàng chỉ bắt buộc ở tab
 * Bảo dưỡng: tab Bảo hành tự điền theo Số hợp đồng (tester 21/10), thiếu thì báo riêng khi Lưu.
 */
const WARRANTY_REQUIRED = [
  'contractNo',
  'siteId',
  'buildingId',
  'compartmentId',
  'warrantyType',
  'providerOrg',
  'providerAddress',
  'defectDesc',
  'resultDesc',
] as const;

/**
 * TRANG chi tiết hồ sơ bảo hành / phiếu bảo dưỡng (Thêm mới · Xem · Sửa trên cùng một trang).
 *
 * Tab Bảo hành bám `docs/QL-chat-luong/5-Quan-ly-bh-bd/1-Bao-hanh-vat-tu-thiet-bi/bao-hanh-vt-tb.md`
 * (BA gửi 30/09): khung 1 — Số hợp đồng (chọn → Loại VTTB + Tên hàng theo hợp đồng), cascade
 * Điểm kho → Kho (+ Thủ kho) → Ngăn → Lô, Ngày hết hạn = bắt đầu + số tháng, trạng thái Còn/Hết BH;
 * khung 2 "Thông tin bảo hành" (Theo HĐ → Đơn vị + Địa chỉ theo Bên B); toolbar theo trạng thái.
 * Tab Bảo dưỡng giữ khung sườn cũ (chưa giao người làm).
 *
 * Nhận dữ liệu qua `ngOnChanges` chứ không `ngOnInit`: lưu xong facade chuyển CÙNG trang này sang
 * chế độ Xem với bản ghi mới, component không bị dựng lại nên phải nạp lại theo `@Input`.
 */
@Component({
  selector: 'dtnn-maintenance-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmInputText,
    CmmSelectComponent,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CmmTextareaDirective,
    CmmTreeSelectComponent,
    CDTNNTableModule,
    StatusBadgeDirective,
    ValidationDirective,
    ValidationErrorComponent,
    QualityPageHeaderComponent,
  ],
  templateUrl: './maintenance-form-dialog.component.html',
  styleUrl: './maintenance-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MaintenanceFormDialogComponent implements OnChanges {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(MaintenanceService);
  private readonly optionService = inject(QualityOptionService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly toastService = inject(ToastService);
  private readonly fileDownload = inject(QualityFileDownloadService);
  readonly facade = inject(MaintenanceFacade);

  /** Dữ liệu màn truyền vào — chế độ, tab và bản ghi đang mở. */
  @Input({ required: true }) data!: MaintenanceFormDialogData;

  /** Lưu xong — facade ở lại trang, chuyển sang chế độ Xem. */
  @Output() readonly saved = new EventEmitter<MaintenanceSavedResult>();
  /** Bấm quay lại danh sách. */
  @Output() readonly cancelled = new EventEmitter<void>();
  /** Bấm Xóa ở trang xem chi tiết. */
  @Output() readonly deleteRequested = new EventEmitter<void>();

  private initialized = false;
  private warehouseNodes = new Map<number, WarehouseTreeNode>();

  readonly mode = signal<QualityDialogMode>('add');
  readonly record = signal<MaintenanceRecord | undefined>(undefined);
  readonly isMaintenance = signal(false);

  readonly isEdit = computed(() => this.mode() === 'edit');
  readonly isView = computed(() => this.mode() === 'view');
  readonly title = computed(() => TITLE_KEYS[this.isMaintenance() ? 'maintenance' : 'warranty'][this.mode()]);

  /** Nút theo trạng thái — bảng "Nút chức năng theo trạng thái" của đặc tả. */
  readonly status = computed(() => this.record()?.approvalStatus ?? null);
  readonly canEdit = computed(() => canEditMaintenance(this.status()));
  readonly canDelete = computed(() => canDeleteMaintenance(this.status()));
  readonly canSubmit = computed(() => canSubmitMaintenance(this.status()));
  readonly isPending = computed(() => isPendingMaintenance(this.status()));

  readonly maxLength = MAINTENANCE_MAX_LENGTH;
  readonly warrantyTypeOptions = MAINTENANCE_WARRANTY_TYPE_OPTIONS;
  readonly maintenanceTypeOptions = MAINTENANCE_OPERATION_TYPE_OPTIONS;

  readonly submitting = signal(false);
  readonly goodsCategoryOptions = signal<QualityOption<number>[]>([]);
  readonly goodsOptions = signal<QualityOption<number>[]>([]);
  /** Lô của Ngăn đang chọn — Ngăn đã chia lô thì Lô bắt buộc (`syncLotRequired`). */
  readonly lotOptions = signal<QualityOption<number>[]>([]);
  /**
   * Ô cây "Đơn vị/vị trí lưu kho" (bao-hanh-vt-tb.md, anh Tú 23/10) thay 4 ô Điểm kho / Kho / Ngăn / Lô. Form vẫn giữ
   * 4 control đó (bắt buộc, lưu, Thủ kho, tồn kho bảo hành chạy như cũ) — cây chỉ là cách chọn, như prototype `kt-kho-tree.js`.
   */
  readonly locationNodes = signal<LocationNode[]>([]);
  readonly locationNode = signal<LocationNode | null>(null);
  readonly locationPanelClass = WARRANTY_LOCATION_PANEL_CLASS;
  /** Nhãn trên ô: đường dẫn đầy đủ của nút sâu nhất đã chọn. */
  readonly locationPath = computed(() => warrantyLocationPath(this.locationNodes(), this.locationNode()?.data?.id));
  /** Cấp còn thiếu sau khi bấm Lưu (đã chạm) — hiện dưới ô cây, theo thứ tự Điểm kho → Lô. */
  readonly locationMissing = signal<string[]>([]);
  readonly keeper = signal<string | null>(null);
  /** Tab Bảo hành: đã chọn đủ vị trí + hàng mà tồn kho chưa có ngày bảo hành → hiện dòng nhắc dưới 2 ô tự điền. */
  readonly stockWarrantyMissing = signal(false);
  /** Đánh số lượt tra tồn kho — bỏ kết quả về muộn của lượt cũ khi người dùng đổi vị trí/hàng liên tục. */
  private stockRequestSeq = 0;
  readonly warrantyState = signal<string | null>(null);
  /** Tab Bảo hành chỉ còn 2 mức Còn / Hết hạn bảo hành (đặc tả 30/09). */
  readonly warrantyStateLabel = computed(() => warrantyCoverageLabel(this.warrantyState()));

  /** Mọi dòng hàng của mọi hợp đồng (SYNC_CONTRACT) — nạp 1 lần, lọc tại chỗ. DEV đang rỗng. */
  readonly contractRows = signal<WarrantyContractOption[]>([]);
  /** Số hợp đồng khác nhau cho ô chọn — nhãn "Số HĐ — Tên HĐ". */
  readonly contractOptions = computed<QualityOption<string>[]>(() => {
    const seen = new Map<string, string>();
    for (const row of this.contractRows()) {
      if (!seen.has(row.contractNo)) {
        seen.set(row.contractNo, row.contractName ? `${row.contractNo} — ${row.contractName}` : row.contractNo);
      }
    }
    return [...seen].map(([value, label]) => ({ value, label }));
  });
  // ----- Khung 3: File tài liệu đính kèm -----
  readonly attachments = signal<WarrantyAttachmentRow[]>([]);
  /** Document đã lưu mà người dùng bỏ khỏi lưới trong phiên sửa — xóa khi Lưu. */
  private removedDocumentIds: number[] = [];
  private attachmentSeq = 0;
  /** Danh sách Tên hàng theo từng Loại hàng của lưới đính kèm (nạp 1 lần mỗi loại). */
  readonly attachmentGoods = signal(new Map<number, QualityOption<number>[]>());
  readonly issuerOptions = signal<QualityOption<string>[]>([]);
  readonly attachmentAccept = MAINTENANCE_ATTACHMENT_EXTENSIONS.map((ext) => `.${ext}`).join(',');
  private readonly attachmentFileInput = viewChild<ElementRef<HTMLInputElement>>('attachmentFileInput');
  /** Dòng đang chờ chọn tệp — input file ẩn dùng chung cho mọi dòng. */
  private pickingAttachmentKey: string | null = null;
  private readonly attachmentActionCol = viewChild<TemplateRef<unknown>>('attachmentActionCol');
  private readonly attachmentOrderCol = viewChild<TemplateRef<unknown>>('attachmentOrderCol');
  private readonly attachmentCategoryCol = viewChild<TemplateRef<unknown>>('attachmentCategoryCol');
  private readonly attachmentGoodsCol = viewChild<TemplateRef<unknown>>('attachmentGoodsCol');
  private readonly attachmentIssuerCol = viewChild<TemplateRef<unknown>>('attachmentIssuerCol');
  private readonly attachmentFileCol = viewChild<TemplateRef<unknown>>('attachmentFileCol');
  /** Cột bảng đính kèm: (xóa dòng — chỉ khi sửa) · STT · Loại hàng · Tên hàng · Đơn vị cấp · Tài liệu đính kèm. */
  readonly attachmentColumns = computed<ColumnDefinition[][]>(() => {
    const cell = { showTooltip: false, noEllipsis: true };
    const columns: ColumnDefinition[] = [
      { header: 'common.order', field: '', width: '56px', customTemplate: this.attachmentOrderCol(), ...cell },
      { header: 'qualityMaintenance.attachment.goodsCategory', field: 'goodsCategoryId', width: '220px', customTemplate: this.attachmentCategoryCol(), ...cell },
      { header: 'qualityMaintenance.attachment.goodsName', field: 'goodsId', width: '240px', customTemplate: this.attachmentGoodsCol(), ...cell },
      { header: 'qualityMaintenance.attachment.issuer', field: 'issuer', width: '240px', customTemplate: this.attachmentIssuerCol(), ...cell },
      { header: 'qualityMaintenance.attachment.file', field: 'fileName', customTemplate: this.attachmentFileCol(), ...cell },
    ];
    if (!this.isView()) {
      columns.unshift({ header: 'common.action', field: '', width: '56px', customTemplate: this.attachmentActionCol(), ...cell });
    }
    // cdtnn-table chỉ vẽ ô thân bảng cho cột có `index` (core `computedColumn`) — thiếu là dòng rỗng.
    return [columns.map((column, i) => ({ ...column, index: i + 1 }))];
  });
  /** Giữ DOM dòng theo khóa: đổi ô chọn trong dòng không làm dòng vẽ lại. */
  readonly trackAttachmentRow = (_index: number, row: WarrantyAttachmentRow): string => row.key;

  /** Dòng hàng của hợp đồng đang chọn (có mặt hàng). Rỗng = hợp đồng ngoài danh mục → chọn hàng tay. */
  readonly contractGoods = signal<WarrantyContractOption[]>([]);

  // ----- Kiểu quản lý serial + Bộ phận thiết bị (bao-hanh-vt-tb.md 28/10) -----
  /** Danh mục `SERIAL_TYPE` (mã 1/2/3); chưa nạp được thì dự phòng nhúng 3 giá trị để chế độ Xem vẫn ra tên. */
  readonly serialTypeOptions = signal<QualityOption<string>[]>(SERIAL_TYPE_FALLBACK_OPTIONS);
  /** Kiểu đang chọn — bản signal của control `serialType` để nhãn/placeholder và 2 khung phụ đổi theo. */
  readonly serialType = signal<string | null>(null);
  /** Khóa i18n nhãn + placeholder ô serial theo kiểu (tab Bảo dưỡng giữ "Số serial" như cũ). */
  readonly serialNoLabel = computed(() =>
    this.isMaintenance() ? 'qualityMaintenance.field.serialNo' : serialNoLabelKey(this.serialType()),
  );
  readonly serialNoPlaceholder = computed(() =>
    this.isMaintenance() ? 'qualityMaintenance.placeholder.serialNo' : serialNoPlaceholderKey(this.serialType()),
  );
  /** Số lượng theo lô: chỉ tab Bảo hành + kiểu 1. Bộ phận thiết bị: chỉ tab Bảo hành + kiểu 3. */
  readonly showLotQty = computed(() => !this.isMaintenance() && this.serialType() === SERIAL_TYPE.LOT);
  readonly showParts = computed(() => !this.isMaintenance() && this.serialType() === SERIAL_TYPE.DEVICE_PARTS);
  readonly parts = signal<PartRow[]>([]);
  private partSeq = 0;
  private readonly partActionCol = viewChild<TemplateRef<unknown>>('partActionCol');
  private readonly partOrderCol = viewChild<TemplateRef<unknown>>('partOrderCol');
  private readonly partNameCol = viewChild<TemplateRef<unknown>>('partNameCol');
  private readonly partSerialCol = viewChild<TemplateRef<unknown>>('partSerialCol');
  /** Cột bảng Bộ phận: (xóa dòng — chỉ khi sửa) · STT · Tên bộ phận · Số serial bộ phận. */
  readonly partColumns = computed<ColumnDefinition[][]>(() => {
    const cell = { showTooltip: false, noEllipsis: true };
    const columns: ColumnDefinition[] = [
      { header: 'common.order', field: '', width: '56px', customTemplate: this.partOrderCol(), ...cell },
      { header: 'qualityMaintenance.field.partName', field: 'partName', customTemplate: this.partNameCol(), ...cell },
      { header: 'qualityMaintenance.field.partSerialNo', field: 'partSerialNo', customTemplate: this.partSerialCol(), ...cell },
    ];
    if (!this.isView()) {
      columns.unshift({ header: 'common.action', field: '', width: '56px', customTemplate: this.partActionCol(), ...cell });
    }
    // cdtnn-table chỉ vẽ ô thân bảng cho cột có `index` (core `computedColumn`) — thiếu là dòng rỗng.
    return [columns.map((column, i) => ({ ...column, index: i + 1 }))];
  });
  readonly trackPartRow = (_index: number, row: PartRow): string => row.key;

  readonly form = this.fb.group({
    // --- Khung 1: thông tin thiết bị & bảo hành ---
    contractNo: [null as string | null, Validators.maxLength(MAINTENANCE_MAX_LENGTH.docNo)],
    contractSignDate: [null as string | null],
    planId: [null as number | null],
    orderId: [null as number | null],
    importDate: [null as Date | null],
    goodsCategoryId: [null as number | null, Validators.required],
    goodsId: [null as number | null, Validators.required],
    serialNo: ['' as string | null, Validators.maxLength(MAINTENANCE_MAX_LENGTH.serialNo)],
    /** Kiểu quản lý serial (tab Bảo hành, bắt buộc) — quyết định nhãn ô serial, Số lượng theo lô và khung Bộ phận. */
    serialType: [null as string | null],
    /** Số lượng theo lô — chỉ kiểu 1; hợp lệ khi trống hoặc nguyên > 0 (kiểm tay khi Lưu để hiện popup Thông báo). */
    lotQty: [null as number | null],
    siteId: [null as number | null],
    buildingId: [null as number | null],
    compartmentId: [null as number | null],
    lotId: [null as number | null],
    warrantyMonths: [null as number | null, Validators.min(0)],
    warrantyStartDate: [null as Date | null],
    warrantyEndDate: [null as Date | null],

    // --- Khung 2: thông tin bảo hành ---
    warrantyType: [null as string | null],
    providerOrg: ['' as string | null, Validators.maxLength(MAINTENANCE_MAX_LENGTH.org)],
    providerAddress: ['' as string | null, Validators.maxLength(MAINTENANCE_MAX_LENGTH.address)],
    defectDesc: ['' as string | null, Validators.maxLength(MAINTENANCE_MAX_LENGTH.text)],
    resultDesc: ['' as string | null, Validators.maxLength(MAINTENANCE_MAX_LENGTH.text)],
    serviceFromDate: [null as Date | null],
    serviceToDate: [null as Date | null],
    note: ['' as string | null, Validators.maxLength(MAINTENANCE_MAX_LENGTH.text)],

    // --- Chỉ tab Bảo dưỡng ---
    docNo: ['' as string | null, Validators.maxLength(MAINTENANCE_MAX_LENGTH.docNo)],
    equipmentCode: ['' as string | null, Validators.maxLength(MAINTENANCE_MAX_LENGTH.equipmentCode)],
    maintenanceCycleMonths: [null as number | null, Validators.min(0)],
    lastMaintenanceDate: [null as Date | null],
    nextMaintenanceDate: [null as Date | null],
    acceptanceResult: ['' as string | null, Validators.maxLength(MAINTENANCE_MAX_LENGTH.org)],
  });

  ngOnChanges(changes: SimpleChanges): void {
    if (!changes['data']) {
      return;
    }
    this.isMaintenance.set(this.data?.tab === 'bao-duong');
    this.mode.set(this.data?.mode ?? 'add');
    this.record.set(this.data?.editData);

    if (!this.initialized) {
      this.initialized = true;
      this.setupListeners();
      this.loadOptions();
    }
    this.applyRequiredValidators();
    this.patchFromRecord(this.data?.editData);
    this.applyModeToForm();
  }

  private loadOptions(): void {
    this.optionService
      .goodsCategories()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (options) => this.goodsCategoryOptions.set(options),
        error: () => this.goodsCategoryOptions.set([]),
      });
    this.optionService
      .warehouseTree()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (roots) => this.indexWarehouseTree(roots),
        error: () => this.indexWarehouseTree([]),
      });
    this.optionService
      .domainOptions('INSPECTIONORG', [])
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({ next: (options) => this.issuerOptions.set(options), error: () => this.issuerOptions.set([]) });
    // Combobox Kiểu quản lý serial: Danh mục dùng chung SERIAL_TYPE, chỉ mã 1/2/3, Hiệu lực; lỗi/rỗng → dự phòng nhúng.
    this.optionService
      .domainOptions('SERIAL_TYPE', SERIAL_TYPE_FALLBACK_OPTIONS)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (options) => this.serialTypeOptions.set(pickSerialTypeOptions(options)),
        error: () => this.serialTypeOptions.set(SERIAL_TYPE_FALLBACK_OPTIONS),
      });
    this.service
      .warrantyContracts()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => {
          this.contractRows.set(rows);
          // Bản ghi nạp trước khi danh sách hợp đồng về — dựng lại danh sách hàng của hợp đồng đó.
          this.refreshContractGoods(this.form.controls.contractNo.value, false);
        },
        error: () => this.contractRows.set([]),
      });
  }

  /** Bắt buộc theo tab: Số HĐ, Tên hàng, Điểm kho, Kho, Ngăn, Loại BH/BD, Đơn vị, Địa chỉ, Nội dung, Kết quả. Chu kỳ BD bắt buộc ở tab Bảo dưỡng. */
  private applyRequiredValidators(): void {
    const controls = this.form.controls as unknown as Record<string, import('@angular/forms').AbstractControl>;
    for (const key of WARRANTY_REQUIRED) {
      const control = controls[key];
      control.addValidators(Validators.required);
      control.updateValueAndValidity({ emitEvent: false });
    }
    const goodsControl = this.form.controls.goodsId;
    if (this.isMaintenance()) {
      goodsControl.addValidators(Validators.required);
    } else {
      goodsControl.removeValidators(Validators.required);
    }
    goodsControl.updateValueAndValidity({ emitEvent: false });
    // Kiểu quản lý serial + Số serial lô/tổng: bắt buộc ở tab Bảo hành (md dòng 82-83); tab Bảo dưỡng không có kiểu serial.
    for (const control of [this.form.controls.serialType, this.form.controls.serialNo]) {
      if (this.isMaintenance()) {
        control.removeValidators(Validators.required);
      } else {
        control.addValidators(Validators.required);
      }
      control.updateValueAndValidity({ emitEvent: false });
    }
    const cycleControl = this.form.controls.maintenanceCycleMonths;
    if (this.isMaintenance()) {
      cycleControl.addValidators([Validators.required, Validators.min(1)]);
    } else {
      cycleControl.removeValidators([Validators.required]);
      cycleControl.setValidators(Validators.min(0));
    }
    cycleControl.updateValueAndValidity({ emitEvent: false });
    this.syncLotRequired();
  }

  /**
   * Tab Bảo hành: Lô LUÔN bắt buộc — bao-hanh-vt-tb.md: "cả 4 cấp đều bắt buộc (phải chọn đến cấp Lô)" (bug tester 26/10).
   * Tab Bảo dưỡng giữ luật cũ: Lô chỉ bắt khi Ngăn đã chia lô.
   */
  private syncLotRequired(): void {
    const lot = this.form.controls.lotId;
    if (!this.isMaintenance() || this.lotOptions().length) {
      lot.addValidators(Validators.required);
    } else {
      lot.removeValidators(Validators.required);
    }
    lot.updateValueAndValidity({ emitEvent: false });
  }

  /**
   * Chọn hợp đồng: nạp danh sách hàng của hợp đồng. `autofill` = người dùng vừa chọn (không phải
   * nạp bản ghi): hợp đồng chỉ 1 dòng hàng thì điền luôn Loại VTTB + Tên hàng.
   */
  private refreshContractGoods(contractNo: string | null, autofill: boolean): void {
    const lines = this.contractRows().filter((row) => row.contractNo === contractNo && row.goodsId != null);
    this.contractGoods.set(lines);
    this.form.controls.contractSignDate.setValue(
      this.contractRows().find((row) => row.contractNo === contractNo)?.contractSignDate ?? null,
      { emitEvent: false },
    );
    if (lines.length) {
      this.goodsOptions.set(lines.map((line) => ({ value: line.goodsId as number, label: this.goodsLineLabel(line) })));
    }
    // Tab Bảo hành: Loại VTTB + Tên hàng luôn khóa, tự điền theo dòng hàng đầu của hợp đồng (đặc tả: Text khóa).
    if (autofill && lines.length && (lines.length === 1 || !this.isMaintenance())) {
      this.applyContractGoods(lines[0]);
      this.refreshStockWarranty();
    }
    this.syncContractLocks();
    this.fillProviderFromContract();
  }

  private goodsLineLabel(line: WarrantyContractOption): string {
    return [line.goodsName, line.manufactureYear, line.origin].filter((part) => part != null && `${part}`.trim()).join(' - ');
  }

  private applyContractGoods(line: WarrantyContractOption): void {
    const controls = this.form.controls;
    controls.goodsCategoryId.setValue(line.goodsCategoryId ?? null, { emitEvent: false });
    controls.goodsId.setValue(line.goodsId ?? null, { emitEvent: false });
  }

  /**
   * Loại VTTB + Tên hàng khóa khi hợp đồng đã có danh sách hàng (đặc tả: "Auto theo Số HĐ").
   * Hợp đồng ngoài danh mục (SYNC_CONTRACT còn rỗng trên DEV) → mở cho chọn tay, không kẹt người dùng.
   */
  private syncContractLocks(): void {
    if (this.mode() === 'view') {
      return;
    }
    const { goodsCategoryId, goodsId } = this.form.controls;
    if (!this.isMaintenance()) {
      // Tab Bảo hành: 2 ô LUÔN khóa, kể cả khi chưa chọn hợp đồng (tester 21/10, đặc tả: Text khóa, tự điền).
      // Phát sự kiện để `cmmValidation` gỡ dòng lỗi cũ (xem `fillProviderFromContract`).
      goodsCategoryId.disable();
      goodsId.disable();
      return;
    }
    if (this.contractGoods().length) {
      // Khóa thì PHẢI phát sự kiện để `cmmValidation` gỡ dòng "Vui lòng nhập" (xem
      // `fillProviderFromContract`). An toàn: listener Loại VTTB bỏ qua khi hợp đồng có danh sách hàng,
      // listener Tên hàng chỉ đặt lại Loại VTTB theo đúng dòng hàng.
      goodsCategoryId.disable();
      // Nhiều dòng hàng → vẫn phải chọn Tên hàng trong danh sách của hợp đồng.
      if (this.contractGoods().length === 1) {
        goodsId.disable();
      } else {
        goodsId.enable({ emitEvent: false });
      }
    } else {
      goodsCategoryId.enable({ emitEvent: false });
      goodsId.enable({ emitEvent: false });
    }
  }

  /**
   * Loại bảo hành / bảo dưỡng = Theo HĐ → Đơn vị + Địa chỉ tự điền theo Bên B và khóa; đổi loại khác
   * thì xóa giá trị tự điền và mở cho nhập tay (đặc tả 30/09 Khung 2).
   *
   * `disable()` / `enable()` PHẢI phát sự kiện: `cmmValidation` chỉ vẽ lại dòng lỗi khi nhận
   * `statusChanges` hoặc khi `valid` đổi — ô đang báo "Vui lòng nhập" chuyển sang khóa thì `valid`
   * vẫn là false, im lặng là dòng đỏ treo lại dù ô đã có giá trị. Không ai nghe valueChanges 2 ô này.
   */
  private fillProviderFromContract(fromTypeChange = false): void {
    if (this.mode() === 'view') {
      return;
    }
    const { warrantyType, providerOrg, providerAddress, contractNo } = this.form.controls;
    const byContract = warrantyType.value === WARRANTY_TYPE_CONTRACT;
    const contract = this.contractRows().find((row) => row.contractNo === contractNo.value);
    if (byContract && contract) {
      providerOrg.setValue(contract.supplierName ?? '', { emitEvent: false });
      providerAddress.setValue(contract.supplierAddress ?? '', { emitEvent: false });
      providerOrg.disable();
      providerAddress.disable();
      return;
    }
    if (providerOrg.disabled || (fromTypeChange && !byContract)) {
      if (providerOrg.disabled) {
        providerOrg.setValue('', { emitEvent: false });
        providerAddress.setValue('', { emitEvent: false });
      }
      providerOrg.enable();
      providerAddress.enable();
    }
  }

  /** Cascade + tự tính (đặc tả FI-1). Người dùng đổi mới chạy — nạp bản ghi dùng `emitEvent: false`. */
  private setupListeners(): void {
    const controls = this.form.controls;
    const until = takeUntilDestroyed<unknown>(this.destroyRef);

    controls.goodsCategoryId.valueChanges.pipe(until).subscribe((categoryId) => {
      if (this.contractGoods().length) {
        return; // hàng lấy theo hợp đồng — không nạp theo loại
      }
      controls.goodsId.setValue(null, { emitEvent: false });
      this.loadGoodsOptions(categoryId as number | null);
    });

    controls.contractNo.valueChanges.pipe(until).subscribe((contractNo) => {
      controls.goodsCategoryId.setValue(null, { emitEvent: false });
      controls.goodsId.setValue(null, { emitEvent: false });
      this.goodsOptions.set([]);
      this.refreshContractGoods(contractNo as string | null, true);
    });

    // Hợp đồng nhiều dòng hàng: chọn Tên hàng → Loại VTTB theo dòng đó.
    controls.goodsId.valueChanges.pipe(until).subscribe((goodsId) => {
      const line = this.contractGoods().find((row) => row.goodsId === goodsId);
      if (line) {
        controls.goodsCategoryId.setValue(line.goodsCategoryId ?? null, { emitEvent: false });
      }
      this.refreshStockWarranty();
    });

    controls.warrantyType.valueChanges.pipe(until).subscribe(() => this.fillProviderFromContract(true));

    // Đổi Kiểu quản lý serial: nhãn ô serial đổi; Số lượng theo lô chỉ giữ ở kiểu 1 (kiểu khác ẩn ô nên xóa giá trị).
    controls.serialType.valueChanges.pipe(until).subscribe((serialType) => {
      this.serialType.set((serialType as string | null) ?? null);
      if (serialType !== SERIAL_TYPE.LOT) {
        controls.lotQty.setValue(null, { emitEvent: false });
      }
    });

    // Vị trí (4 cấp) chọn qua ô cây — xem `handleLocationSelect`. Tab Bảo hành: Thời hạn BH + Ngày bắt đầu BH tự điền
    // theo tồn kho của vị trí + hàng (+ serial nếu khớp).
    controls.serialNo.valueChanges.pipe(debounceTime(400), until).subscribe(() => this.refreshStockWarranty());

    controls.warrantyStartDate.valueChanges.pipe(until).subscribe(() => this.recalcWarranty());
    controls.warrantyMonths.valueChanges.pipe(until).subscribe(() => this.recalcWarranty());
    controls.serviceFromDate.valueChanges.pipe(until).subscribe(() => this.recalcMaintenance());
    controls.serviceToDate.valueChanges.pipe(until).subscribe(() => this.recalcMaintenance());
    controls.maintenanceCycleMonths.valueChanges.pipe(until).subscribe(() => this.recalcMaintenance());
  }

  private loadGoodsOptions(goodsCategoryId: number | null): void {
    if (goodsCategoryId == null) {
      this.goodsOptions.set([]);
      return;
    }
    this.optionService.goodsOptions(goodsCategoryId).subscribe({
      next: (options) => this.goodsOptions.set(options),
      error: () => this.goodsOptions.set([]),
    });
  }

  /**
   * Chọn 1 nút trên ô cây: điền 4 cấp theo đường đi tới nút đó, cấp dưới để trống (md: "Chọn nút cấp nào thì điền đến cấp
   * đó"). Thủ kho theo Kho; Lô bắt buộc khi Ngăn đã chia lô; tồn kho bảo hành tra lại theo vị trí mới.
   */
  handleLocationSelect(node: LocationNode | null | undefined): void {
    const id = node?.selectable === false ? null : (node?.data?.id ?? null);
    const location = warrantyLocationOf(this.locationNodes(), id);
    const controls = this.form.controls;
    const buildingChanged = location.buildingId !== controls.buildingId.value;
    this.form.patchValue(location, { emitEvent: false });
    for (const control of [controls.siteId, controls.buildingId, controls.compartmentId, controls.lotId]) {
      control.markAsTouched();
      // Ô cây không phải ControlValueAccessor của các control này — đánh dấu tay để Hủy hỏi xác nhận như ô thường.
      control.markAsDirty();
    }
    this.locationNode.set(id == null ? null : (node ?? null));
    if (buildingChanged) {
      this.loadKeeper(location.buildingId);
    }
    this.refreshLotOptions(location.compartmentId);
    this.refreshLocationMissing();
    this.refreshStockWarranty();
  }

  handleLocationClear(): void {
    this.handleLocationSelect(null);
  }

  /** Bấm tên nút Chi cục (không chọn được) thì bung cấp con — xem `toggleWarrantyLocationParent`. */
  @HostListener('document:click', ['$event'])
  toggleLocationParentOnClick(event: MouseEvent): void {
    toggleWarrantyLocationParent(event);
  }

  /** Cấp vị trí còn thiếu (bắt buộc mà trống) — chỉ báo sau khi đã chạm, như dòng lỗi các ô khác. */
  private refreshLocationMissing(): void {
    const controls = this.form.controls;
    const levels = [
      { control: controls.siteId, label: 'qualityMaintenance.field.site' },
      { control: controls.buildingId, label: 'qualityMaintenance.field.building' },
      { control: controls.compartmentId, label: 'qualityMaintenance.field.compartment' },
      { control: controls.lotId, label: 'qualityMaintenance.field.lot' },
    ];
    this.locationMissing.set(
      levels
        .filter(({ control }) => control.touched && control.invalid)
        .map(({ label }) => this.translate.instant(label) as string),
    );
  }

  /** Ô cây hiện lại nút sâu nhất đã lưu (Lô > Ngăn > Kho > Điểm kho) và mở sẵn đường tới nút đó. */
  private syncLocationNode(): void {
    const { siteId, buildingId, compartmentId, lotId } = this.form.controls;
    const id = lotId.value ?? compartmentId.value ?? buildingId.value ?? siteId.value;
    const nodes = this.locationNodes();
    expandPathTo(nodes, id);
    this.locationNode.set(findLocationNode(nodes, id));
  }

  private loadKeeper(buildingId: number | null): void {
    if (buildingId == null) {
      this.keeper.set(null);
      return;
    }
    this.service.warehouseKeeper(buildingId).subscribe({
      next: (keeper) => this.keeper.set(keeper),
      error: () => this.keeper.set(null),
    });
  }

  private indexWarehouseTree(roots: WarehouseTreeNode[]): void {
    const nodes = new Map<number, WarehouseTreeNode>();
    const walk = (node: WarehouseTreeNode): void => {
      nodes.set(node.id, node);
      (node.children ?? []).forEach(walk);
    };
    roots.forEach(walk);
    this.warehouseNodes = nodes;
    this.locationNodes.set(buildWarrantyLocationTree(roots));
    // Cây về sau khi bản ghi đã nạp: tách nút kho đã lưu thành Ngăn / Lô rồi hiện lại trên ô cây.
    const current = this.record();
    if (current) {
      this.patchBinFromWarehouse(current);
    }
    this.refreshLotOptions(this.form.controls.compartmentId.value);
    this.syncLocationNode();
  }

  /**
   * Bản ghi chỉ lưu MỘT nút kho sâu nhất (`warehouseId`) → suy ngược Ngăn / Lô theo cây: nút cấp Lô
   * thì cha là Ngăn; nút cấp Ngăn thì chưa chia lô. Bản ghi cũ chỉ tới Kho/Điểm kho thì để trống.
   */
  private patchBinFromWarehouse(record: MaintenanceRecord): void {
    const node = record.warehouseId == null ? undefined : this.warehouseNodes.get(record.warehouseId);
    let compartmentId: number | null = null;
    let lotId: number | null = null;
    if (node?.whLevel === 'LOT') {
      lotId = node.id;
      compartmentId = node.parentId ?? null;
    } else if (node?.whLevel === 'COMPARTMENT') {
      compartmentId = node.id;
    }
    this.form.patchValue({ compartmentId, lotId }, { emitEvent: false });
  }

  private childOptions(parentId: number | null, level: string): QualityOption<number>[] {
    const parent = parentId == null ? undefined : this.warehouseNodes.get(parentId);
    return (parent?.children ?? [])
      .filter((node) => node.whLevel === level)
      .map((node) => ({ value: node.id, label: node.name }));
  }

  /** Lô = nút LOT con của Ngăn; ngăn chưa chia lô thì rỗng và ô Lô không bắt buộc. */
  private refreshLotOptions(compartmentId: number | null): void {
    this.lotOptions.set(this.childOptions(compartmentId, 'LOT'));
    this.syncLotRequired();
  }

  /**
   * Ngày bảo dưỡng kế tiếp = Đến ngày (hoặc Từ ngày) + Chu kỳ tháng.
   */
  private recalcMaintenance(): void {
    if (!this.isMaintenance()) {
      return;
    }
    const controls = this.form.controls;
    const baseDate = controls.serviceToDate.value || controls.serviceFromDate.value;
    const cycle = controls.maintenanceCycleMonths.value;
    if (baseDate && cycle != null && `${cycle}` !== '' && Number(cycle) > 0) {
      controls.nextMaintenanceDate.setValue(addMonths(baseDate, Number(cycle)), { emitEvent: false });
    }
  }

  /**
   * Ngày hết hạn BH = ngày bắt đầu + số tháng (tab Bảo hành: ô tự tính, chỉ đọc) và trạng thái bảo
   * hành theo hôm nay. Backend tính lại khi lưu nên đây chỉ để người dùng thấy ngay.
   */
  private recalcWarranty(): void {
    const controls = this.form.controls;
    const start = controls.warrantyStartDate.value;
    const months = controls.warrantyMonths.value;
    if (!this.isMaintenance() && start && months != null && `${months}` !== '') {
      controls.warrantyEndDate.setValue(addMonths(start, Number(months)), { emitEvent: false });
    }
    this.warrantyState.set(deriveWarrantyState(toApiDate(start), toApiDate(controls.warrantyEndDate.value)));
  }

  /**
   * Tab Bảo hành (bao-hanh-vt-tb.md 23/10, nguồn anh Hà chốt 23/10): Thời hạn BH + Ngày bắt đầu BH tự điền từ tồn kho chi tiết
   * THEO TÊN HÀNG — chọn Số hợp đồng là điền, không chờ chọn vị trí (bug tester 26/10). Số serial, vị trí đã chọn (nút sâu
   * nhất) chỉ để ưu tiên dòng khớp. Chưa có Tên hàng hoặc tồn kho chưa có ngày bảo hành → xóa trống. Backend lấy lại từ
   * tồn kho khi lưu nên đây chỉ để người dùng thấy ngay.
   */
  private refreshStockWarranty(): void {
    if (this.isMaintenance() || this.mode() === 'view') {
      return;
    }
    const controls = this.form.controls;
    const warehouseId =
      controls.lotId.value ?? controls.compartmentId.value ?? controls.buildingId.value ?? controls.siteId.value;
    const goodsId = controls.goodsId.value;
    const seq = ++this.stockRequestSeq;
    if (goodsId == null) {
      this.applyStockWarranty(null);
      this.stockWarrantyMissing.set(false);
      return;
    }
    this.service.warrantyStock(warehouseId, goodsId, controls.serialNo.value).subscribe({
      next: (info) => {
        if (seq !== this.stockRequestSeq) {
          return;
        }
        this.applyStockWarranty(info);
        this.stockWarrantyMissing.set(!info?.warrantyStartDate);
      },
      error: () => {
        if (seq === this.stockRequestSeq) {
          this.applyStockWarranty(null);
          this.stockWarrantyMissing.set(true);
        }
      },
    });
  }

  private applyStockWarranty(info: WarrantyStockInfo | null): void {
    const controls = this.form.controls;
    controls.warrantyMonths.setValue(info?.warrantyMonths ?? null, { emitEvent: false });
    controls.warrantyStartDate.setValue(fromApiDate(info?.warrantyStartDate), { emitEvent: false });
    controls.warrantyEndDate.setValue(fromApiDate(info?.warrantyEndDate), { emitEvent: false });
    this.warrantyState.set(deriveWarrantyState(info?.warrantyStartDate ?? null, info?.warrantyEndDate ?? null));
  }

  /** Bản ghi -> giá trị form: ngày chuỗi API thành `Date`, text null thành chuỗi rỗng. */
  private toFormValue(record: MaintenanceRecord) {
    return {
      contractNo: orNull(record.contractNo),
      contractSignDate: orNull(record.contractSignDate),
      planId: orNull(record.planId),
      orderId: orNull(record.orderId),
      importDate: fromApiDate(record.importDate),
      goodsCategoryId: orNull(record.goodsCategoryId),
      goodsId: orNull(record.goodsId),
      serialNo: textOf(record.serialNo),
      serialType: orNull(record.serialType),
      lotQty: orNull(record.lotQty),
      siteId: orNull(record.siteId),
      buildingId: orNull(record.buildingId),
      compartmentId: null,
      lotId: null,
      warrantyMonths: orNull(record.warrantyMonths),
      warrantyStartDate: fromApiDate(record.warrantyStartDate),
      warrantyEndDate: fromApiDate(record.warrantyEndDate),
      warrantyType: orNull(record.warrantyType ?? record.maintenanceType),
      providerOrg: textOf(record.providerOrg),
      providerAddress: textOf(record.providerAddress),
      defectDesc: textOf(record.defectDesc),
      resultDesc: textOf(record.resultDesc),
      serviceFromDate: fromApiDate(record.serviceFromDate),
      serviceToDate: fromApiDate(record.serviceToDate),
      note: textOf(record.note),
      docNo: textOf(record.docNo),
      equipmentCode: textOf(record.equipmentCode),
      maintenanceCycleMonths: orNull(record.maintenanceCycleMonths),
      lastMaintenanceDate: fromApiDate(record.lastMaintenanceDate),
      nextMaintenanceDate: fromApiDate(record.nextMaintenanceDate),
      acceptanceResult: textOf(record.acceptanceResult),
    };
  }

  private patchFromRecord(record?: MaintenanceRecord): void {
    this.form.reset(undefined, { emitEvent: false });
    if (record) {
      this.form.patchValue(this.toFormValue(record), { emitEvent: false });
    }
    this.keeper.set(record?.keeper ?? null);
    this.serialType.set(record?.serialType ?? null);
    this.parts.set(
      (record?.parts ?? []).map((part) => ({
        key: `PART-${++this.partSeq}`,
        partName: part.partName ?? '',
        partSerialNo: part.partSerialNo ?? '',
      })),
    );
    this.loadGoodsOptions(record?.goodsCategoryId ?? null);
    if (record) {
      this.patchBinFromWarehouse(record);
    }
    this.refreshLotOptions(this.form.controls.compartmentId.value);
    this.syncLocationNode();
    this.locationMissing.set([]);
    this.refreshContractGoods(record?.contractNo ?? null, false);
    if (record?.goodsId != null && !this.contractGoods().length) {
      // Hàng đã lưu nằm ngoài danh sách của hợp đồng → vẫn phải hiện được tên trong ô chọn.
      this.loadGoodsOptions(record.goodsCategoryId ?? null);
    }
    this.recalcWarranty();
    this.recalcMaintenance();
    this.loadAttachments(record);
    this.form.markAsPristine();
  }

  /**
   * Khóa ô theo chế độ. Tab Bảo hành: Ngày hết hạn BH luôn khóa (bắt đầu + số tháng); Loại VTTB /
   * Tên hàng khóa khi lấy theo hợp đồng; Đơn vị + Địa chỉ BH khóa khi Loại bảo hành = Theo HĐ.
   */
  private applyModeToForm(): void {
    if (this.mode() === 'view') {
      this.form.disable({ emitEvent: false });
      return;
    }
    this.form.enable({ emitEvent: false });
    this.syncContractLocks();
    this.fillProviderFromContract();
    if (!this.isMaintenance()) {
      // Ngày hết hạn = bắt đầu + số tháng (tự tính).
      this.form.controls.warrantyEndDate.disable({ emitEvent: false });
      // Ngày nhập: Text (khóa) — "màn Thêm mới không tự điền, chỉ hiển thị giá trị đã lưu của hồ sơ" (md, bug tester 26/10).
      this.form.controls.importDate.disable({ emitEvent: false });
      // Thời hạn BH + Ngày bắt đầu BH: Tự điền, khóa (đặc tả) — theo tồn kho, xem `refreshStockWarranty`.
      this.form.controls.warrantyMonths.disable({ emitEvent: false });
      this.form.controls.warrantyStartDate.disable({ emitEvent: false });
    } else {
      this.form.controls.nextMaintenanceDate.disable({ emitEvent: false });
    }
  }

  private loadAttachments(record?: MaintenanceRecord): void {
    this.removedDocumentIds = [];
    this.attachments.set([]);
    if (record?.id == null) {
      return;
    }
    this.service.attachments(record.id).subscribe({
      next: (rows) => {
        this.attachments.set(rows);
        for (const row of rows) {
          this.ensureAttachmentGoods(row.goodsCategoryId);
        }
      },
      error: () => this.attachments.set([]),
    });
  }

  /** Nút "+" chỉ thêm dòng trống (đặc tả). */
  addAttachment(): void {
    this.attachments.update((rows) => [
      ...rows,
      { key: `NEW-${++this.attachmentSeq}`, goodsCategoryId: null, goodsId: null, issuer: null, fileName: '', file: null },
    ]);
  }

  removeAttachment(row: WarrantyAttachmentRow): void {
    if (row.documentId) {
      this.removedDocumentIds.push(row.documentId);
    }
    this.attachments.update((rows) => rows.filter((item) => item.key !== row.key));
    this.form.markAsDirty();
  }

  updateAttachment(row: WarrantyAttachmentRow, patch: Partial<WarrantyAttachmentRow>): void {
    const categoryChanged = 'goodsCategoryId' in patch;
    // đổi Loại hàng → reset Tên hàng
    const changes = categoryChanged ? { ...patch, goodsId: null } : patch;
    if (categoryChanged) {
      this.ensureAttachmentGoods(changes.goodsCategoryId ?? null);
    }
    this.attachments.update((rows) => rows.map((item) => (item.key === row.key ? { ...item, ...changes } : item)));
    this.form.markAsDirty();
  }

  attachmentGoodsOptions(goodsCategoryId: number | null): QualityOption<number>[] {
    return goodsCategoryId == null ? [] : (this.attachmentGoods().get(goodsCategoryId) ?? []);
  }

  private ensureAttachmentGoods(goodsCategoryId: number | null): void {
    if (goodsCategoryId == null || this.attachmentGoods().has(goodsCategoryId)) {
      return;
    }
    this.optionService.goodsOptions(goodsCategoryId).subscribe({
      next: (options) =>
        this.attachmentGoods.update((cache) => new Map(cache).set(goodsCategoryId, options)),
      error: () => this.attachmentGoods.update((cache) => new Map(cache).set(goodsCategoryId, [])),
    });
  }

  /** Chọn tệp cho 1 dòng — chỉ PDF/JPG/PNG ≤ 20MB (đặc tả); sai thì báo và bỏ tệp. */
  /** Nút ghim giấy của 1 dòng: mở hộp chọn tệp dùng chung, nhớ dòng đang chọn. */
  pickAttachmentFor(row: WarrantyAttachmentRow): void {
    this.pickingAttachmentKey = row.key;
    this.attachmentFileInput()?.nativeElement.click();
  }

  handleAttachmentFilePicked(event: Event): void {
    const row = this.attachments().find((item) => item.key === this.pickingAttachmentKey);
    this.pickingAttachmentKey = null;
    if (row) {
      this.pickAttachmentFile(row, event);
    } else {
      (event.target as HTMLInputElement).value = '';
    }
  }

  pickAttachmentFile(row: WarrantyAttachmentRow, event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) {
      return;
    }
    const ext = file.name.split('.').pop()?.toLowerCase() ?? '';
    if (!(MAINTENANCE_ATTACHMENT_EXTENSIONS as readonly string[]).includes(ext)) {
      this.toastService.error(this.translate.instant('qualityMaintenance.attachment.invalidType'));
      return;
    }
    if (file.size > MAINTENANCE_ATTACHMENT_MAX_BYTES) {
      this.toastService.error(this.translate.instant('qualityMaintenance.attachment.tooLarge', { name: file.name }));
      return;
    }
    this.updateAttachment(row, { file, fileName: file.name });
  }

  /** Nút Xem: tệp đã lưu mở qua API (có token); tệp vừa chọn mở thẳng từ máy. */
  viewAttachment(row: WarrantyAttachmentRow, event: Event): void {
    if (row.file) {
      event.preventDefault();
      const url = URL.createObjectURL(row.file);
      window.open(url, '_blank');
      setTimeout(() => URL.revokeObjectURL(url), 60_000);
      return;
    }
    this.fileDownload.open(row.fileId, row.fileName, event);
  }

  /** Xem -> Chỉnh sửa tại chỗ. */
  handleSwitchToEdit(): void {
    this.mode.set('edit');
    this.applyModeToForm();
  }

  handleRequestDelete(): void {
    this.deleteRequested.emit();
  }

  /** Ô Thời hạn bảo hành: chặn gõ "-", "+", "e" (tester 21/10). */
  handleMonthsKeydown(event: KeyboardEvent): void {
    blockSignKeys(event);
  }

  /** Tab Bảo hành: "Đến ngày" trước "Từ ngày" của khoảng bảo hành → báo dưới ô và chặn Lưu (tester 21/10). */
  serviceRangeReversed(): boolean {
    const { serviceFromDate, serviceToDate } = this.form.controls;
    return !this.isMaintenance() && isReversedDateRange(serviceFromDate.value, serviceToDate.value);
  }

  // ----- Bảng Bộ phận thiết bị (kiểu quản lý serial = 3) -----------------------------------------

  /** Nút "+" dưới bảng chỉ thêm 1 dòng trống (md dòng 93). */
  addPart(): void {
    this.parts.update((rows) => [...rows, { key: `PART-${++this.partSeq}`, partName: '', partSerialNo: '' }]);
    this.form.markAsDirty();
  }

  removePart(row: PartRow): void {
    this.parts.update((rows) => rows.filter((item) => item.key !== row.key));
    this.form.markAsDirty();
  }

  updatePart(row: PartRow, patch: Partial<Pick<PartRow, 'partName' | 'partSerialNo'>>): void {
    this.parts.update((rows) => rows.map((item) => (item.key === row.key ? { ...item, ...patch } : item)));
    this.form.markAsDirty();
  }

  /** Ô Số lượng theo lô: chặn gõ "-", "+", "e" như ô Thời hạn bảo hành — số nguyên > 0 còn lại kiểm khi Lưu. */
  handleLotQtyKeydown(event: KeyboardEvent): void {
    blockSignKeys(event);
  }

  // ----- Validate khi Lưu / Lưu và gửi duyệt ------------------------------------------------------

  /** Popup "Thông báo" (nút OK) — các lỗi Lưu mà md yêu cầu hiện bằng popup thay vì toast hay dòng đỏ dưới ô. */
  private showNotice(messageKey: string, params?: Record<string, unknown>): void {
    const data: QualityNoticeDialogData = { message: this.translate.instant(messageKey, params) };
    this.dialogService.openDialog(QualityNoticeDialogComponent, data, { width: '480px' }).subscribe();
  }

  /** Cuộn tới ô cây vị trí kho để người dùng thấy dòng lỗi dưới ô (md: "màn cuộn tới ô, không lưu"). */
  private scrollToLocation(): void {
    document.getElementById('locationId')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }

  /**
   * Validate tab Bảo hành theo `bao-hanh-vt-tb.md` "Validate", theo ĐÚNG thứ tự md; trả `false` khi đã báo lỗi (không lưu):
   * 1. Đơn vị/vị trí lưu kho — kiểm TRƯỚC, lỗi dưới ô + cuộn tới ô (cả 4 cấp Điểm kho, Kho, Ngăn, Lô đều bắt buộc).
   * 2. Popup "Vui lòng nhập/chọn các trường bắt buộc: …" — Số hợp đồng, Kiểu quản lý serial, Số serial lô/tổng (theo nhãn
   *    đang hiện), Loại bảo hành, Đơn vị bảo hành, Địa chỉ, Mô tả lỗi, Kết quả xử lý.
   * 3. Kiểu 1: "Số lượng theo lô phải là số nguyên lớn hơn 0." — 4. Kiểu 3: thiếu Số serial bộ phận ở dòng STT, rồi serial trùng.
   * 5. "Không xác định được Loại vật tư thiết bị / Tên hàng theo Số hợp đồng đã chọn." — 6. Khoảng bảo hành đảo ngược (toast).
   */
  private validateWarranty(): boolean {
    const controls = this.form.controls;
    const raw = this.form.getRawValue();

    if ([raw.siteId, raw.buildingId, raw.compartmentId, raw.lotId].some((id) => id == null)) {
      this.form.markAllAsTouched();
      this.refreshLocationMissing();
      this.scrollToLocation();
      return false;
    }

    // Đọc giá trị thô (kể cả ô đã khóa): Đơn vị/Địa chỉ khóa khi "Theo HĐ" mà hợp đồng thiếu Bên B vẫn phải báo thiếu.
    const required: [string, unknown][] = [
      ['qualityMaintenance.field.contractNo', trimOrNull(raw.contractNo)],
      ['qualityMaintenance.field.serialType', raw.serialType],
      [serialNoLabelKey(raw.serialType), trimOrNull(raw.serialNo)],
      ['qualityMaintenance.field.warrantyType', raw.warrantyType],
      ['qualityMaintenance.field.providerOrg', trimOrNull(raw.providerOrg)],
      ['qualityMaintenance.field.providerAddress', trimOrNull(raw.providerAddress)],
      ['qualityMaintenance.field.defectDesc', trimOrNull(raw.defectDesc)],
      ['qualityMaintenance.field.resultDesc', trimOrNull(raw.resultDesc)],
    ];
    const missing = required
      .filter(([, value]) => value == null || value === '')
      .map(([labelKey]) => this.translate.instant(labelKey) as string);
    if (missing.length) {
      this.form.markAllAsTouched();
      this.showNotice('qualityMaintenance.message.requiredFields', { fields: missing.join(', ') });
      return false;
    }

    if (this.showLotQty() && !isValidLotQty(raw.lotQty)) {
      this.showNotice('qualityMaintenance.message.lotQtyInvalid');
      return false;
    }

    if (this.showParts()) {
      const problem = findPartProblem(this.parts());
      if (problem?.kind === 'serialRequired') {
        this.showNotice('qualityMaintenance.message.partSerialRequired', { row: problem.row });
        return false;
      }
      if (problem?.kind === 'duplicate') {
        this.showNotice('qualityMaintenance.message.partSerialDuplicate', { serials: problem.serials.join(', ') });
        return false;
      }
    }

    // Ô Tên hàng khóa nên `required` không áp được: hợp đồng không có dòng hàng thì báo theo md.
    if (controls.goodsId.value == null) {
      this.showNotice('qualityMaintenance.message.goodsUnresolved');
      return false;
    }
    if (this.serviceRangeReversed()) {
      this.toastService.warn(this.translate.instant('qualityMaintenance.message.serviceRangeInvalid'));
      return false;
    }
    if (this.form.invalid) {
      // Còn lỗi định dạng (quá độ dài…) mà các luật trên không bắt — hiện dòng đỏ dưới ô.
      this.form.markAllAsTouched();
      return false;
    }
    return true;
  }

  handleSubmit(submitAfterSave = false): void {
    if (this.isView()) {
      return;
    }
    if (this.isMaintenance()) {
      if (this.form.invalid) {
        this.form.markAllAsTouched();
        this.refreshLocationMissing();
        return;
      }
    } else if (!this.validateWarranty()) {
      return;
    }

    const payload = this.toPayload();

    // Tab Bảo hành, "Lưu và gửi duyệt": popup Hình thức gửi duyệt (+ Gửi duyệt — Ký số khi trong hệ thống) chạy TRƯỚC khi
    // lưu (md: "Xác nhận → người lập nhập PIN … rồi lưu"). Hủy ở popup nào thì không lưu gì, form giữ nguyên để sửa tiếp.
    if (submitAfterSave && !this.isMaintenance()) {
      this.facade.askWarrantySubmitChoice().subscribe((choice) => {
        if (choice) {
          this.persist(payload, true, choice);
        }
      });
      return;
    }
    this.persist(payload, submitAfterSave);
  }

  /** Giá trị form -> payload lưu — gọi sau khi đã qua validate. */
  private toPayload(): MaintenanceRequest {
    const raw = this.form.getRawValue();
    const current = this.record();
    const serviceEndDate = raw.serviceToDate || raw.serviceFromDate;
    const calculatedNextMaintenance =
      this.isMaintenance() && serviceEndDate && raw.maintenanceCycleMonths && Number(raw.maintenanceCycleMonths) > 0
        ? addMonths(serviceEndDate, Number(raw.maintenanceCycleMonths))
        : raw.nextMaintenanceDate;
    const serialType = this.isMaintenance() ? null : raw.serialType;

    return {
      // Sửa: giữ nguyên các cột không có ô trên trang này (backend ghi đè toàn bộ từ DTO).
      ...current,
      id: this.isEdit() ? current?.id : undefined,
      serviceType: this.isMaintenance() ? MAINTENANCE_SERVICE_TYPE.MAINTENANCE : MAINTENANCE_SERVICE_TYPE.WARRANTY,
      docNo: current?.docNo ?? null,
      contractNo: trimOrNull(raw.contractNo),
      contractSignDate: raw.contractSignDate,
      planId: raw.planId,
      orderId: raw.orderId,
      importDate: toApiDate(raw.importDate),
      goodsCategoryId: raw.goodsCategoryId,
      goodsId: raw.goodsId,
      serialNo: trimOrNull(raw.serialNo),
      // Kiểu serial quyết định phần còn lại: Số lượng theo lô chỉ kiểu 1, Bộ phận chỉ kiểu 3 (backend cũng ép như vậy).
      serialType,
      lotQty: serialType === SERIAL_TYPE.LOT && `${raw.lotQty ?? ''}`.trim() !== '' ? Number(raw.lotQty) : null,
      parts: serialType === SERIAL_TYPE.DEVICE_PARTS ? toPartPayload(this.parts()) : [],
      // Ghi nút sâu nhất người dùng đã chọn: Lô > Ngăn > Kho > Điểm kho.
      warehouseId: raw.lotId ?? raw.compartmentId ?? raw.buildingId ?? raw.siteId ?? null,
      warrantyMonths: raw.warrantyMonths == null || `${raw.warrantyMonths}` === '' ? null : Number(raw.warrantyMonths),
      warrantyStartDate: toApiDate(raw.warrantyStartDate),
      warrantyEndDate: toApiDate(raw.warrantyEndDate),
      warrantyType: raw.warrantyType,
      providerOrg: trimOrNull(raw.providerOrg),
      providerAddress: trimOrNull(raw.providerAddress),
      defectDesc: trimOrNull(raw.defectDesc),
      resultDesc: trimOrNull(raw.resultDesc),
      serviceFromDate: toApiDate(raw.serviceFromDate),
      serviceToDate: toApiDate(raw.serviceToDate),
      note: trimOrNull(raw.note),
      equipmentCode: trimOrNull(raw.equipmentCode),
      maintenanceType: this.isMaintenance() ? raw.warrantyType : current?.maintenanceType,
      maintenanceCycleMonths:
        raw.maintenanceCycleMonths == null || `${raw.maintenanceCycleMonths}` === ''
          ? null
          : Number(raw.maintenanceCycleMonths),
      maintenanceCycle:
        raw.maintenanceCycleMonths != null && `${raw.maintenanceCycleMonths}` !== ''
          ? `${raw.maintenanceCycleMonths} tháng/lần`
          : (current?.maintenanceCycle ?? null),
      lastMaintenanceDate: this.isMaintenance()
        ? toApiDate(serviceEndDate)
        : toApiDate(raw.lastMaintenanceDate),
      nextMaintenanceDate: this.isMaintenance()
        ? toApiDate(calculatedNextMaintenance)
        : toApiDate(raw.nextMaintenanceDate),
      acceptanceResult: trimOrNull(raw.acceptanceResult),
    };
  }

  /** Ghi hồ sơ + Khung 3, rồi báo trang cha chuyển sang chế độ Xem (kèm lựa chọn gửi duyệt nếu có). */
  private persist(payload: MaintenanceRequest, submitAfterSave: boolean, submitChoice?: WarrantySubmitChoice): void {
    this.submitting.set(true);
    this.service.save(payload).subscribe({
      next: (record) => {
        const done = () => {
          this.submitting.set(false);
          this.form.markAsPristine();
          this.saved.emit({ record, savedMode: this.mode(), submitAfterSave, submitChoice });
        };
        if (record?.id == null) {
          done();
          return;
        }
        // Khung 3 chỉ ghi được khi hồ sơ đã có id — đồng bộ ngay sau khi lưu hồ sơ.
        this.service.syncAttachments(record.id, this.attachments(), this.removedDocumentIds).subscribe({
          next: done,
          // Hồ sơ đã lưu; lỗi tệp thì interceptor đã báo — vẫn chuyển sang chế độ Xem để thấy phần đã ghi.
          error: done,
        });
      },
      // AppInterceptor + ExceptionHandler đã hiện toast lỗi của backend — không toast lại.
      error: () => this.submitting.set(false),
    });
  }

  /**
   * Hủy: đang sửa một bản ghi đã có thì về lại chế độ Xem (đặc tả), đang thêm mới thì về danh sách.
   * Đã sửa dữ liệu thì hỏi xác nhận trước.
   */
  handleCancel(): void {
    this.confirmDiscard(() => {
      const current = this.record();
      if (this.isEdit() && current) {
        this.mode.set('view');
        this.patchFromRecord(current);
        this.applyModeToForm();
        return;
      }
      this.cancelled.emit();
    });
  }

  handleBack(): void {
    this.confirmDiscard(() => this.cancelled.emit());
  }

  private confirmDiscard(leave: () => void): void {
    if (this.isView() || !this.form.dirty) {
      leave();
      return;
    }
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('qualityMaintenance.message.discardTitle'),
        description: this.translate.instant('qualityMaintenance.message.discardConfirm'),
        iconType: DIALOG_ICON_ENUM.WARNING,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          dialogRef.close(true);
          leave();
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  statusLabel(): string {
    return getApprovalStatusLabel(this.status());
  }

  statusBadge(): StatusType {
    return approvalBadgeStatus(this.status());
  }
}
