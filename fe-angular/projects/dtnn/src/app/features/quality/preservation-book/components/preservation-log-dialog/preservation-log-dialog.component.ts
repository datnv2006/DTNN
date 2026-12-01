import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, type OnInit, type TemplateRef, computed, inject, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmCheckboxComponent,
  CommonDialogService,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  CmmRadiobuttonComponent,
  CmmTextareaDirective,
  StatusBadgeDirective,
  type ColumnDefinition,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { fromApiDateTime } from '@utils/format-date';
import moment from 'moment';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { type ReasonDialogLabels, RejectDialogComponent } from '../../../shared/components/reject-dialog/reject-dialog.component';
import type { QualityDialogMode, QualityOption } from '../../../shared/dto/quality-common.dto';
import {
  PRESERVATION_BOOK_MAX_LENGTH,
  PRESERVATION_CHECK_TYPE_OPTIONS,
} from '../../constants/preservation-book.const';
import {
  INDICATOR_GROUPS,
  INDICATOR_GROUP_LABELS,
  type IndicatorGroup,
  type LogItemRow,
  type LogVerdict,
  autoPassOf,
  buildLogItemRows,
  checkPeriodText,
  itemProblemReason,
  incidentTargetSummary,
  itemProblems,
  logVerdict,
  needsValue,
  rowsFromSavedItems,
} from '../../constants/preservation-log.util';
import type {
  PreservationCheckType,
  PreservationIncidentFile,
  PreservationLog,
  PreservationLogDialogData,
  PreservationLogDialogResult,
  PreservationSignDialogData,
} from '../../dto/preservation-book.dto';
import { PreservationSignDialogComponent } from '../preservation-sign-dialog/preservation-sign-dialog.component';
import {
  PreservationNoticeDialogComponent,
  type PreservationNoticeDialogData,
} from '../preservation-notice-dialog/preservation-notice-dialog.component';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';

const DIALOG_TITLE_KEYS: Record<QualityDialogMode, string> = {
  add: 'qualityPreservationBook.logForm.addTitle',
  edit: 'qualityPreservationBook.logForm.editTitle',
  view: 'qualityPreservationBook.logForm.viewTitle',
  copy: 'qualityPreservationBook.logForm.addTitle',
};

/** Giờ địa phương KHÔNG kèm offset: backend nhận `LocalDateTime`. */
const LOG_DATETIME_FORMAT = 'YYYY-MM-DDTHH:mm:ss';

/**
 * Modal **"Ghi chép bảo quản"** — một lần ghi của sổ (`PRESERVATION_LOG` + `PRESERVATION_LOG_ITEM`),
 * theo đặc tả `So-bao-quan.md` 30/09.
 *
 * Mục 1 "Thông tin chung": Loại kiểm tra → tự sinh Kỳ kiểm tra; Mục 2 "Chỉ tiêu": chọn Loại kiểm
 * tra là nạp chỉ tiêu đang hiệu lực của Danh mục chỉ tiêu sổ bảo quản khớp Loại hàng + Tên hàng của
 * sổ, gom theo Loại chỉ tiêu, kèm 3 chỉ tiêu Điều kiện bảo quản cố định.
 *
 * Modal KHÔNG ghi API: trả bản ghi về nơi gọi (trang chi tiết gộp vào lưới rồi lưu cùng sổ, hoặc
 * gọi thẳng API thêm ghi chép khi sổ Đã duyệt + Đã mở).
 *
 * <p>Đặc tả 12/10: <b>bắt buộc "Ký số ngay" (Mã PIN) trước khi Lưu</b> — PIN đi kèm bản ghi, backend ký cùng
 * lúc lưu (lưu = Đã duyệt); sửa nội dung sau khi ký thì phải ký lại. Chế độ Xem của ghi chép đã ký, chưa hủy có
 * nút <b>Hủy bản ghi</b> cạnh Đóng (popup lý do ≤ 1000 ký tự) — modal trả `cancelReason`, nơi gọi gọi API.</p>
 *
 * <p><b>Chưa làm — các mục đặc tả đánh dấu [Mô phỏng]</b>: quét mã QR + đồng hồ 15 phút, nút "Lấy
 * từ IoT", "Xử lý sự cố" (gọi sang QLVB/IoT). Ô Xử lý sự cố vẫn hiển thị khi bản ghi có dữ liệu.</p>
 */
@Component({
  selector: 'dtnn-preservation-log-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CmmTextareaDirective,
    CmmCheckboxComponent,
    CmmRadiobuttonComponent,
    CDTNNTableModule,
    ValidationDirective,
    StatusBadgeDirective,
  ],
  templateUrl: './preservation-log-dialog.component.html',
  styleUrl: './preservation-log-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PreservationLogDialogComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly translate = inject(TranslateService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly feedback = inject(CrudFeedbackService);

  private readonly dialogData = this.dialogConfig.data as PreservationLogDialogData | undefined;
  private readonly initialMode: QualityDialogMode = this.dialogData?.mode ?? 'add';

  readonly mode = signal<QualityDialogMode>(this.initialMode);
  readonly editData = this.dialogData?.editData;
  readonly book = this.dialogData?.book;

  readonly isView = computed(() => this.mode() === 'view');
  readonly title = computed(() => DIALOG_TITLE_KEYS[this.mode()]);

  readonly maxLength = PRESERVATION_BOOK_MAX_LENGTH;
  readonly checkTypeOptions: QualityOption<string>[] =
    this.dialogData?.checkTypeOptions?.length ? this.dialogData.checkTypeOptions : PRESERVATION_CHECK_TYPE_OPTIONS;
  readonly boolOptions: QualityOption<string>[] = [
    { value: 'Có', label: 'Có' },
    { value: 'Không', label: 'Không' },
  ];

  /** Ô "Lô/Ngăn/Kho kiểm tra" của Mục 1 — khóa theo sổ đang mở, kèm Loại hàng. */
  readonly locationLabel = computed(() => {
    const book = this.book;
    const place = [book?.lotName, book?.compartmentName, book?.buildingName].filter(Boolean).join(' / ');
    return [place || book?.binName, book?.goodsCategoryName].filter(Boolean).join(' — ') || '—';
  });

  readonly form = this.fb.group({
    checkType: [{ value: null as string | null, disabled: this.initialMode === 'view' }, Validators.required],
    logDate: [{ value: null as Date | null, disabled: this.initialMode === 'view' }, Validators.required],
    // Người thực hiện + Chức danh: tự điền theo thủ kho phụ trách lô/ngăn/kho và KHÓA ở mọi chế độ (md: "Text (khóa) …
    // readonly"; tester 16/10: trước đây hiện tên đăng nhập và sửa tay được). Control đã khóa thì Validators không chạy —
    // xem kiểm tay "Người thực hiện" ở `validateContent`.
    performer: [{ value: '', disabled: true }, Validators.maxLength(PRESERVATION_BOOK_MAX_LENGTH.logPerformer)],
    performerPosition: [
      { value: '', disabled: true },
      Validators.maxLength(PRESERVATION_BOOK_MAX_LENGTH.logPerformerPosition),
    ],
    note: [
      { value: '', disabled: this.initialMode === 'view' },
      Validators.maxLength(PRESERVATION_BOOK_MAX_LENGTH.logNote),
    ],
    // Ô "Có sự cố" (đặc tả 21/10): mặc định không tick, người dùng tick — không tự tick theo Kết quả kiểm tra.
    hasIncident: [{ value: false, disabled: this.initialMode === 'view' }],
  });

  /** Màu nhãn thanh tổng hợp: Đang kiểm tra xanh dương · Đạt quy chuẩn xanh lá · Không đạt đỏ. */
  readonly verdictBadge: Record<LogVerdict, 'blue' | 'active' | 'danger'> = {
    CHECKING: 'blue',
    PASS: 'active',
    FAIL: 'danger',
  };

  /**
   * Tóm tắt "Đối tượng có sự cố" (Sổ Vật tư - thiết bị): CHỈ HIỂN THỊ ở đây khi đã nhập — Đối tượng / Phụ kiện / Số lượng nhập ở
   * popup "Nhập kết quả xử lý sự cố", KHÔNG nhập ở popup Ghi chép (So-bao-quan.md 28/10, dòng 176). null = chưa nhập → ẩn ô.
   */
  readonly incidentSummary: string | null = this.editData
    ? incidentTargetSummary(this.editData, (key, params) => this.translate.instant(key, params))
    : null;

  /** File đính kèm kết quả xử lý sự cố (chỉ có khi đã nhập kết quả). */
  readonly incidentFiles = signal<PreservationIncidentFile[]>(this.dialogData?.editData?.incidentFiles ?? []);

  /** Các dòng chỉ tiêu của Mục 2. */
  readonly rows = signal<LogItemRow[]>([]);
  private readonly criteriaNameCol = viewChild<TemplateRef<unknown>>('criteriaNameCol');
  private readonly criteriaValueCol = viewChild<TemplateRef<unknown>>('criteriaValueCol');
  private readonly criteriaResultCol = viewChild<TemplateRef<unknown>>('criteriaResultCol');
  private readonly criteriaReasonCol = viewChild<TemplateRef<unknown>>('criteriaReasonCol');
  /** Cột bảng chỉ tiêu (mỗi nhóm 1 bảng): Chỉ tiêu · Giá trị · Đạt/Không đạt · Lý do không đạt. */
  readonly criteriaColumns = computed<ColumnDefinition[][]>(() => {
    const cell = { showTooltip: false, noEllipsis: true };
    const columns: ColumnDefinition[] = [
        { header: 'qualityPreservationBook.logForm.criteriaName', field: 'criteriaName', width: '28%', customTemplate: this.criteriaNameCol(), ...cell },
        { header: 'qualityPreservationBook.logForm.measuredValue', field: 'measuredValue', width: '24%', customTemplate: this.criteriaValueCol(), ...cell },
        { header: 'qualityPreservationBook.logForm.result', field: 'isPass', width: '190px', customTemplate: this.criteriaResultCol(), ...cell },
        { header: 'qualityPreservationBook.logForm.failReason', field: 'failReason', customTemplate: this.criteriaReasonCol(), ...cell },
    ];
    // cdtnn-table chỉ vẽ ô thân bảng cho cột có `index` (core `computedColumn`) — thiếu là dòng rỗng.
    return [columns.map((column, i) => ({ ...column, index: i + 1 }))];
  });
  /** Giữ DOM dòng theo khóa chỉ tiêu: gõ giá trị đo thay object dòng nhưng ô nhập không bị vẽ lại, mất focus. */
  readonly trackCriteriaRow = (_index: number, row: LogItemRow): string => row.key;
  readonly criteriaLoading = signal(false);
  /**
   * Mã PIN đã nhập ở "Ký số ngay" — có thì coi như đã ký nội dung HIỆN TẠI; mọi thay đổi sau đó xóa PIN
   * (ký lên nội dung cũ không còn giá trị). Không lưu ở đâu khác, gửi kèm khi Lưu.
   */
  readonly pin = signal<string | null>(null);
  readonly signedNow = computed(() => !!this.pin());

  /** "Hủy bản ghi": chỉ khi Xem một ghi chép đã lưu, ĐÃ KÝ, chưa hủy và nơi gọi cho phép. */
  readonly canCancel = computed(
    () =>
      this.isView() &&
      !!this.dialogData?.allowCancel &&
      !!this.editData?.id &&
      !!this.editData?.signed &&
      this.editData?.status !== 'DA_HUY',
  );

  /** Đã bấm Lưu một lần → mới tô đỏ các ô còn thiếu. */
  readonly submitted = signal(false);
  /** Phải theo dõi bằng signal: `form.value` không phải signal nên computed không tự tính lại. */
  private readonly checkType = signal<string | null>(null);
  private readonly logDate = signal<Date | null>(null);

  /** Kỳ kiểm tra tự sinh; rỗng (Hàng ngày / Đột xuất / chưa chọn) thì ẩn ô. */
  readonly periodText = computed(() => checkPeriodText(this.checkType(), this.logDate()));

  /** Chỉ hiện nhóm nào có chỉ tiêu, theo thứ tự Cảm quan · Kỹ thuật · Hóa lý · Điều kiện bảo quản. */
  readonly groups = computed(() =>
    INDICATOR_GROUPS.map((group) => ({
      key: group,
      label: INDICATOR_GROUP_LABELS[group],
      rows: this.rows().filter((row) => (row.indicatorType as IndicatorGroup) === group),
    })).filter((group) => group.rows.length),
  );

  /**
   * Dòng thông tin sau khi nạp bộ chỉ tiêu (So-bao-quan.md, Nạp bộ chỉ tiêu): "Loại kiểm tra <X> · <Loại hàng> (<Tên
   * hàng>) — có các Loại chỉ tiêu: Cảm quan (n), Kỹ thuật (n), Hóa lý (n)." — chỉ nhóm của danh mục, không tính nhóm
   * Điều kiện bảo quản cố định. Chưa chọn loại / đang nạp / không có chỉ tiêu nào khớp → rỗng.
   */
  readonly criteriaInfo = computed(() => {
    const checkType = this.checkType();
    if (this.isView() || !checkType || this.criteriaLoading()) {
      return '';
    }
    const catalog = this.groups().filter((group) => group.key !== 'DIEU_KIEN_BQ');
    if (!catalog.length) {
      return '';
    }
    const category = this.book?.goodsCategoryName?.trim() ?? '';
    const goodsName = this.book?.goodsName?.trim() ?? '';
    return this.translate.instant('qualityPreservationBook.logForm.criteriaInfo', {
      checkType: this.checkTypeOptions.find((option) => option.value === checkType)?.label ?? checkType,
      goods: goodsName ? `${category} (${goodsName})`.trim() : category,
      groups: catalog.map((group) => `${group.label} (${group.rows.length})`).join(', '),
    });
  });

  /** Đã sửa chỉ tiêu (gõ giá trị / tích / lý do) — cùng `form.dirty` quyết định có hỏi "Xác nhận thoát" khi Hủy bỏ. */
  private readonly rowsTouched = signal(false);

  /** Thanh tổng hợp đầu popup — cập nhật ngay khi tích Đạt / Không đạt. */
  readonly verdictSummary = computed(() => logVerdict(this.rows()));

  /** "N/N chỉ tiêu đạt" — cập nhật ngay khi tích. */
  readonly passSummary = computed(() => {
    const rows = this.rows();
    return { passed: rows.filter((row) => row.isPass === 1).length, total: rows.length };
  });

  /** Chọn Loại kiểm tra rồi mà danh mục không có chỉ tiêu nào khớp → cảnh báo (nhóm cố định vẫn hiện). */
  readonly noCriteriaMatched = computed(
    () =>
      !this.isView() &&
      !!this.checkType() &&
      !this.criteriaLoading() &&
      !this.rows().some((row) => row.criteriaId != null),
  );

  ngOnInit(): void {
    const data = this.editData;
    if (!data) {
      // Ghi chép mới: mặc định bây giờ; Người thực hiện + Chức danh tự điền theo thủ kho phụ trách (đặc tả). Điền tạm
      // theo sổ + "Thủ kho" cho tới khi nạp được Họ tên/chức vụ thật của thủ kho.
      const now = new Date();
      this.form.patchValue(
        {
          logDate: now,
          performer: this.book?.keeper ?? '',
          performerPosition: this.translate.instant('qualityPreservationBook.logForm.defaultPosition'),
        },
        { emitEvent: false },
      );
      this.logDate.set(now);
      this.loadPerformer();
    } else {
      const logDate = fromApiDateTime(data.logDate);
      this.form.patchValue(
        {
          checkType: data.checkType ?? null,
          logDate,
          performer: data.performer ?? '',
          performerPosition: data.performerPosition ?? '',
          note: data.note ?? '',
          hasIncident: !!data.hasIncident,
        },
        { emitEvent: false },
      );
      this.checkType.set(data.checkType ?? null);
      this.logDate.set(logDate);
      if (this.isView()) {
        // Xem lại: dùng đúng BẢN CHỤP bộ chỉ tiêu lúc ghi, không tra lại danh mục.
        this.rows.set(rowsFromSavedItems(data.items));
      } else {
        this.loadCriteria(data.checkType ?? null, true);
      }
    }

    this.form.controls.checkType.valueChanges.subscribe((value) => {
      this.checkType.set(value);
      // Đổi Loại kiểm tra → nạp lại chỉ tiêu và XÓA kết quả đã nhập (đặc tả).
      this.loadCriteria(value, false);
    });
    this.form.controls.logDate.valueChanges.subscribe((value) => this.logDate.set(value));
    // Sửa bất kỳ ô thông tin chung nào sau khi ký → chữ ký không còn khớp nội dung, phải ký lại.
    this.form.valueChanges.subscribe(() => this.pin.set(null));
  }

  /**
   * Họ tên + chức danh của thủ kho phụ trách lô/ngăn/kho cho ghi chép MỚI. Thủ kho chưa khai (trả trống) hoặc nạp lỗi
   * thì giữ giá trị tạm đã điền ở `ngOnInit`; ghi chép đã lưu giữ nguyên người thực hiện đã ghi, không ghi đè lịch sử.
   */
  private loadPerformer(): void {
    const loader = this.dialogData?.loadPerformer;
    if (!loader) {
      return;
    }
    loader().subscribe({
      next: (info) => {
        const name = (info.name ?? '').trim();
        const position = (info.position ?? '').trim();
        const patch: { performer?: string; performerPosition?: string } = {};
        if (name) {
          patch.performer = name;
        }
        if (position) {
          patch.performerPosition = position;
        }
        this.form.patchValue(patch, { emitEvent: false });
      },
      error: () => undefined,
    });
  }

  /**
   * Nạp chỉ tiêu của Danh mục chỉ tiêu sổ bảo quản theo Loại kiểm tra.
   *
   * @param keepSaved giữ kết quả của ghi chép đang sửa (lần nạp đầu); đổi loại thì không giữ.
   */
  private loadCriteria(checkType: string | null, keepSaved: boolean): void {
    const saved = keepSaved ? (this.editData?.items ?? []) : [];
    if (!checkType) {
      this.rows.set([]);
      return;
    }
    const loader = this.dialogData?.loadCriteria;
    if (!loader) {
      this.rows.set(buildLogItemRows([], saved));
      return;
    }
    this.criteriaLoading.set(true);
    loader(checkType).subscribe({
      next: (criteria) => {
        this.rows.set(buildLogItemRows(criteria ?? [], saved));
        this.criteriaLoading.set(false);
        this.submitted.set(false);
      },
      error: () => {
        // Nạp lỗi: vẫn cho ghi nhóm Điều kiện bảo quản cố định thay vì chặn cả modal.
        this.rows.set(buildLogItemRows([], saved));
        this.criteriaLoading.set(false);
      },
    });
  }

  // ----- Thao tác trên một dòng chỉ tiêu ---------------------------------------------------------

  private patchRow(key: string, patch: Partial<LogItemRow>): void {
    this.pin.set(null);
    this.rowsTouched.set(true);
    this.rows.update((rows) => rows.map((row) => (row.key === key ? { ...row, ...patch } : row)));
  }

  /** Nhập giá trị đo: chỉ tiêu tự tính thì tick Đạt/Không đạt ngay theo ngưỡng. */
  setValue(row: LogItemRow, value: string): void {
    const patch: Partial<LogItemRow> = { measuredValue: value };
    if (row.autoPass) {
      const pass = autoPassOf(row.requirement, value, row.iotValue);
      patch.isPass = pass;
      if (pass === 1) {
        patch.failReason = null;
      }
    }
    this.patchRow(row.key, patch);
  }

  /** Ô kiểu Số chỉ nhận 0-9 , . - (đặc tả). */
  setNumberValue(row: LogItemRow, input: HTMLInputElement): void {
    const cleaned = input.value.replace(/[^0-9,.-]/g, '');
    if (cleaned !== input.value) {
      input.value = cleaned;
    }
    this.setValue(row, cleaned);
  }

  /** Kiểu chọn nhiều / checklist: lưu các nhãn đã chọn, nối bằng "; ". */
  toggleOption(row: LogItemRow, label: string, checked: boolean): void {
    const selected = this.selectedOptions(row).filter((item) => item !== label);
    if (checked) {
      selected.push(label);
    }
    this.setValue(row, selected.join('; '));
  }

  selectedOptions(row: LogItemRow): string[] {
    return (row.measuredValue ?? '')
      .split(';')
      .map((item) => item.trim())
      .filter(Boolean);
  }

  /** Chọn Đạt → ô lý do khóa và tự xóa nội dung; chọn Không đạt → mở ô, bắt buộc nhập. */
  setPass(row: LogItemRow, isPass: number): void {
    if (this.isView() || row.autoPass) {
      return;
    }
    this.patchRow(row.key, isPass === 1 ? { isPass, failReason: null } : { isPass });
  }

  setReason(row: LogItemRow, value: string): void {
    this.patchRow(row.key, { failReason: value });
  }

  needsValue(row: LogItemRow): boolean {
    return needsValue(row);
  }

  /** Ô nào của dòng còn thiếu — chỉ tô đỏ sau khi đã bấm Lưu. */
  hasProblem(row: LogItemRow, kind: 'value' | 'result' | 'reason'): boolean {
    return this.submitted() && itemProblems(row).includes(kind);
  }

  // ----- Lưu -------------------------------------------------------------------------------------

  /**
   * Lý do CHƯA ký được (So-bao-quan.md, nút Ký số ngay) theo thứ tự đặc tả: chưa có Người thực hiện → chưa chọn Loại
   * kiểm tra → còn chỉ tiêu chưa hoàn tất (Đã hoàn tất X/Y + danh sách theo nhóm kèm lý do). Đủ điều kiện → null.
   */
  private signBlocker(): PreservationNoticeDialogData | null {
    const raw = this.form.getRawValue();
    // Người thực hiện đã khóa nên `Validators.required` không chạy — kiểm tay: chưa có thủ kho thì không ghi chép được.
    if (!(raw.performer ?? '').trim()) {
      return { message: this.translate.instant('qualityPreservationBook.logForm.performerRequired') };
    }
    if (!raw.checkType) {
      return { message: this.translate.instant('qualityPreservationBook.logForm.checkTypeRequired') };
    }
    if (this.form.invalid) {
      return { message: this.translate.instant('qualityPreservationBook.logForm.generalRequired') };
    }
    const rows = this.rows();
    const pending = rows.filter((row) => itemProblemReason(row) !== null);
    if (!pending.length) {
      return null;
    }
    const groups = this.groups()
      .map((group) => ({
        title: this.groupTitle(group.label),
        items: group.rows
          .map((row) => ({ row, reason: itemProblemReason(row) }))
          .filter((entry) => entry.reason !== null)
          .map((entry) => ({
            name: entry.row.criteriaName ?? '',
            reason: this.translate.instant(`qualityPreservationBook.logForm.${problemKey(entry.reason ?? undefined)}`),
          })),
      }))
      .filter((group) => group.items.length);
    return {
      message: this.translate.instant('qualityPreservationBook.logForm.itemsIncompleteIntro', {
        done: rows.length - pending.length,
        total: rows.length,
      }),
      groups,
    };
  }

  /** Tiêu đề nhóm "Nhóm chỉ tiêu <tên>" — dùng ở bảng và popup "Chưa thể ký số". */
  groupTitle(label: string): string {
    return this.translate.instant('qualityPreservationBook.logForm.groupTitle', { label });
  }

  /** Popup "Chưa thể ký số" (nút Đã hiểu) — thay toast / chữ đỏ (tester TC_QLCL_STDBQ_0166, 0206). */
  private showNotReady(data: PreservationNoticeDialogData): void {
    this.form.markAllAsTouched();
    this.dialogService.openDialog(PreservationNoticeDialogComponent, data, { width: '560px' }).subscribe();
  }

  /** "Ký số ngay" (đặc tả 12/10): chỉ ký khi mọi chỉ tiêu đã đủ → nhập Mã PIN. */
  handleSign(): void {
    if (this.isView()) {
      return;
    }
    this.submitted.set(true);
    const blocker = this.signBlocker();
    if (blocker) {
      this.showNotReady(blocker);
      return;
    }
    // Popup "Ký số ghi chép" (chỉ Mã PIN, nút "Xác nhận ký") — không dùng PinDialog dùng chung vì nó mang tiêu đề
    // "Phê duyệt — Ký số" + nút "Phê duyệt" (tester báo 16/10).
    this.dialogService
      .openDialog(PreservationSignDialogComponent, { mode: 'log' } satisfies PreservationSignDialogData, {
        width: '420px',
      })
      .subscribe((value) => {
        const pin = (value as string | null)?.trim();
        if (pin) {
          this.pin.set(pin);
        }
      });
  }

  handleSubmit(): void {
    if (this.isView()) {
      return;
    }
    this.submitted.set(true);
    // So-bao-quan.md (Lưu ghi chép): chỉ tiêu Không đạt thiếu lý do → báo số dòng còn thiếu; chưa ký → "Vui lòng ký số
    // trước khi lưu ghi chép." (mọi sửa đổi sau khi ký đều xóa chữ ký nên đã ký là nội dung đủ).
    const missingReasons = this.rows().filter((row) => itemProblemReason(row) === 'reason').length;
    if (missingReasons) {
      this.showNotReady({
        message: this.translate.instant('qualityPreservationBook.logForm.failReasonMissing', { count: missingReasons }),
      });
      return;
    }
    if (!this.pin()) {
      this.showNotReady({ message: this.translate.instant('qualityPreservationBook.logForm.signRequired') });
      return;
    }
    const blocker = this.signBlocker();
    if (blocker) {
      this.showNotReady(blocker);
      return;
    }

    const raw = this.form.getRawValue();
    const summary = this.passSummary();
    const record: PreservationLog = {
      ...this.editData,
      id: this.editData?.id,
      bookId: this.book?.id,
      checkType: raw.checkType as PreservationCheckType,
      logDate: raw.logDate ? moment(raw.logDate).format(LOG_DATETIME_FORMAT) : null,
      performer: raw.performer ?? null,
      performerPosition: raw.performerPosition ?? null,
      note: raw.note ?? null,
      hasIncident: !!raw.hasIncident,
      // Bỏ tick thì các cột xử lý về "—" ngay trên lưới; backend xóa kết quả khi lưu.
      ...(raw.hasIncident ? {} : { incidentStatus: null, incidentScope: null, incidentHandling: null, incidentFiles: [] }),
      ...(raw.hasIncident && !this.editData?.incidentStatus ? { incidentStatus: 'DANG_XU_LY' as const } : {}),
      // Để lưới của trang chi tiết hiện ngay trước khi lưu; backend tính lại khi ghi.
      content: `${summary.passed}/${summary.total} chỉ tiêu đạt`,
      result: `${summary.passed}/${summary.total} chỉ tiêu đạt`,
      items: this.rows().map((row, index) => ({
        criteriaId: row.criteriaId ?? null,
        seqNo: index + 1,
        indicatorType: row.indicatorType ?? null,
        criteriaName: row.criteriaName ?? null,
        measureUnit: row.measureUnit ?? null,
        requirement: row.requirement ?? null,
        measuredValue: row.measuredValue ?? null,
        iotValue: row.iotValue ?? null,
        iotAt: row.iotAt ?? null,
        isPass: row.isPass ?? null,
        failReason: row.isPass === 0 ? (row.failReason ?? null) : null,
      })),
      pin: this.pin(),
      // Lưới hiện ✓ ngay; ký thật do backend ghi lúc lưu.
      signed: true,
      status: 'DA_DUYET',
      dirty: !!this.editData?.id,
    };
    const result: PreservationLogDialogResult = { record, savedMode: this.mode() };
    this.dialogRef.close(result);
  }

  /** "Hủy bản ghi" (đặc tả 12/10): popup lý do bắt buộc ≤ 1000 ký tự → trả lý do cho nơi gọi gọi API. */
  handleCancelLog(): void {
    if (!this.canCancel()) {
      return;
    }
    const labels: ReasonDialogLabels = {
      required: true,
      titleKey: 'qualityPreservationBook.logForm.cancelTitle',
      reasonKey: 'qualityPreservationBook.logForm.cancelReason',
      placeholderKey: 'qualityPreservationBook.logForm.cancelPlaceholder',
      confirmKey: 'qualityPreservationBook.logForm.cancelConfirm',
      confirmIcon: 'pi pi-ban',
    };
    this.dialogService.openDialog(RejectDialogComponent, labels, { width: '520px' }).subscribe((value) => {
      const reason = (value as string | null)?.trim();
      if (reason) {
        const result: PreservationLogDialogResult = { record: this.editData, cancelReason: reason };
        this.dialogRef.close(result);
      }
    });
  }

  /** "Xem file" của file đính kèm kết quả xử lý sự cố — nơi mở popup truyền cách mở file. */
  handleOpenIncidentFile(file: PreservationIncidentFile): void {
    this.dialogData?.openIncidentFile?.(file);
  }

  /**
   * Hủy bỏ (Thêm mới / Sửa) / Đóng (Xem). Đang nhập dở → popup "Xác nhận thoát" ("Có thay đổi chưa lưu. Bạn có chắc
   * muốn thoát?", Quay lại / Thoát — So-bao-quan.md, Toolbar popup; tester TC_QLCL_STDBQ_0156).
   */
  handleCancel(): void {
    if (this.isView() || !(this.form.dirty || this.rowsTouched())) {
      this.dialogRef.close(null);
      return;
    }
    this.feedback.confirm({
      titleKey: 'qualityPreservationBook.logForm.exitTitle',
      descriptionKey: 'qualityPreservationBook.logForm.exitConfirm',
      btnCancelLabel: 'qualityPreservationBook.logForm.exitBack',
      btnConfirmLabel: 'qualityPreservationBook.logForm.exitLeave',
      onConfirm: () => this.dialogRef.close(null),
    });
  }
}

/** Khóa i18n lý do chỉ tiêu chưa hoàn tất (`logForm.problem*`). */
function problemKey(reason = 'none'): string {
  return `problem${reason.charAt(0).toUpperCase()}${reason.slice(1)}`;
}
