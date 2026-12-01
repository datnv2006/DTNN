import { Injectable, inject } from '@angular/core';
import { type Observable, catchError, forkJoin, map, of } from 'rxjs';
import type {
  QualityDialogMode,
  QualityDialogResult,
  QualityOption,
  QualityPageResponse,
  QualityPagingParams,
} from '../shared/dto/quality-common.dto';
import { QUALITY_DEFAULT_SORT } from '../shared/constants/quality-common.const';
import { QualityListFacade } from '../shared/quality-list.facade';
import { QualityOptionService } from '../shared/services/quality-option.service';
import {
  CriteriaImportDialogComponent,
  type QualityCriteriaImportDialogData,
} from './components/criteria-import-dialog/criteria-import-dialog.component';
import { CriteriaItemDialogComponent } from './components/criteria-item-dialog/criteria-item-dialog.component';
import {
  QUALITY_CRITERIA_GOODS_EXPORT_FILE,
  QUALITY_CRITERIA_WAREHOUSE_EXPORT_FILE,
  QUALITY_DOMAIN_TYPE,
  QUALITY_ITEM_SECTION_OPTIONS,
  QUALITY_WAREHOUSE_ITEM_SECTION_OPTIONS,
  type QualityCriteriaScopeConfig,
  criteriaDisplayCode,
} from './constants/quality-criteria.const';
import type {
  QualityCriteriaImportResult,
  QualityCriteriaItem,
  QualityCriteriaItemGridSink,
  QualityCriteriaSearchCriteria,
  QualityCriteriaSet,
} from './dto/quality-criteria.dto';
import { QualityCriteriaService } from './services/quality-criteria.service';
import { QualityCriteriaStore } from './store/quality-criteria.store';

/** Số lý do lỗi nhập file hiện kèm toast — nhiều hơn thì toast dài quá đọc không nổi. */
const MAX_IMPORT_ERRORS_SHOWN = 5;

/**
 * Điều phối màn bộ chỉ tiêu cho CẢ HAI màn "Chỉ tiêu chất lượng" và "Chỉ tiêu kho".
 *
 * Component gọi `configure(scope)` trong `ngOnInit` để nạp cấu hình khác biệt (gọi THAY cho
 * `init()`); mọi chỗ còn lại đọc `scope` từ đây nên không màn nào phải tự nhớ `criteriaGroup`.
 */
@Injectable()
export class QualityCriteriaFacade extends QualityListFacade<QualityCriteriaSet, QualityCriteriaSearchCriteria> {
  private readonly service = inject(QualityCriteriaService);
  private readonly storeRef = inject(QualityCriteriaStore);
  /** Danh mục cho popup dòng chỉ tiêu — nạp ở facade vì dialog không thấy provider của route. */
  private readonly optionService = inject(QualityOptionService);

  private scope?: QualityCriteriaScopeConfig;

  /** Lưới chỉ tiêu của PANEL bung dưới bảng master — sống trong store. */
  private readonly panelSink: QualityCriteriaItemGridSink = {
    items: () => this.storeRef.getItems(),
    setItems: (rows) => this.storeRef.setItems(rows),
    setLoading: (loading) => this.storeRef.setItemsLoading(loading),
  };

  protected override get store(): QualityCriteriaStore {
    return this.storeRef;
  }

  protected override get i18nPrefix(): string {
    return 'qualityCriteria';
  }

  protected override fetch(
    params: QualityCriteriaSearchCriteria & QualityPagingParams,
  ): Observable<QualityPageResponse<QualityCriteriaSet>> {
    return this.service.search({ ...params, criteriaGroup: this.criteriaGroup });
  }

  protected override remove(id: number): Observable<void> {
    return this.service.delete(id);
  }

  protected override rowLabel(row: QualityCriteriaSet): string {
    // Hỏi xóa "bộ chỉ tiêu «<mã>»" phải gọi bằng mã người dùng đang thấy (Mã hàng DTQG của tên hàng).
    return criteriaDisplayCode(row);
  }

  get selectedSet() {
    return this.storeRef.getSelectedSet;
  }

  get items() {
    return this.storeRef.getItems;
  }

  get itemsLoading() {
    return this.storeRef.getItemsLoading;
  }

  /** Nhóm bộ chỉ tiêu của màn đang mở (`HANG` hoặc `KHO`) — ép vào cả filter lẫn payload lưu. */
  get criteriaGroup(): string {
    return this.scope?.fixedGroup ?? '';
  }

  /** `true` = màn Chỉ tiêu kho — popup dòng chỉ tiêu ẩn ô Đơn vị. */
  get warehouseScope(): boolean {
    return this.scope?.warehouseScope ?? false;
  }

  /**
   * Nạp cấu hình màn rồi tải trang đầu. Gọi THAY cho `init()`.
   *
   * Màn có cây lọc KHÔNG tải ngay: trang đầu phải theo node gốc đầu tiên của cây (md: "vào màn tự chọn Loại hàng gốc
   * đầu tiên") — tải ngay thì bảng nháy ra cả danh sách rồi đổi. Component gọi `search()` khi cây về (hoặc khi cây lỗi).
   */
  configure(scope: QualityCriteriaScopeConfig): void {
    this.scope = scope;
    if (scope.defaultPageSize) {
      this.store.setPageSize(scope.defaultPageSize);
    }
    if (!scope.goodsTree) {
      this.fetchList();
    }
  }

  /**
   * "Làm mới" chỉ xóa ô tìm nhanh + lọc nâng cao (md), KHÔNG bỏ node cây đang chọn — node không phải điều kiện lọc mà
   * là ngữ cảnh làm việc (Thêm mới cũng dựa vào nó). Bản gốc xóa sạch điều kiện nên làm văng cả `goodsIds`.
   */
  override resetFilter(): void {
    this.criteria = { goodsIds: this.criteria.goodsIds };
    this.store.setCurrentPage(0);
    this.store.setSort(QUALITY_DEFAULT_SORT.sortField, QUALITY_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  override search(criteria: QualityCriteriaSearchCriteria): void {
    // Đổi điều kiện lọc thì panel chỉ tiêu con đang mở không còn đúng ngữ cảnh — đóng lại;
    // `onListLoaded` sẽ mở lại bộ đầu tiên của kết quả mới (prototype `runListSearch`).
    this.storeRef.setSelectedSet(null);
    super.search(criteria);
  }

  /**
   * Bảng vừa có dữ liệu: tự chọn và mở panel của bộ ĐẦU TIÊN nếu bộ đang mở không còn trong trang.
   *
   * Tài liệu nghiệp vụ: "vào màn tự chọn và mở sẵn bảng chi tiết của bộ chỉ tiêu đầu tiên"
   * (prototype `autoSelectFirstRow`). Bộ đang mở vẫn còn thì chỉ thay tham chiếu mới — sau khi
   * xóa mềm, trạng thái trên dòng đổi mà panel vẫn cầm bản chụp cũ là nút Thêm mới hiện sai.
   */
  protected override onListLoaded(rows: QualityCriteriaSet[]): void {
    const current = this.storeRef.getSelectedSet();
    const fresh = current ? rows.find((row) => row.id === current.id) : undefined;
    if (fresh) {
      if (fresh !== current) {
        this.storeRef.setSelectedSet(fresh);
      }
      return;
    }
    if (rows.length) {
      this.openItemsPanel(rows[0]);
    } else {
      this.closeItemsPanel();
    }
  }

  // ----- Panel "Danh sách chỉ tiêu" ------------------------------------------------------------

  /**
   * Mở panel chỉ tiêu con của một bộ.
   *
   * Bấm lại đúng bộ đang mở thì GIỮ NGUYÊN, không gọi API lần nữa — prototype
   * `openChiTieuConPanel` không toggle; đóng panel là việc của nút ×.
   */
  openItemsPanel(row: QualityCriteriaSet): void {
    if (this.storeRef.getSelectedSet()?.id === row.id) {
      return;
    }
    this.storeRef.setSelectedSet(row);
    this.fetchItems(row.id);
  }

  closeItemsPanel(): void {
    this.storeRef.setSelectedSet(null);
  }

  private fetchItems(criteriaSetId: number): void {
    this.storeRef.setItemsLoading(true);
    this.service.items(criteriaSetId).subscribe({
      next: (rows) => {
        this.storeRef.setItems(rows);
        this.storeRef.setItemsLoading(false);
      },
      error: () => {
        this.storeRef.setItems([]);
        this.storeRef.setItemsLoading(false);
      },
    });
  }

  /** Thêm/sửa một dòng chỉ tiêu của bộ đang mở ở panel. */
  openItemDialog(mode: QualityDialogMode, editData?: QualityCriteriaItem): void {
    const criteriaSet = this.storeRef.getSelectedSet();
    if (!criteriaSet) {
      return;
    }
    this.editItem(criteriaSet, this.panelSink, mode, editData);
  }

  /** Xóa một dòng chỉ tiêu của bộ đang mở ở panel. */
  confirmDeleteItem(row: QualityCriteriaItem): void {
    const criteriaSet = this.storeRef.getSelectedSet();
    if (!criteriaSet) {
      return;
    }
    this.removeItem(criteriaSet, this.panelSink, row);
  }

  // ----- Popup dòng chỉ tiêu — dùng chung cho panel VÀ trang form ------------------------------

  /**
   * Mở popup thêm/sửa MỘT dòng chỉ tiêu của `criteriaSet`, rồi ghi CẢ tập đã gộp vào `sink`.
   *
   * Danh mục (Loại chỉ tiêu, QCVN-TCVN) nạp SẴN ở đây rồi truyền qua `data`: dialog dựng bằng
   * injector gốc của PrimeNG nên không `inject()` được service khai ở route — inject là popup chết
   * lặng (`NullInjectorError`). Cả hai danh mục đều đã cache theo màn nên lần mở sau không gọi API.
   *
   * Không gọi API lẻ từng dòng: backend thay nguyên tập (`PUT /sets/{id}/items`) nên lưu lẻ sẽ
   * khiến dòng vừa xóa vẫn còn lại trong DB (xem `QualityCriteriaService.saveItems`).
   */
  editItem(
    criteriaSet: QualityCriteriaSet,
    sink: QualityCriteriaItemGridSink,
    mode: QualityDialogMode,
    editData?: QualityCriteriaItem,
  ): void {
    // Loại chỉ tiêu (cả 2 màn) nạp từ danh mục dùng chung INDICATOR_TYPE (value = MÃ, label = nhãn);
    // lỗi/rỗng thì rơi về hằng dự phòng của từng màn (kho 2 loại, chất lượng 5 loại).
    const sectionOptionsSource = this.optionService.domainOptions(
      QUALITY_DOMAIN_TYPE.INDICATOR_TYPE,
      this.warehouseScope ? QUALITY_WAREHOUSE_ITEM_SECTION_OPTIONS : QUALITY_ITEM_SECTION_OPTIONS,
    );
    forkJoin([
      sectionOptionsSource,
      // Danh mục QCVN-TCVN lỗi thì vẫn mở popup (ô để trống được), không chặn người dùng.
      this.optionService
        .regulationTypes()
        .pipe(catchError(() => of([] as QualityOption<number>[]))),
      // Đơn vị: danh mục dùng chung `UNIT` (md 21/10). `UOM` lưu CHỮ ("kg", "%") nên value = nhãn; danh mục lỗi/rỗng thì
      // dropdown trống nhưng đơn vị đã lưu của dòng đang sửa vẫn được giữ (xem dialog).
      this.optionService
        .domainOptions(QUALITY_DOMAIN_TYPE.UNIT, [])
        .pipe(
          map((options) => options.map((option) => ({ value: option.label, label: option.label }))),
          catchError(() => of([] as QualityOption<string>[])),
        ),
    ]).subscribe(([sectionOptions, regulationOptions, uomOptions]) => {
      this.dialogService
        .openDialog(
          CriteriaItemDialogComponent,
          {
            mode,
            warehouseScope: this.warehouseScope,
            criteriaSet,
            editData,
            // Mã đã dùng trong bộ (trừ chính dòng đang sửa) — dialog chặn trùng ngay trên form.
            usedItemCodes: sink
              .items()
              .filter((row) => row !== editData)
              .map((row) => (row.itemCode ?? '').trim().toUpperCase())
              .filter(Boolean),
            sectionOptions,
            regulationOptions,
            uomOptions,
          },
          { width: '720px' },
        )
        .subscribe((value) => {
          const result = value as QualityDialogResult<QualityCriteriaItem> | null;
          if (!result?.record) {
            return;
          }
          this.persistItems(criteriaSet.id, sink, this.mergeItem(sink.items(), result.record, editData));
        });
    });
  }

  /** Hỏi xác nhận rồi bỏ một dòng khỏi lưới của `sink` và ghi lại cả tập. */
  removeItem(criteriaSet: QualityCriteriaSet, sink: QualityCriteriaItemGridSink, row: QualityCriteriaItem): void {
    this.confirm(
      this.translate.instant('qualityCriteria.message.deleteItemTitle'),
      this.translate.instant('qualityCriteria.message.deleteItemConfirm', { name: row.name }),
      (dialogRef) => {
        const rows = sink.items().filter((item) => item !== row);
        this.persistItems(criteriaSet.id, sink, rows, () => dialogRef.close(true));
      },
    );
  }

  /** Thay dòng đang sửa tại chỗ (giữ thứ tự), hoặc nối dòng mới vào cuối. */
  private mergeItem(
    current: QualityCriteriaItem[],
    record: QualityCriteriaItem,
    editData?: QualityCriteriaItem,
  ): QualityCriteriaItem[] {
    const rows = [...current];
    if (!editData) {
      return [...rows, record];
    }
    const index = rows.findIndex((row) => (row.id ?? -1) === (editData.id ?? -2) || row === editData);
    if (index < 0) {
      return [...rows, record];
    }
    rows[index] = { ...rows[index], ...record };
    return rows;
  }

  private persistItems(
    criteriaSetId: number,
    sink: QualityCriteriaItemGridSink,
    rows: QualityCriteriaItem[],
    done?: () => void,
  ): void {
    sink.setLoading(true);
    this.service.saveItems(criteriaSetId, rows).subscribe({
      next: (saved) => {
        sink.setItems(saved);
        // Panel đang mở cùng bộ thì đồng bộ luôn, để quay lại danh sách không thấy lưới cũ.
        if (sink !== this.panelSink && this.storeRef.getSelectedSet()?.id === criteriaSetId) {
          this.storeRef.setItems(saved);
        }
        sink.setLoading(false);
        this.toastService.success(this.translate.instant('qualityCriteria.message.saveItemsSuccess'));
        done?.();
      },
      error: () => {
        sink.setLoading(false);
        done?.();
      },
    });
  }

  // ----- Bộ chỉ tiêu ---------------------------------------------------------------------------

  /**
   * Mở trang Xem chi tiết — nạp lại bản ghi từ server trước khi hiện.
   *
   * Dòng trong bảng là bản chụp lúc tải trang; mở thẳng nó thì người vừa sửa ở máy khác xong vẫn
   * thấy dữ liệu cũ. Vẫn `setViewMode` ngay để màn đổi tức thì, dữ liệu mới ghi đè khi về.
   */
  override openView(row: QualityCriteriaSet): void {
    super.openView(row);
    this.service.getById(row.id).subscribe({
      next: (fresh) => {
        if (this.store.getViewMode() === 'view') {
          this.store.setViewMode('view', fresh);
        }
      },
      // Lỗi đã có toast từ interceptor; giữ nguyên bản chụp để màn không trống trơn.
      error: () => undefined,
    });
  }

  /**
   * Trang Sửa được mở từ nút "Chỉnh sửa" của trang Xem (không phải từ danh sách) — md: Lưu/Hủy xong quay lại màn Xem.
   * Chỉ ghi ở `switchToEdit`; mở Thêm/Sửa từ danh sách thì xoá cờ.
   */
  private editOpenedFromView = false;

  override openCreate(): void {
    this.editOpenedFromView = false;
    super.openCreate();
  }

  override openUpdate(row: QualityCriteriaSet): void {
    this.editOpenedFromView = false;
    super.openUpdate(row);
  }

  override switchToEdit(): void {
    this.editOpenedFromView = true;
    super.switchToEdit();
  }

  /** Kết quả lưu từ TRANG form con — về màn Xem (nếu Sửa mở từ Xem) hoặc về danh sách, kèm nạp lại bảng. */
  handleFormSaved(result: QualityDialogResult<QualityCriteriaSet>): void {
    const messageKey =
      result.savedMode === 'edit' ? 'qualityCriteria.message.updateSuccess' : 'qualityCriteria.message.createSuccess';
    this.toastService.success(this.translate.instant(messageKey));
    const row = this.editingRow();
    if (result.savedMode === 'edit' && this.editOpenedFromView && row) {
      this.editOpenedFromView = false;
      this.fetchList();
      this.openView(row);
      return;
    }
    this.backToList(true);
  }

  /** Hủy ở trang form: Sửa mở từ Xem thì quay lại Xem (md), còn lại về danh sách. */
  cancelForm(): void {
    const row = this.editingRow();
    if (this.viewMode() === 'update' && this.editOpenedFromView && row) {
      this.editOpenedFromView = false;
      this.openView(row);
      return;
    }
    this.backToList();
  }

  /** Bấm Xóa ngay trên trang xem chi tiết. */
  handleFormDelete(): void {
    const row = this.editingRow();
    if (row) {
      this.confirmDelete(row);
    }
  }

  /** Xuất danh sách theo ĐÚNG điều kiện lọc đang áp dụng — file do backend dựng. */
  exportList(): void {
    this.store.setLoading(true);
    this.service.exportList({ ...this.criteria, criteriaGroup: this.criteriaGroup }).subscribe({
      next: (blob) => {
        this.store.setLoading(false);
        // Tên file đúng md (tiếng Việt không dấu nối bằng "-", không kèm ngày): màn kho
        // "Quan-ly-yeu-cau-ve-nha-kho.xlsx", màn chất lượng hàng "Quan-ly-yeu-cau-ve-chat-luong-hang.xlsx".
        this.saveBlob(
          blob,
          this.warehouseScope ? QUALITY_CRITERIA_WAREHOUSE_EXPORT_FILE : QUALITY_CRITERIA_GOODS_EXPORT_FILE,
        );
      },
      error: () => this.store.setLoading(false),
    });
  }

  /**
   * Mở popup "Nhập dữ liệu từ file" (prototype `openImportModal`): kéo-thả/chọn file, link Tải file
   * mẫu ngay trong popup, nút Nhập dữ liệu.
   *
   * Popup nhận 2 hàm gọi API qua `data` thay vì tự inject service: dialog dựng bằng injector gốc
   * của PrimeNG, không thấy `QualityCriteriaService` khai ở route.
   */
  openImportDialog(): void {
    // Gửi nhóm của màn: file mẫu màn kho có thêm cột Hình thức bảo quản, và bộ nhập vào phải nằm
    // lại đúng màn này (không gửi thì backend coi là bộ của HÀNG).
    const data: QualityCriteriaImportDialogData = {
      downloadTemplate: () => this.service.importTemplate(this.criteriaGroup),
      importFile: (file) => this.service.importFile(file, this.criteriaGroup),
      templateFileName: this.warehouseScope ? 'chi_tieu_kho_mau.xlsx' : 'chi_tieu_chat_luong_mau.xlsx',
    };
    this.dialogService
      .openDialog(CriteriaImportDialogComponent, data, { width: '560px' })
      .subscribe((value) => this.handleImportResult(value as QualityCriteriaImportResult | null));
  }

  /**
   * Popup đóng với kết quả nhập (đã có ít nhất một dòng vào) — báo và nạp lại bảng.
   *
   * Có dòng bị bỏ qua thì báo bằng toast CẢNH BÁO kèm vài lý do đầu tiên — báo "thành công" trong
   * khi 30 dòng rơi mất là cách chắc chắn nhất để người dùng không biết dữ liệu của họ thiếu.
   */
  private handleImportResult(result: QualityCriteriaImportResult | null): void {
    if (!result) {
      return;
    }
    // md: "Đã nhập N bản ghi." (kèm "Bỏ qua M dòng thiếu dữ liệu bắt buộc." nếu có).
    const message = this.translate.instant(
      result.skipped > 0 ? 'qualityCriteria.message.importSuccessWithSkipped' : 'qualityCriteria.message.importSuccess',
      { imported: result.imported, skipped: result.skipped },
    );
    if (result.skipped > 0) {
      this.toastService.warn(message, result.errors.slice(0, MAX_IMPORT_ERRORS_SHOWN).join('\n'));
    } else {
      this.toastService.success(message);
    }
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  private saveBlob(blob: Blob, fileName: string): void {
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = fileName;
    link.click();
    URL.revokeObjectURL(url);
  }
}
