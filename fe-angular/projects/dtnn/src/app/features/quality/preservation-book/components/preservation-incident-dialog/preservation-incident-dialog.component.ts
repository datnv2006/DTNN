import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, type TemplateRef, computed, inject, signal, viewChild } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmRadiobuttonComponent,
  CmmSelectComponent,
  CmmTextDirective,
  CmmTextareaDirective,
  type ColumnDefinition,
  ToastService,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { type Observable, catchError, concat, finalize, of, toArray } from 'rxjs';
import type { QualityOption } from '../../../shared/dto/quality-common.dto';
import { incidentQtyLabelKey, isValidIncidentQty } from '../../constants/preservation-log.util';
import type {
  PreservationAccessoryOption,
  PreservationIncidentDialogData,
  PreservationIncidentFile,
  PreservationIncidentRequest,
  PreservationIncidentScope,
  PreservationIncidentSubmitForm,
  PreservationIncidentTarget,
} from '../../dto/preservation-book.dto';

/** Kết quả xử lý tối đa 1000 ký tự (đặc tả 21/10). */
export const INCIDENT_HANDLING_MAX = 1000;
/** File đính kèm: PDF/JPG/JPEG/PNG, tối đa 20MB (đặc tả 21/10). */
export const INCIDENT_FILE_MAX_BYTES = 20 * 1024 * 1024;
export const INCIDENT_FILE_ACCEPT = '.pdf,.jpg,.jpeg,.png';
const INCIDENT_FILE_EXTENSIONS = new Set(['pdf', 'jpg', 'jpeg', 'png']);

/** Một dòng bảng file: file đã gắn (có `documentId`) hoặc file vừa chọn chờ upload khi Lưu (có `file`). */
export interface IncidentFileRow {
  key: string;
  fileName: string;
  documentId?: number;
  fileId?: number | null;
  file?: File;
}

/**
 * Popup **"Nhập kết quả xử lý sự cố"** (`So-bao-quan.md` 21/10) — mở từ icon ở dòng nhật ký có sự cố, chưa hủy.
 * Sự cố xử lý NGOÀI hệ thống; xong việc người dùng nhập tay Phạm vi xử lý · Hình thức trình (khi Ngoài thẩm quyền
 * Chi cục) · Kết quả xử lý · file đính kèm. Không có nút lấy dữ liệu (IoT hay nguồn khác).
 *
 * **Sổ Vật tư - thiết bị** (md 28/10) có thêm KHỐI ĐẦU: Đối tượng có sự cố (Hàng hóa mặc định / Phụ kiện) · Phụ kiện (chỉ khi
 * Phụ kiện, bắt buộc) · Số lượng hàng hóa/phụ kiện có sự cố (không bắt buộc, có nhập thì nguyên > 0). Sổ Lương thực / Muối:
 * không có khối này và KHÔNG gửi 4 trường đối tượng lên BE.
 *
 * Lưu: upload LẦN LƯỢT các file mới (giữ đúng thứ tự dòng) rồi gửi toàn bộ `documentIds` — backend gắn id mới, gỡ id
 * đã bị xóa khỏi bảng; dòng nhật ký chuyển Đã xử lý. Popup trả dòng nhật ký đã lưu cho nơi gọi làm tươi bảng.
 */
@Component({
  selector: 'dtnn-preservation-incident-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmButtonComponent,
    CmmInputText,
    CmmRadiobuttonComponent,
    CmmSelectComponent,
    CmmTextDirective,
    CmmTextareaDirective,
    CDTNNTableModule,
    ValidationDirective,
  ],
  templateUrl: './preservation-incident-dialog.component.html',
  styleUrl: './preservation-incident-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PreservationIncidentDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly toastService = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly data = inject(DynamicDialogConfig).data as PreservationIncidentDialogData;

  readonly handlingMax = INCIDENT_HANDLING_MAX;
  readonly fileAccept = INCIDENT_FILE_ACCEPT;
  private nextKey = 0;

  /** Sổ Vật tư - thiết bị: hiện khối Đối tượng có sự cố / Phụ kiện / Số lượng. */
  readonly showAccessoryBlock = !!this.data.showAccessoryBlock;

  readonly form = this.fb.group({
    // Khối đầu (chỉ Sổ Vật tư - thiết bị): mở lại dòng đã lưu thì hiện giá trị đã lưu.
    incidentTarget: [(this.data.log.incidentTarget ?? 'GOODS') as PreservationIncidentTarget],
    incidentAccessoryId: [(this.data.log.incidentAccessoryId ?? null) as number | null],
    incidentQty: [(this.data.log.incidentQty ?? null) as number | null],
    incidentScope: [
      (this.data.log.incidentScope ?? 'IN_AUTHORITY') as PreservationIncidentScope,
      Validators.required,
    ],
    incidentSubmitForm: [(this.data.log.incidentSubmitForm ?? 'TO_TRINH') as PreservationIncidentSubmitForm],
    incidentHandling: [
      this.data.log.incidentHandling ?? '',
      [Validators.required, Validators.maxLength(INCIDENT_HANDLING_MAX)],
    ],
  });

  /** Phải theo dõi bằng signal: `form.value` không phải signal nên computed không tự tính lại. */
  private readonly scope = signal<PreservationIncidentScope | null>(this.form.controls.incidentScope.value);
  /** Chọn Ngoài thẩm quyền Chi cục → hiện Hình thức trình cấp trên (bắt buộc). */
  readonly outOfAuthority = computed(() => this.scope() === 'OUT_AUTHORITY');

  private readonly target = signal<PreservationIncidentTarget>(this.form.controls.incidentTarget.value ?? 'GOODS');
  /** Chọn Phụ kiện → hiện ô Phụ kiện (bắt buộc) và đổi nhãn ô Số lượng. */
  readonly isAccessory = computed(() => this.showAccessoryBlock && this.target() === 'ACCESSORY');
  readonly qtyLabelKey = computed(() => incidentQtyLabelKey(this.target()));
  /** Phụ kiện còn Hiệu lực của hàng hóa (kèm phụ kiện đã lưu dù nay hết hiệu lực — md: "vẫn hiện giá trị đã lưu"). */
  readonly accessoryOptions = signal<QualityOption<number>[]>(this.savedAccessoryOptions());
  private readonly accessoriesLoaded = signal(false);
  /** Hàng hóa chưa có phụ kiện nào trong danh mục → hiện chú thích dưới ô Phụ kiện (md dòng 206). */
  readonly noAccessory = computed(() => this.isAccessory() && this.accessoriesLoaded() && !this.accessoryOptions().length);

  readonly files = signal<IncidentFileRow[]>(
    (this.data.log.incidentFiles ?? []).map((file) => this.savedRow(file)),
  );
  readonly saving = signal(false);

  private readonly fileOrderCol = viewChild<TemplateRef<unknown>>('fileOrderCol');
  private readonly fileNameCol = viewChild<TemplateRef<unknown>>('fileNameCol');
  private readonly fileActionCol = viewChild<TemplateRef<unknown>>('fileActionCol');
  /** Bảng file: STT · Tên file · Hành động (Xem file / Xóa file). */
  readonly fileColumns = computed<ColumnDefinition[][]>(() => {
    const cell = { showTooltip: false, noEllipsis: true };
    const columns: ColumnDefinition[] = [
      { header: 'common.order', field: '', width: '64px', customTemplate: this.fileOrderCol(), ...cell },
      { header: 'qualityPreservationBook.incident.fileName', field: 'fileName', customTemplate: this.fileNameCol(), ...cell },
      { header: 'common.action', field: '', width: '120px', customTemplate: this.fileActionCol(), ...cell },
    ];
    // cdtnn-table chỉ vẽ ô thân bảng cho cột có `index` (core `computedColumn`) — thiếu là dòng rỗng.
    return [columns.map((column, i) => ({ ...column, index: i + 1 }))];
  });
  readonly trackFileRow = (_index: number, row: IncidentFileRow): string => row.key;

  constructor() {
    this.form.controls.incidentScope.valueChanges.subscribe((value) => this.scope.set(value));
    this.form.controls.incidentTarget.valueChanges.subscribe((value) => this.target.set(value ?? 'GOODS'));
    this.loadAccessories();
  }

  /** Phụ kiện đã lưu trên dòng — luôn hiện được ở ô chọn dù danh mục không còn (hết hiệu lực / đổi tên). */
  private savedAccessoryOptions(): QualityOption<number>[] {
    const id = this.data.log.incidentAccessoryId;
    return id == null ? [] : [{ value: id, label: this.data.log.incidentAccessoryName?.trim() || String(id) }];
  }

  /** Nạp phụ kiện qua hàm nơi gọi truyền vào (hiện trả rỗng — danh mục chưa có API). Lỗi coi như rỗng. */
  private loadAccessories(): void {
    if (!this.showAccessoryBlock || !this.data.loadAccessories) {
      this.accessoriesLoaded.set(true);
      return;
    }
    this.data
      .loadAccessories()
      .pipe(catchError(() => of([] as PreservationAccessoryOption[])))
      .subscribe((rows) => {
        const loaded: QualityOption<number>[] = [...rows]
          .sort((a, b) => (a.code ?? '').localeCompare(b.code ?? ''))
          .map((row) => ({ value: row.id, label: row.code ? `${row.name} (${row.code})` : row.name }));
        const saved = this.savedAccessoryOptions();
        this.accessoryOptions.set(saved.length && !loaded.some((o) => o.value === saved[0].value) ? [...loaded, ...saved] : loaded);
        this.accessoriesLoaded.set(true);
      });
  }

  /** Chọn file: chỉ PDF/JPG/JPEG/PNG, ≤ 20MB; hợp lệ thì thêm dòng chờ upload khi Lưu. */
  handleFilePicked(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) {
      return;
    }
    const extension = file.name.split('.').pop()?.toLowerCase() ?? '';
    if (!INCIDENT_FILE_EXTENSIONS.has(extension)) {
      this.toastService.warn(this.translate.instant('qualityPreservationBook.incident.fileTypeInvalid'));
      return;
    }
    if (file.size > INCIDENT_FILE_MAX_BYTES) {
      this.toastService.warn(this.translate.instant('qualityPreservationBook.incident.fileTooLarge'));
      return;
    }
    this.files.update((rows) => [...rows, { key: `new-${this.nextKey++}`, fileName: file.name, file }]);
  }

  handleRemoveFile(row: IncidentFileRow): void {
    this.files.update((rows) => rows.filter((item) => item !== row));
  }

  handleViewFile(row: IncidentFileRow): void {
    if (row.file) {
      const url = URL.createObjectURL(row.file);
      window.open(url, '_blank');
      setTimeout(() => URL.revokeObjectURL(url), 60_000);
      return;
    }
    this.data.openFile({ documentId: row.documentId as number, fileId: row.fileId, fileName: row.fileName });
  }

  handleSubmit(): void {
    if (this.saving()) {
      return;
    }
    const raw = this.form.getRawValue();
    const handling = (raw.incidentHandling ?? '').trim();
    this.form.controls.incidentHandling.setValue(handling);
    this.form.markAllAsTouched();
    // Khối đầu (Sổ Vật tư - thiết bị) kiểm TRƯỚC, đúng thứ tự trên popup (md dòng 206-207).
    if (this.showAccessoryBlock) {
      if (this.isAccessory() && raw.incidentAccessoryId == null) {
        this.toastService.warn(this.translate.instant('qualityPreservationBook.incident.accessoryRequired'));
        return;
      }
      if (!isValidIncidentQty(raw.incidentQty)) {
        this.toastService.warn(
          this.translate.instant(
            this.isAccessory()
              ? 'qualityPreservationBook.incident.qtyInvalidAccessory'
              : 'qualityPreservationBook.incident.qtyInvalidGoods',
          ),
        );
        return;
      }
    }
    if (!raw.incidentScope) {
      this.toastService.warn(this.translate.instant('qualityPreservationBook.incident.scopeRequired'));
      return;
    }
    if (this.outOfAuthority() && !raw.incidentSubmitForm) {
      this.toastService.warn(this.translate.instant('qualityPreservationBook.incident.submitFormRequired'));
      return;
    }
    if (!handling) {
      this.toastService.warn(this.translate.instant('qualityPreservationBook.incident.handlingRequired'));
      return;
    }
    if (handling.length > INCIDENT_HANDLING_MAX) {
      return;
    }

    this.saving.set(true);
    const rows = this.files();
    // Upload LẦN LƯỢT để documentId tăng theo đúng thứ tự dòng (backend xếp file theo thứ tự gắn).
    const uploads: Observable<number>[] = rows.map((row) =>
      row.file ? this.data.uploadFile(row.file) : of(row.documentId as number),
    );
    (uploads.length ? concat(...uploads).pipe(toArray()) : of([] as number[])).subscribe({
      next: (documentIds) =>
        this.save(raw.incidentScope as PreservationIncidentScope, raw.incidentSubmitForm, handling, documentIds, this.targetBody()),
      // AppInterceptor đã hiện toast lỗi upload.
      error: () => this.saving.set(false),
    });
  }

  handleCancel(): void {
    this.dialogRef.close(null);
  }

  /**
   * 4 trường của khối đầu gửi lên BE — CHỈ Sổ Vật tư - thiết bị; sổ Lương thực / Muối không gửi gì (BE lưu null). Phụ kiện
   * gửi kèm "Tên (Mã)" để BE lưu sẵn; Số lượng trống → null.
   */
  private targetBody(): Partial<PreservationIncidentRequest> {
    if (!this.showAccessoryBlock) {
      return {};
    }
    const raw = this.form.getRawValue();
    const accessory = this.isAccessory();
    const accessoryId = accessory ? raw.incidentAccessoryId : null;
    const qty = raw.incidentQty;
    return {
      incidentTarget: raw.incidentTarget,
      incidentAccessoryId: accessoryId,
      incidentAccessoryName:
        accessoryId == null ? null : (this.accessoryOptions().find((option) => option.value === accessoryId)?.label ?? null),
      incidentQty: qty == null || `${qty}`.trim() === '' ? null : Number(qty),
    };
  }

  private save(
    scope: PreservationIncidentScope,
    submitForm: PreservationIncidentSubmitForm | null,
    handling: string,
    documentIds: number[],
    targetBody: Partial<PreservationIncidentRequest>,
  ): void {
    this.data
      .save({
        ...targetBody,
        incidentScope: scope,
        incidentSubmitForm: scope === 'OUT_AUTHORITY' ? submitForm : null,
        incidentHandling: handling,
        documentIds,
      })
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: (saved) => {
          this.toastService.success(this.translate.instant('qualityPreservationBook.incident.saved'));
          this.dialogRef.close(saved);
        },
        // Lỗi nghiệp vụ backend trả thông báo — interceptor chung đã hiện toast.
        error: () => undefined,
      });
  }

  private savedRow(file: PreservationIncidentFile): IncidentFileRow {
    return {
      key: `doc-${file.documentId}`,
      fileName: file.fileName ?? '',
      documentId: file.documentId,
      fileId: file.fileId ?? null,
    };
  }
}
