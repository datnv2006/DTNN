import { inject } from '@angular/core';
import { type CDTNNPaginatorState, CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import type { Observable } from 'rxjs';
import { BIN_CARD_DEFAULT_SORT } from './constants/bin-card-common.const';
import type { BinCardPageResponse, BinCardPagingParams } from './dto/bin-card-common.dto';
import type { BinCardListStore } from './store/bin-card-list.store';

/**
 * Phần điều phối của màn danh sách Thẻ kho: nạp trang, đổi trang, lọc, điều hướng danh sách ↔ trang chi
 * tiết. Thẻ kho chỉ sinh qua Tổng hợp thẻ nên không có thêm mới / xóa (the-kho.md).
 *
 * Lớp con chỉ phải khai 2 thứ: `store` và `fetch(params)` gọi API nào.
 *
 * @typeParam TRow dòng danh sách, phải có `id`.
 * @typeParam TCriteria kiểu bộ lọc riêng của màn.
 */
export abstract class BinCardListFacade<
  TRow extends { id: number },
  TCriteria extends object,
> extends FacadeRegistry {
  protected readonly dialogService = inject(CommonDialogService);
  protected readonly toastService = inject(ToastService);

  protected criteria: TCriteria = {} as TCriteria;

  /** Store của màn — lớp con `inject()` rồi trả về ở đây. */
  protected abstract get store(): BinCardListStore<TRow>;

  /** Gọi API danh sách. Lớp con tự ghép thêm phần filter cố định (tab, recordType…). */
  protected abstract fetch(params: TCriteria & BinCardPagingParams): Observable<BinCardPageResponse<TRow>>;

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
  // lên cùng nút "Quay lại danh sách". Các hàm dưới là trục đóng/mở đó.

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
    this.store.setSort(BIN_CARD_DEFAULT_SORT.sortField, BIN_CARD_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    // `CDTNNPaginatorState.currentPage` 1-based, store giữ 0-based.
    this.store.setCurrentPage((event.currentPage ?? 1) - 1);
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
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
