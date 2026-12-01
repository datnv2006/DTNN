import { HttpErrorResponse } from '@angular/common/http';
import { inject, signal, type Signal } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { saveAs } from 'file-saver';
import { catchError, type Observable, throwError } from 'rxjs';
import { MinistryFormDialogComponent } from './components/ministry-form-dialog/ministry-form-dialog.component';
import type { MinistryApi } from './ministry-api';
import type { MinistryOption, MinistryParams, MinistryWarehouseOption } from './ministry-catalog.dto';
import { MinistryCatalogService } from './ministry-catalog.service';
import { MinistryDocumentService } from './ministry-document.service';
import { base64ToBlob } from './ministry-form.util';
import {
  MINISTRY_EMPTY_FILTER,
  MINISTRY_IMPORT_MAX_BYTES,
  type MinistryScreenConfig,
  XLSX_MIME,
} from './ministry.const';
import type {
  MinistryAttachment,
  MinistryFilter,
  MinistryFormMode,
  MinistryFormResult,
  MinistryImportOutcome,
  MinistryRecord,
  MinistryRequest,
} from './ministry.dto';
import type { MinistryStore } from './ministry.store';

/**
 * Điều phối chung của Nhập / Xuất hàng từ các Bộ/Ngành. Mỗi màn khai một lớp con chỉ để chọn
 * service + store + cấu hình (xem `MinistryImportFacade`), provider ở route.
 *
 * Component và dialog chỉ nói chuyện với facade: danh mục (Bộ, Danh mục hàng, Tên hàng, Kho),
 * tải tệp đính kèm, Lưu đều đi qua đây.
 */
export abstract class MinistryFacadeBase extends FacadeRegistry {
  private readonly catalog = inject(MinistryCatalogService);
  private readonly documents = inject(MinistryDocumentService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);

  readonly list: Signal<MinistryRecord[]>;
  readonly totalRecords: Signal<number>;
  readonly loading: Signal<boolean>;
  readonly currentPage: Signal<number>;
  readonly pageSize: Signal<number>;
  readonly ministries: Signal<MinistryOption[]>;
  readonly methods: Signal<MinistryOption[]>;
  readonly params: Signal<MinistryParams>;
  /** Bộ đầu danh sách (md) — `null` tới khi danh mục Bộ về. */
  readonly defaultMinistryCode: Signal<string | null>;
  readonly importing = signal(false);

  private currentFilter: MinistryFilter = { ...MINISTRY_EMPTY_FILTER };
  private searchRun = 0;

  protected constructor(
    private readonly api: MinistryApi,
    private readonly store: MinistryStore,
    readonly config: MinistryScreenConfig,
  ) {
    super();
    this.list = store.getList;
    this.totalRecords = store.getTotalRecords;
    this.loading = store.getLoading;
    this.currentPage = store.getCurrentPage;
    this.pageSize = store.getPageSize;
    this.ministries = store.getMinistries;
    this.methods = store.getMethods;
    this.params = store.getParams;
    this.defaultMinistryCode = store.getDefaultMinistryCode;
  }

  /** Nạp danh mục → chọn Bộ mặc định → tìm. Không tìm trước khi biết Bộ mặc định (md: không hiện tất cả). */
  init(): void {
    this.catalog.getMethods(this.config.direction).subscribe({ next: (rows) => this.store.setMethods(rows) });
    this.catalog.getParams().subscribe({ next: (p) => this.store.setParams(p) });
    this.catalog.getMinistries().subscribe({
      next: (rows) => {
        this.store.setMinistries(rows);
        const first = rows[0]?.code ?? null;
        this.store.setDefaultMinistryCode(first);
        this.currentFilter = { ...MINISTRY_EMPTY_FILTER, ministryCode: first };
        this.fetchList();
      },
    });
  }

  /** Facade sống theo route nên phải xoá điều kiện lọc cũ khi rời màn (xem `ApDomainFacade.destroy`). */
  destroy(): void {
    this.currentFilter = { ...MINISTRY_EMPTY_FILTER };
    this.importing.set(false);
    this.searchRun++;
    this.store.reset();
  }

  search(filter: MinistryFilter): void {
    this.currentFilter = filter;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  /** Làm mới: bỏ lọc nâng cao, Bộ về Bộ mặc định (không về Tất cả); `keep` = điều kiện giữ lại (từ khoá). */
  resetFilter(keep: Partial<MinistryFilter> = {}): void {
    this.currentFilter = { ...MINISTRY_EMPTY_FILTER, ministryCode: this.store.getDefaultMinistryCode(), ...keep };
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  /** `CDTNNPaginatorState.currentPage` đếm từ 1, store đếm từ 0. */
  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(Math.max(0, (event.currentPage ?? 1) - 1));
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  /** Thêm mới: Bộ đang lọc, còn `Tất cả` thì Bộ mặc định. */
  private dialogMinistryCode(): string {
    return this.currentFilter.ministryCode ?? this.store.getDefaultMinistryCode() ?? '';
  }

  /** `onCreated(ministryCode)` để màn xoá ô lọc; danh sách chuyển sang Bộ của bản ghi vừa thêm để thấy nó ngay. */
  openFormDialog(mode: MinistryFormMode, row?: MinistryRecord, onCreated?: (ministryCode: string) => void): void {
    this.dialogService
      .openDialog(
        MinistryFormDialogComponent,
        { facade: this, mode, id: row?.id, defaultMinistryCode: this.dialogMinistryCode() },
        { width: '880px' },
      )
      .subscribe((value) => {
        const saved = value as (MinistryFormResult & { ministryCode?: string }) | null;
        if (!saved) {
          return;
        }
        if (saved.savedMode === 'edit') {
          this.feedback.showSuccess(`${this.config.i18n}.message.updateSuccess`);
          this.fetchList();
          return;
        }
        this.feedback.showSuccess(`${this.config.i18n}.message.createSuccess`);
        const code = saved.ministryCode ?? this.dialogMinistryCode();
        onCreated?.(code);
        this.resetFilter({ ministryCode: code });
      });
  }

  confirmDelete(row: MinistryRecord): void {
    this.feedback.confirmHardDelete({
      delete$: () => this.api.delete(row.id),
      successKey: `${this.config.i18n}.message.deleteSuccess`,
      onDone: () => {
        // Xoá dòng cuối của trang > 1 thì lùi một trang, tránh hiện trang trống.
        if (this.store.getList().length === 1 && this.store.getCurrentPage() > 0) {
          this.store.setCurrentPage(this.store.getCurrentPage() - 1);
        }
        this.fetchList();
      },
    });
  }

  /** Xuất danh sách theo điều kiện lọc đang áp dụng. */
  exportList(): void {
    this.api.exportList(this.currentFilter).subscribe({ next: (blob) => saveAs(blob, this.config.exportFileName) });
  }

  downloadTemplate(): void {
    this.api.downloadTemplate().subscribe({ next: (blob) => saveAs(blob, this.config.templateFileName) });
  }

  /** `onDone` chạy sau khi BE nhận file (kể cả khi có dòng lỗi) — popup dùng để tự đóng. */
  importFile(file: File, onDone?: () => void): void {
    if (!file.name.toLowerCase().endsWith('.xlsx')) {
      this.feedback.showLocalError(`${this.config.i18n}.message.importWrongType`);
      return;
    }
    if (file.size > MINISTRY_IMPORT_MAX_BYTES) {
      this.feedback.showLocalError(`${this.config.i18n}.message.importTooBig`);
      return;
    }
    this.importing.set(true);
    this.api.importFile(file).subscribe({
      next: (outcome) => {
        this.importing.set(false);
        this.reportImportOutcome(outcome);
        this.resetFilter();
        onDone?.();
      },
      error: () => this.importing.set(false),
    });
  }

  private reportImportOutcome(outcome: MinistryImportOutcome): void {
    const { i18n, resultFileName } = this.config;
    if (outcome.failed > 0) {
      this.toast.warn(this.translate.instant(`${i18n}.message.importResult`, outcome));
    } else {
      this.toast.success(this.translate.instant(`${i18n}.message.importDone`, outcome));
    }
    if (outcome.fileBase64) {
      saveAs(base64ToBlob(outcome.fileBase64, XLSX_MIME), outcome.fileName || resultFileName);
    }
  }

  // ---- Phục vụ dialog Thêm/Sửa/Xem và bộ lọc ----

  getRecord(id: number): Observable<MinistryRecord> {
    return this.api.getById(id);
  }

  save(mode: MinistryFormMode, id: number | undefined, body: MinistryRequest): Observable<MinistryRecord> {
    return mode === 'edit' && id !== undefined ? this.api.update(id, body) : this.api.create(body);
  }

  /** `null` = `Tất cả` (chỉ bộ lọc) — xem `MinistryCatalogService`. */
  categories(ministryCode: string | null): Observable<MinistryOption[]> {
    return this.catalog.getCategories(ministryCode);
  }

  goods(categoryId: number | null, ministryCode: string | null = null): Observable<MinistryOption[]> {
    return this.catalog.getGoods(categoryId, ministryCode);
  }

  warehouses(ministryCode: string | null): Observable<MinistryWarehouseOption[]> {
    return this.catalog.getWarehouses(ministryCode);
  }

  /** Lỗi HTTP đã có toast của interceptor; lỗi khác (BE không lưu được tệp) báo riêng. */
  uploadDocument(file: File): Observable<{ documentId: number }> {
    return this.documents.upload(file, this.config.documentType).pipe(
      catchError((error: unknown) => {
        if (!(error instanceof HttpErrorResponse)) {
          this.feedback.showLocalError(`${this.config.i18n}.message.attachmentUploadFailed`);
        }
        return throwError(() => error);
      }),
    );
  }

  downloadAttachment(file: Pick<MinistryAttachment, 'fileId' | 'fileName'>): void {
    if (file.fileId !== null) {
      this.documents.download(file.fileId).subscribe({ next: (blob) => saveAs(blob, file.fileName) });
    }
  }

  private fetchList(): void {
    // Chỉ nhận kết quả của lượt tìm MỚI NHẤT: lượt cũ về muộn không được đè lên.
    const run = ++this.searchRun;
    this.store.setLoading(true);
    this.api.search(this.currentFilter, this.store.getCurrentPage() + 1, this.store.getPageSize()).subscribe({
      next: (res) => {
        if (run !== this.searchRun) {
          return;
        }
        this.store.setList(res.content, res.totalElements);
        this.store.setLoading(false);
      },
      error: () => run === this.searchRun && this.store.setLoading(false),
    });
  }
}
