import { inject } from '@angular/core';
import {
  type CDTNNPaginatorState,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { TranslateService } from '@ngx-translate/core';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import { type Observable, forkJoin } from 'rxjs';
import { QUALITY_DEFAULT_SORT } from './constants/quality-common.const';
import type { QualityPageResponse, QualityPagingParams } from './dto/quality-common.dto';
import type { QualityListStore } from './store/quality-list.store';

/**
 * Phần điều phối GIỐNG NHAU của mọi màn danh sách trong phân hệ chất lượng: nạp trang, đổi trang,
 * lọc, chọn nhiều dòng, xác nhận xóa (một dòng và hàng loạt).
 *
 * Lớp con chỉ phải khai 3 thứ: `store`, `fetch(params)` gọi API nào, và bộ khóa i18n cho thông báo.
 * Viết tay phần này ở 7 màn là 7 chỗ phải sửa khi đổi quy ước phân trang (bẫy 1-based/0-based ở
 * `backend/CLAUDE.md §13`) — gom vào đây thì chỉ còn một chỗ.
 *
 * @typeParam TRow dòng danh sách, phải có `id`.
 * @typeParam TCriteria kiểu bộ lọc riêng của màn.
 */
export abstract class QualityListFacade<
  TRow extends { id: number },
  TCriteria extends object,
> extends FacadeRegistry {
  protected readonly dialogService = inject(CommonDialogService);
  protected readonly translate = inject(TranslateService);
  protected readonly toastService = inject(ToastService);

  protected criteria: TCriteria = {} as TCriteria;

  /** Store của màn — lớp con `inject()` rồi trả về ở đây. */
  protected abstract get store(): QualityListStore<TRow>;

  /** Gọi API danh sách. Lớp con tự ghép thêm phần filter cố định (tab, recordType…). */
  protected abstract fetch(params: TCriteria & QualityPagingParams): Observable<QualityPageResponse<TRow>>;

  /** Xóa một bản ghi. */
  protected abstract remove(id: number): Observable<void>;

  /**
   * Tiền tố khóa i18n của màn, ví dụ `qualityPreservationBook`. Các khóa thông báo dựng theo
   * quy ước `<prefix>.message.<deleteTitle|deleteConfirm|deleteSuccess|bulkDeleteConfirm>`.
   */
  protected abstract get i18nPrefix(): string;

  /**
   * Signal cho template — khai bằng GETTER chứ không phải field.
   *
   * Field của lớp cơ sở được khởi tạo TRƯỚC field của lớp con, nên `readonly list = this.store...`
   * sẽ đọc `store` khi `inject()` của lớp con còn chưa chạy và ném lỗi ngay lúc dựng facade.
   * Getter đọc lười nên tránh hẳn bẫy thứ tự khởi tạo này.
   */
  get list() {
    return this.store.getList;
  }

  get totalRecords() {
    return this.store.getTotalRecords;
  }

  get loading() {
    return this.store.getLoading;
  }

  get currentPage() {
    return this.store.getCurrentPage;
  }

  get pageSize() {
    return this.store.getPageSize;
  }

  get selectedIds() {
    return this.store.getSelectedIds;
  }

  get selectedRow() {
    return this.store.getSelectedRow;
  }

  get activeTab() {
    return this.store.getActiveTab;
  }

  get viewMode() {
    return this.store.getViewMode;
  }

  get editingRow() {
    return this.store.getEditingRow;
  }

  init(): void {
    this.fetchList();
  }

  // ----- Điều hướng danh sách <-> trang chi tiết -------------------------------------------------
  // Prototype dùng TRANG RIÊNG chứ không popup: `#viewList` ẩn đi, `#viewForm`/`#viewDetail` hiện
  // lên cùng nút "Quay lại danh sách". 4 hàm dưới là trục đóng/mở đó.

  openCreate(): void {
    this.store.setViewMode('create', null);
  }

  openView(row: TRow): void {
    this.store.setViewMode('view', row);
  }

  openUpdate(row: TRow): void {
    this.store.setViewMode('update', row);
  }

  /** Từ trang XEM chuyển sang SỬA — giữ nguyên bản ghi đang mở, không quay về danh sách. */
  switchToEdit(): void {
    this.store.setViewMode('update', this.store.getEditingRow());
  }

  /** Quay lại danh sách; `reload` = true khi vừa lưu xong để bảng hiện dữ liệu mới. */
  backToList(reload = false): void {
    this.store.setViewMode('list', null);
    if (reload) {
      this.fetchList();
    }
  }

  destroy(): void {
    this.store.reset();
  }

  search(criteria: TCriteria): void {
    this.criteria = criteria;
    this.store.setCurrentPage(0);
    this.store.setSelectedRow(null);
    this.fetchList();
  }

  resetFilter(): void {
    this.criteria = {} as TCriteria;
    this.store.setCurrentPage(0);
    this.store.setSort(QUALITY_DEFAULT_SORT.sortField, QUALITY_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    // `CDTNNPaginatorState.currentPage` 1-based, store giữ 0-based.
    this.store.setCurrentPage((event.currentPage ?? 1) - 1);
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  setSelectedRows(rows: TRow[]): void {
    this.store.setSelectedIds((rows ?? []).map((row) => row.id));
  }

  clearSelection(): void {
    this.store.setSelectedIds([]);
  }

  /** Tên hiển thị của bản ghi trong hộp xác nhận xóa — lớp con ghi đè cho sát nghiệp vụ. */
  protected rowLabel(row: TRow): string {
    return String((row as { docNo?: string }).docNo ?? row.id);
  }

  confirmDelete(row: TRow): void {
    this.confirm(
      this.translate.instant(`${this.i18nPrefix}.message.deleteTitle`),
      this.translate.instant(`${this.i18nPrefix}.message.deleteConfirm`, { name: this.rowLabel(row) }),
      (dialogRef) => {
        this.remove(row.id).subscribe({
          next: () => {
            dialogRef.close(true);
            this.toastService.success(this.translate.instant(`${this.i18nPrefix}.message.deleteSuccess`));
            if (this.store.getSelectedRow()?.id === row.id) {
              this.store.setSelectedRow(null);
            }
            // Xóa ngay trên trang Xem/Sửa của chính bản ghi đó: trang không còn gì để hiện — trước
            // đây vẫn đứng yên ở trang chi tiết của bản ghi đã mất. Quay về danh sách và nạp lại.
            if (this.store.getViewMode() !== 'list' && this.store.getEditingRow()?.id === row.id) {
              this.backToList(true);
            } else {
              this.fetchList();
            }
          },
          error: () => dialogRef.close(false),
        });
      },
    );
  }

  /**
   * Xóa nhiều dòng đang tick.
   *
   * Backend chưa có endpoint xóa hàng loạt nên bắn song song; một request lỗi thì `forkJoin` báo
   * lỗi chung, vẫn `fetchList()` để bảng phản ánh đúng phần đã xóa được.
   */
  confirmBulkDelete(): void {
    const ids = this.store.getSelectedIds();
    if (!ids.length) {
      return;
    }
    this.confirm(
      this.translate.instant(`${this.i18nPrefix}.message.deleteTitle`),
      this.translate.instant(`${this.i18nPrefix}.message.bulkDeleteConfirm`, { count: ids.length }),
      (dialogRef) => {
        forkJoin(ids.map((id) => this.remove(id))).subscribe({
          next: () => {
            dialogRef.close(true);
            this.toastService.success(this.translate.instant(`${this.i18nPrefix}.message.deleteSuccess`));
            this.store.setSelectedIds([]);
            this.store.setSelectedRow(null);
            this.fetchList();
          },
          error: () => {
            dialogRef.close(false);
            this.store.setSelectedIds([]);
            this.fetchList();
          },
        });
      },
    );
  }

  /**
   * Popup xác nhận dùng chung.
   *
   * <p>`options` mặc định là kiểu XÓA (icon thùng rác + nhãn "Xóa") để mọi chỗ gọi xóa sẵn có giữ
   * nguyên hành vi. Thao tác KHÔNG phá hủy (Phê duyệt, Nhân bản) PHẢI truyền `options` — trước
   * 18/09 helper này hardcode kiểu xóa, nên popup "Phê duyệt" hiện icon thùng rác và nút bấm ghi
   * "Xóa" (đo trên DEV: popup phê duyệt sổ 01/2026). Lỗi dùng chung cho cả 5 facade quality.</p>
   */
  protected confirm(
    title: string,
    description: string,
    submit: (ref: DynamicDialogRef) => void,
    options?: { iconType?: DIALOG_ICON_ENUM; btnConfirmLabel?: string; btnCancelLabel?: string },
  ): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title,
        description,
        iconType: options?.iconType ?? DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: options?.btnCancelLabel ?? 'common.cancel',
        btnConfirmLabel: options?.btnConfirmLabel ?? 'common.delete',
        submitHandler: submit,
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  /**
   * Móc chạy SAU khi bảng đã có dữ liệu mới (kể cả khi lỗi — `rows` rỗng).
   *
   * Lớp con dùng để đồng bộ phần phụ thuộc vào danh sách (vd: panel chi tiết bung dưới bảng phải
   * chọn lại dòng khi dòng cũ không còn trong trang). Mặc định không làm gì.
   */
  protected onListLoaded(_rows: TRow[]): void {
    // no-op
  }

  protected fetchList(): void {
    this.store.setLoading(true);
    this.fetch({
      ...this.criteria,
      page: this.store.getCurrentPage() + 1,
      pageSize: this.store.getPageSize(),
      sortField: this.store.getSortField(),
      sortDirection: this.store.getSortDirection(),
    }).subscribe({
      next: (res) => {
        this.store.setList(res.content, res.totalElements);
        this.store.setLoading(false);
        this.onListLoaded(res.content);
      },
      error: () => {
        this.store.setList([], 0);
        this.store.setLoading(false);
        this.onListLoaded([]);
      },
    });
  }
}
