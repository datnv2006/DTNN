import {
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  DestroyRef,
  ElementRef,
  computed,
  inject,
  signal,
  type TemplateRef,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  type AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  type ValidationErrors,
  Validators,
} from '@angular/forms';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  type CmmSelectProps,
  CmmTextDirective,
  type ColumnDefinition,
  CmmTextareaDirective,
  CommonDialogService,
  type DatepickerProps,
  ToastService,
  ValidationDirective,
} from '@cdtnn-core/ui';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  ALLOWED_ATTACHMENT_ACCEPT,
  ALLOWED_ATTACHMENT_LABEL,
  ATTACHMENT_MAX_SIZE_MB,
  isAllowedAttachment,
} from '@utils/attachment-file-type';
import { formatDate } from '@utils/format-date';
import { DynamicDialogConfig, DynamicDialogRef } from 'primeng/dynamicdialog';
import { finalize } from 'rxjs';
import {
  type QualityFilePreviewData,
  QualityFilePreviewDialogComponent,
} from '../../../shared/components/file-preview-dialog/file-preview-dialog.component';
import type { QualityDialogMode, QualityDialogResult, QualityOption } from '../../../shared/dto/quality-common.dto';
import {
  DOC_REGISTER_FILE_PREVIEW_DIALOG_WIDTH,
  DOC_REGISTER_MAX_LENGTH,
  DOC_REGISTER_SAVED_TEXT_CODE,
  DOC_REGISTER_SAVED_TEXT_ID,
} from '../../constants/doc-register.const';
import type {
  DocRegisterFormDialogData,
  DocRegisterRecord,
  DocRegisterUploadedDocument,
} from '../../dto/doc-register.dto';
import { DocRegisterService, DocRegisterUploadError } from '../../services/doc-register.service';
import {
  buildContractDateMap,
  goodsOfCategory,
  mapDocRegisterGoodsOptions,
  mapDocRegisterOptions,
  withSavedGoodsOption,
  withSavedOption,
  withSavedTextOption,
} from '../../utils/doc-register.util';
import {
  type DocRegisterAttachmentRow,
  attachmentRowsFromRecord,
  buildDocRegisterRequest,
  emptyFormValue,
  formSnapshot,
  formValueFromRecord,
  hasAttachmentError,
  hasUploadingRow,
  newAttachmentRow,
} from './doc-register-form.util';

/** Tiêu đề popup theo chế độ (md dòng 71, 105); `copy` không dùng ở màn này nên coi như Thêm mới. */
const FORM_TITLE_KEYS: Record<QualityDialogMode, string> = {
  add: 'qualityDocRegister.form.addTitle',
  edit: 'qualityDocRegister.form.editTitle',
  view: 'qualityDocRegister.form.viewTitle',
  copy: 'qualityDocRegister.form.addTitle',
};

/** Ô chữ chỉ có khoảng trắng coi như trống: bắt buộc nhập thì vẫn báo "Vui lòng nhập". */
const requiredNoWhitespace = (control: AbstractControl): ValidationErrors | null =>
  String(control.value ?? '').trim().length === 0 ? { required: true } : null;

/**
 * Popup **Thêm mới / Cập nhật / Chi tiết chứng thư** — MỘT component cho cả ba chế độ (md dòng 69-110).
 *
 * - Thứ tự trường đúng md dòng 75-97, trường đầu là Số hợp đồng; chọn xong tự điền Ngày ký hợp đồng (khóa). Chi cục khóa,
 *   luôn là chi cục của tài khoản đăng nhập (thêm mới) hoặc của bản ghi (sửa/xem). Tên hàng hóa cascade theo Loại hàng.
 * - Nút Lưu chỉ bật khi form KHÁC giá trị ban đầu; Đóng khi đã sửa thì hỏi xác nhận.
 * - Bảng "File tài liệu đính kèm": mỗi dòng là một DOCUMENT, upload NGAY khi chọn tệp để có `documentId` gửi kèm lúc Lưu.
 *   Dòng vừa upload mà bị xóa / đổi tệp, hoặc popup đóng mà chưa lưu, thì xóa DOCUMENT đó để không để rác.
 * - Chế độ Xem: chỉ đọc, không có Trạng thái / Người tạo / Ngày tạo, chỉ nút Đóng.
 *
 * Popup mở qua PrimeNG `DialogService` nên nhận injector GỐC — chỉ `inject()` được service `providedIn: 'root'`; dữ
 * liệu của màn (bản ghi, nguồn combobox) do facade truyền vào `DynamicDialogConfig.data`.
 */
@Component({
  selector: 'dtnn-doc-register-form-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    TranslatePipe,
    CDTNNTableModule,
    CmmButtonComponent,
    CmmDatepickerComponent,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmTextDirective,
    CmmTextareaDirective,
    ValidationDirective,
  ],
  templateUrl: './doc-register-form-dialog.component.html',
  styleUrl: './doc-register-form-dialog.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocRegisterFormDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly service = inject(DocRegisterService);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly toastService = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly dialogConfig = inject(DynamicDialogConfig);
  private readonly dialogRef = inject(DynamicDialogRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly cdr = inject(ChangeDetectorRef);

  private readonly data = this.dialogConfig.data as DocRegisterFormDialogData;
  readonly mode: QualityDialogMode = this.data.mode;
  readonly isView = this.mode === 'view';
  readonly isEdit = this.mode === 'edit';
  /** Bản ghi đầy đủ (kèm tệp đính kèm) khi sửa/xem; trống khi thêm mới. */
  readonly record: DocRegisterRecord | undefined = this.data.record;
  readonly titleKey = FORM_TITLE_KEYS[this.mode];

  readonly maxLength = DOC_REGISTER_MAX_LENGTH;
  readonly attachmentAccept = ALLOWED_ATTACHMENT_ACCEPT;

  /** Chi cục: bản ghi đã lưu giữ nguyên chi cục cũ; thêm mới là chi cục của tài khoản đăng nhập (md dòng 80). */
  readonly orgUnitName = (this.record ? this.record.orgUnitName : this.data.options.currentOrgUnitName) ?? '';

  // ----- Nguồn combobox -------------------------------------------------------------------------
  // Bản ghi cũ có thể trỏ tới giá trị danh mục hiện không còn liệt kê — `withSavedOption` giữ đúng giá trị đó trong danh
  // sách để ô không hiện trống (backend vẫn cho lưu lại nếu không đụng ô đó). Bản ghi nhập từ file có ô chỉ là CHỮ (không
  // khớp danh mục) — `withSavedTextOption` thêm lựa chọn "chữ đã lưu" (md dòng 135: Xem/Sửa vẫn hiển thị giá trị đã lưu).

  private readonly contractOptions = withSavedOption(
    mapDocRegisterOptions(this.data.options.contracts, (o) => o.code),
    this.record?.contractNo,
    this.record?.contractNo,
  );
  private readonly docTypeOptions = withSavedTextOption(
    withSavedOption(
      mapDocRegisterOptions(this.data.options.docTypes, (o) => o.code),
      this.record?.docTypeCode,
      this.record?.docTypeName,
    ),
    this.record?.docTypeCode,
    this.record?.docTypeName,
    DOC_REGISTER_SAVED_TEXT_CODE,
  );
  private readonly warehouseOptions = withSavedTextOption(
    withSavedOption(
      mapDocRegisterOptions(this.data.options.warehouses, (o) => o.id),
      this.record?.warehouseId,
      this.record?.warehouseLabel ?? this.record?.warehouseName,
    ),
    this.record?.warehouseId,
    this.record?.warehouseName,
    DOC_REGISTER_SAVED_TEXT_ID,
  );
  private readonly goodsCategoryOptions = withSavedTextOption(
    withSavedOption(
      mapDocRegisterOptions(this.data.options.goodsCategories, (o) => o.id),
      this.record?.goodsCategoryId,
      this.record?.goodsCategoryName,
    ),
    this.record?.goodsCategoryId,
    this.record?.goodsCategoryName,
    DOC_REGISTER_SAVED_TEXT_ID,
  );
  private readonly supplierOptions = withSavedTextOption(
    withSavedOption(
      mapDocRegisterOptions(this.data.options.suppliers, (o) => o.id),
      this.record?.supplierId,
      this.record?.supplierName,
    ),
    this.record?.supplierId,
    this.record?.supplierName,
    DOC_REGISTER_SAVED_TEXT_ID,
  );
  /** Tổ chức giám định / thử nghiệm dùng chung nguồn `INSPECTIONORG`; giá trị là TÊN. */
  private readonly inspectionOrgOptions = withSavedOption(
    mapDocRegisterOptions(this.data.options.inspectionOrgs, (o) => o.name),
    this.record?.inspectionOrg,
    this.record?.inspectionOrg,
  );
  private readonly testOrgOptions = withSavedOption(
    mapDocRegisterOptions(this.data.options.inspectionOrgs, (o) => o.name),
    this.record?.testOrg,
    this.record?.testOrg,
  );
  /** Toàn bộ tên hàng kèm Loại hàng cha; ô Tên hàng hóa chỉ hiện các tên thuộc Loại hàng đã chọn. */
  private readonly goodsPool = withSavedGoodsOption(mapDocRegisterGoodsOptions(this.data.options.goods), this.record);
  private readonly contractDates = buildContractDateMap(this.data.options.contracts, this.record);

  // ----- Form -----------------------------------------------------------------------------------

  readonly form = this.fb.group({
    contractNo: [null as string | null, Validators.required],
    docTypeCode: [null as string | null, Validators.required],
    docNo: ['', [Validators.required, requiredNoWhitespace]],
    docDate: [null as Date | null, Validators.required],
    warehouseId: [null as number | null],
    goodsCategoryId: [null as number | null, Validators.required],
    // Khóa cho tới khi chọn Loại hàng (md dòng 83); bật/tắt trong `syncGoodsEnabled`.
    goodsId: [{ value: null as number | null, disabled: true }, Validators.required],
    inspectedQty: [null as number | null],
    supplierId: [null as number | null],
    inspectionOrg: [null as string | null, Validators.required],
    testOrg: [null as string | null],
    inspectionPlace: [''],
    physSampleDate: [null as Date | null],
    physResultDate: [null as Date | null],
    foodSafetySampleDate: [null as Date | null],
    foodSafetyResultDate: [null as Date | null],
    reportDate: [null as Date | null],
    bidPackage: [''],
    note: [''],
    description: [''],
  });

  /** Loại hàng đang chọn — nguồn của danh sách Tên hàng hóa. */
  private readonly categoryId = signal<number | null>(null);
  private readonly contractNo = signal<string | null>(null);

  readonly goodsOptions = computed(() => goodsOfCategory(this.goodsPool, this.categoryId()));
  /** Ngày ký hợp đồng tự điền theo Số hợp đồng đã chọn (khóa, không nhập tay — md dòng 76). */
  readonly contractSignDateText = computed(() => {
    const contractNo = this.contractNo();
    return contractNo ? formatDate(this.contractDates.get(contractNo), false) : '';
  });

  // Props cho `cmm-select` / `cmm-datepicker` — dựng sẵn MỘT lần để template không tạo object mới mỗi lần kiểm tra.
  readonly contractProps = this.selectProps('doc-register-contract', this.contractOptions, { autofocus: !this.isView });
  readonly docTypeProps = this.selectProps('doc-register-doc-type', this.docTypeOptions);
  readonly warehouseProps = this.selectProps('doc-register-warehouse', this.warehouseOptions);
  readonly goodsCategoryProps = this.selectProps('doc-register-goods-category', this.goodsCategoryOptions);
  readonly supplierProps = this.selectProps('doc-register-supplier', this.supplierOptions);
  readonly inspectionOrgProps = this.selectProps('doc-register-inspection-org', this.inspectionOrgOptions);
  readonly testOrgProps = this.selectProps('doc-register-test-org', this.testOrgOptions);
  readonly goodsProps = computed(() => {
    const placeholderKey =
      this.categoryId() == null
        ? 'qualityDocRegister.placeholder.pickCategoryFirst'
        : 'qualityDocRegister.placeholder.select';
    return this.selectProps('doc-register-goods', this.goodsOptions(), {
      placeholder: this.translate.instant(placeholderKey),
    });
  });
  readonly dateProps = {
    docDate: this.datePickerProps('doc-register-doc-date'),
    physSampleDate: this.datePickerProps('doc-register-phys-sample-date'),
    physResultDate: this.datePickerProps('doc-register-phys-result-date'),
    foodSafetySampleDate: this.datePickerProps('doc-register-food-safety-sample-date'),
    foodSafetyResultDate: this.datePickerProps('doc-register-food-safety-result-date'),
    reportDate: this.datePickerProps('doc-register-report-date'),
  };

  // ----- Bảng "File tài liệu đính kèm" ------------------------------------------------------------

  readonly attachments = signal<DocRegisterAttachmentRow[]>([]);
  /** Lỗi inline của bảng chỉ hiện sau lần bấm Lưu đầu tiên; sửa xong (đủ dòng có tệp) thì tự mất. */
  private readonly attachmentsTouched = signal(false);
  readonly attachmentError = computed(() => this.attachmentsTouched() && hasAttachmentError(this.attachments()));
  readonly uploading = computed(() => hasUploadingRow(this.attachments()));
  private readonly fileInput = viewChild<ElementRef<HTMLInputElement>>('fileInput');
  private readonly attachmentActionCol = viewChild<TemplateRef<unknown>>('attachmentActionCol');
  private readonly attachmentOrderCol = viewChild<TemplateRef<unknown>>('attachmentOrderCol');
  private readonly attachmentNameCol = viewChild<TemplateRef<unknown>>('attachmentNameCol');
  private readonly attachmentFileCol = viewChild<TemplateRef<unknown>>('attachmentFileCol');
  private readonly attachmentPreviewCol = viewChild<TemplateRef<unknown>>('attachmentPreviewCol');
  /**
   * Cột bảng đính kèm (md dòng 115): STT · Tên tài liệu · Tài liệu đính kèm · (cột hành động, tiêu đề trống: đính kèm file +
   * xóa dòng — chỉ Thêm/Sửa) · Thao tác (👁 Xem tài liệu).
   */
  readonly attachmentColumns = computed<ColumnDefinition[][]>(() => {
    const cell = { showTooltip: false, noEllipsis: true };
    const columns: ColumnDefinition[] = [
      { header: 'common.order', field: '', width: '64px', customTemplate: this.attachmentOrderCol(), ...cell },
      { header: 'qualityDocRegister.attachment.name', field: 'documentName', customTemplate: this.attachmentNameCol(), ...cell },
      { header: 'qualityDocRegister.attachment.file', field: 'fileName', width: '34%', customTemplate: this.attachmentFileCol(), ...cell },
    ];
    if (!this.isView) {
      columns.push({ header: '', field: '', width: '96px', customTemplate: this.attachmentActionCol(), ...cell });
    }
    columns.push({ header: 'common.action', field: '', width: '88px', customTemplate: this.attachmentPreviewCol(), ...cell });
    // cdtnn-table chỉ vẽ ô thân bảng cho cột có `index` (core `computedColumn`) — thiếu là dòng rỗng.
    return [columns.map((column, i) => ({ ...column, index: i + 1 }))];
  });
  /** Giữ DOM dòng theo khóa: gõ Tên tài liệu thay object dòng nhưng ô nhập không bị vẽ lại, mất focus. */
  readonly trackAttachmentRow = (_index: number, row: DocRegisterAttachmentRow): string => row.key;
  /** Dòng đang chờ chọn tệp (khóa `DocRegisterAttachmentRow.key`) — hộp chọn tệp dùng chung một input ẩn. */
  private pickingKey: string | null = null;
  private rowSeq = 0;

  // ----- Trạng thái -----------------------------------------------------------------------------

  readonly submitting = signal(false);
  /** Tăng mỗi khi form đổi giá trị để `dirty` tính lại (form không phải signal). */
  private readonly formTick = signal(0);
  private readonly initialSnapshot: string;
  /** Đã lưu thành công — popup đóng sau đó không được xóa tài liệu vừa gắn vào chứng thư. */
  private saved = false;
  /** Popup đã đóng — upload về muộn thì tài liệu vừa tạo không còn ai dùng, phải xóa. */
  private destroyed = false;

  /** Có thay đổi so với giá trị ban đầu — nút Lưu chỉ bật khi đúng (md dòng 100). */
  readonly dirty = computed(() => {
    this.formTick();
    return formSnapshot(this.form.getRawValue(), this.attachments()) !== this.initialSnapshot;
  });
  readonly canSave = computed(() => this.dirty() && !this.uploading() && !this.submitting());

  constructor() {
    const initial = this.record ? formValueFromRecord(this.record) : emptyFormValue();
    // `emitEvent: false`: nạp giá trị ban đầu không phải thay đổi của người dùng (và không kích hoạt xóa Tên hàng).
    this.form.patchValue(initial, { emitEvent: false });
    this.contractNo.set(initial.contractNo);
    this.categoryId.set(initial.goodsCategoryId);
    this.syncGoodsEnabled();
    this.attachments.set(attachmentRowsFromRecord(this.record?.attachments, () => this.nextRowKey()));
    this.initialSnapshot = formSnapshot(this.form.getRawValue(), this.attachments());
    if (this.isView) {
      this.form.disable({ emitEvent: false });
    }

    this.form.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.formTick.update((tick) => tick + 1));
    this.form.controls.contractNo.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((contractNo) => this.contractNo.set(contractNo));
    this.form.controls.goodsCategoryId.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((categoryId) => this.handleCategoryChange(categoryId));
    this.destroyRef.onDestroy(() => this.cleanup());
  }

  // ----- Cascade Loại hàng → Tên hàng hóa -------------------------------------------------------

  /** Đổi Loại hàng thì xóa Tên hàng đã chọn (md dòng 83) và mở/khóa ô Tên hàng hóa theo có Loại hàng hay chưa. */
  private handleCategoryChange(categoryId: number | null): void {
    this.categoryId.set(categoryId);
    this.form.controls.goodsId.setValue(null);
    this.syncGoodsEnabled();
  }

  private syncGoodsEnabled(): void {
    const goods = this.form.controls.goodsId;
    if (this.categoryId() == null) {
      goods.disable({ emitEvent: false });
    } else {
      goods.enable({ emitEvent: false });
    }
  }

  // ----- Bảng tệp đính kèm ----------------------------------------------------------------------

  handleAddAttachment(): void {
    this.attachments.update((rows) => [...rows, newAttachmentRow(this.nextRowKey())]);
  }

  handleAttachmentName(row: DocRegisterAttachmentRow, value: string): void {
    this.patchRow(row.key, { documentName: value });
  }

  /** Xóa dòng. Tài liệu vừa upload (chưa gắn vào chứng thư) xóa luôn; tài liệu đã lưu để backend gỡ khi Lưu. */
  handleRemoveAttachment(row: DocRegisterAttachmentRow): void {
    if (row.fresh && row.documentId != null) {
      this.deleteDocumentQuietly(row.documentId);
    }
    this.attachments.update((rows) => rows.filter((item) => item.key !== row.key));
  }

  /** Nút ghim giấy của một dòng: mở hộp chọn tệp. */
  handlePickFile(row: DocRegisterAttachmentRow): void {
    if (row.uploading) {
      return;
    }
    this.pickingKey = row.key;
    this.fileInput()?.nativeElement.click();
  }

  handleFilePicked(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    // Xóa giá trị để chọn LẠI đúng tệp vừa rồi vẫn phát `change` (trình duyệt bỏ qua nếu trùng).
    input.value = '';
    const key = this.pickingKey;
    this.pickingKey = null;
    if (!file || key == null) {
      return;
    }
    // `accept` của input chỉ lọc hộp thoại chọn tệp — chọn "All files" vẫn lọt nên phải kiểm lại theo đuôi.
    if (!isAllowedAttachment(file.name)) {
      this.toastService.error(
        this.translate.instant('CDTNN_UPLOAD.INVALID_TYPE', { name: file.name, types: ALLOWED_ATTACHMENT_LABEL }),
      );
      return;
    }
    if (file.size > ATTACHMENT_MAX_SIZE_MB * 1024 * 1024) {
      this.toastService.error(
        this.translate.instant('CDTNN_UPLOAD.INVALID_SIZE', { name: file.name, size: ATTACHMENT_MAX_SIZE_MB }),
      );
      return;
    }
    // Backend bỏ qua tệp rỗng nhưng vẫn tạo tài liệu không có tệp — chặn từ đầu để dòng không hiện như đã đính kèm.
    if (file.size === 0) {
      this.toastService.error(this.translate.instant('qualityDocRegister.attachment.emptyFile', { name: file.name }));
      return;
    }
    this.uploadFile(key, file);
  }

  /**
   * Nút 👁 của dòng (md dòng 118, 135): mở popup "Xem tài liệu" — tệp thật xem / tải xuống, dòng chỉ có tên hiện thông tin dòng,
   * dòng trống báo chưa có tài liệu. Có ở cả Thêm/Sửa lẫn Xem.
   */
  handlePreviewAttachment(row: DocRegisterAttachmentRow): void {
    const data: QualityFilePreviewData = { documentName: row.documentName, fileName: row.fileName, fileId: row.fileId };
    this.dialogService.openDialogWithRef(QualityFilePreviewDialogComponent, data, {
      width: DOC_REGISTER_FILE_PREVIEW_DIALOG_WIDTH,
    });
  }

  private uploadFile(key: string, file: File): void {
    const row = this.attachments().find((item) => item.key === key);
    if (!row) {
      return;
    }
    // `documentName` bắt buộc không trống phía backend: dòng chưa nhập Tên tài liệu thì dùng tên tệp.
    const documentName = row.documentName.trim() || file.name;
    this.patchRow(key, { uploading: true });
    this.service.uploadDocument(file, documentName).subscribe({
      next: (uploaded) => this.applyUploaded(key, uploaded),
      // Trả dòng về trạng thái cũ để chọn lại được. Lỗi HTTP đã được interceptor báo; riêng "backend trả 200 nhưng tệp không
      // dùng được" thì interceptor không biết nên báo ở đây.
      error: (error: unknown) => {
        this.patchRow(key, { uploading: false });
        if (error instanceof DocRegisterUploadError) {
          this.toastService.error(
            this.translate.instant('qualityDocRegister.attachment.uploadFailed', { name: file.name }),
          );
        }
      },
    });
  }

  private applyUploaded(key: string, uploaded: DocRegisterUploadedDocument): void {
    const row = this.attachments().find((item) => item.key === key);
    if (this.destroyed || !row) {
      // Popup đã đóng hoặc dòng đã bị xóa trong lúc upload: tài liệu vừa tạo không còn ai dùng.
      this.deleteDocumentQuietly(uploaded.documentId);
      return;
    }
    // Đổi tệp của dòng đã có tệp MỚI upload (chưa lưu): tài liệu cũ bỏ đi. Tài liệu ĐÃ LƯU thì để backend gỡ khi Lưu.
    if (row.fresh && row.documentId != null) {
      this.deleteDocumentQuietly(row.documentId);
    }
    this.patchRow(key, {
      documentId: uploaded.documentId,
      fileId: uploaded.fileId,
      fileName: uploaded.fileName,
      uploading: false,
      fresh: true,
    });
  }

  private patchRow(key: string, patch: Partial<DocRegisterAttachmentRow>): void {
    this.attachments.update((rows) => rows.map((row) => (row.key === key ? { ...row, ...patch } : row)));
  }

  private nextRowKey(): string {
    this.rowSeq += 1;
    return `ATT-${this.rowSeq}`;
  }

  /** Dọn ngầm: không overlay, không toast lỗi — người dùng không làm gì để biết mà xử lý. */
  private deleteDocumentQuietly(documentId: number): void {
    this.service.deleteDocument(documentId, true).subscribe({ error: () => undefined });
  }

  /** Popup đóng mà chưa lưu: xóa các tài liệu vừa upload trong phiên này. */
  private cleanup(): void {
    this.destroyed = true;
    if (this.saved) {
      return;
    }
    for (const row of this.attachments()) {
      if (row.fresh && row.documentId != null) {
        this.deleteDocumentQuietly(row.documentId);
      }
    }
  }

  // ----- Đóng / Lưu -----------------------------------------------------------------------------

  /** Nút Đóng / dấu × / bấm ra ngoài popup (core gọi đúng tên `handleCancel`). Đã sửa thì hỏi xác nhận (md dòng 99). */
  handleCancel(): void {
    if (this.isView || !this.dirty()) {
      this.dialogRef.close(null);
      return;
    }
    this.feedback.confirmDiscardChanges(() => this.dialogRef.close(null));
  }

  handleSubmit(): void {
    if (this.isView || !this.canSave()) {
      return;
    }
    this.form.markAllAsTouched();
    this.attachmentsTouched.set(true);
    if (this.form.invalid || hasAttachmentError(this.attachments())) {
      this.scrollToFirstError();
      return;
    }

    const request = buildDocRegisterRequest(this.record?.id, this.form.getRawValue(), this.attachments(), this.record);
    this.submitting.set(true);
    const call = this.isEdit && request.id != null ? this.service.update(request) : this.service.create(request);
    call.pipe(finalize(() => this.submitting.set(false))).subscribe({
      next: (record) => {
        this.saved = true;
        const result: QualityDialogResult<DocRegisterRecord> = { record, savedMode: this.mode };
        this.dialogRef.close(result);
      },
      // Lỗi nghiệp vụ của backend (trùng số chứng thư, bản ghi đã Hết hiệu lực…) đã hiện qua interceptor; giữ popup để sửa.
      error: () => undefined,
    });
  }

  /**
   * Cuộn tới ô lỗi đầu tiên (hoặc bảng tệp thiếu dòng hợp lệ) và đặt con trỏ vào đó, để người dùng thấy ngay chỗ phải
   * sửa (prototype: "Định vị con trỏ + cuộn tới trường lỗi đầu tiên").
   */
  private scrollToFirstError(): void {
    // Lớp `ng-touched` của từng ô và lớp `--invalid` của bảng tệp chỉ được vẽ ở lần kiểm tra thay đổi kế tiếp — chưa có thì
    // selector dưới đây không thấy ô lỗi nào (nhất là các ô bắt buộc người dùng chưa chạm tới). Vẽ ngay rồi mới tìm.
    this.cdr.detectChanges();
    const target = this.host.nativeElement.querySelector<HTMLElement>(
      '.field .ng-invalid.ng-touched, .doc-register-form-dialog__table-wrap--invalid',
    );
    if (!target) {
      return;
    }
    target.scrollIntoView({ block: 'center', behavior: 'smooth' });
    const focusable = target.matches('input, textarea')
      ? target
      : target.querySelector<HTMLElement>('input:not([type="hidden"]), textarea, [role="combobox"]');
    focusable?.focus({ preventScroll: true });
  }

  // ----- Dựng props -----------------------------------------------------------------------------

  private selectProps(
    inputId: string,
    options: QualityOption<string | number>[],
    extra: Partial<CmmSelectProps> = {},
  ): CmmSelectProps {
    return {
      inputId,
      options,
      optionLabel: 'label',
      optionValue: 'value',
      filter: true,
      showClear: true,
      fluid: true,
      scrollHeight: '250px',
      placeholder: this.translate.instant('qualityDocRegister.placeholder.select'),
      ...extra,
    };
  }

  private datePickerProps(inputId: string): DatepickerProps {
    return { inputId, dateFormat: 'dd/mm/yy', showIcon: true, showClear: true, styleClass: 'w-full' };
  }
}
