import { computed, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { STOCK_CARD_DEFAULT_PAGE_SIZE, STOCK_CARD_DEFAULT_SORT } from '../constants/stock-card-common.const';
import type { StockCardViewMode } from '../dto/stock-card-common.dto';

/**
 * State nền của MỘT màn danh sách trong phân hệ chất lượng.
 *
 * Cả 7 màn đều là "danh sách có tab + lọc + phân trang + chọn nhiều dòng + panel/chi tiết", nên
 * phần state đó gom vào lớp cơ sở; store của từng màn chỉ khai thêm những gì riêng của nó.
 * Không dùng `@Injectable()` ở đây — lớp trừu tượng không được cấp phát trực tiếp, mỗi màn tự khai
 * lớp con có decorator và đăng ký ở `providers` của route.
 *
 * @typeParam TRow kiểu một dòng danh sách; phải có `id` để phục vụ chọn nhiều dòng.
 */
export abstract class StockCardListStore<TRow extends { id: number }> extends StoreBase {
  private readonly list = signal<TRow[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(STOCK_CARD_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(STOCK_CARD_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(STOCK_CARD_DEFAULT_SORT.sortDirection);
  private readonly selectedIds = signal<number[]>([]);
  /** Tab nội dung đang mở; `null` khi màn không có tab. */
  private readonly activeTab = signal<string | null>(null);
  /** Dòng đang mở ở panel chi tiết bung inline dưới bảng. */
  private readonly selectedRow = signal<TRow | null>(null);

  /**
   * Chế độ hiển thị của màn: danh sách hay trang chi tiết.
   *
   * Prototype dùng TRANG RIÊNG cho form thêm/sửa/xem (`#viewList` ↔ `#viewForm`/`#viewDetail`,
   * có nút "Quay lại danh sách"), không phải popup — xem
   * `Business/modules/nhap-hang-du-tru-quoc-gia/QL-chat-luong/**​/index.html`. Đây là trục để
   * component đổi giữa hai vùng đó, giống cách `features/import-goods` từng làm — phân hệ đó đã xoá
   * 22/09 nên cách dựng này TỰ GIỮ, không còn nơi đối chiếu ngoài chính prototype.
   */
  private readonly viewMode = signal<StockCardViewMode>('list');
  /** Bản ghi đang mở ở trang chi tiết (`null` khi thêm mới). */
  private readonly editingRow = signal<TRow | null>(null);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());
  getSelectedIds = computed(() => this.selectedIds());
  getActiveTab = computed(() => this.activeTab());
  getSelectedRow = computed(() => this.selectedRow());
  getViewMode = computed(() => this.viewMode());
  getEditingRow = computed(() => this.editingRow());

  setList(list: TRow[], totalRecords: number): void {
    this.list.set(list);
    this.totalRecords.set(totalRecords);
  }

  setLoading(loading: boolean): void {
    this.loading.set(loading);
  }

  setCurrentPage(page: number): void {
    this.currentPage.set(page);
  }

  setPageSize(size: number): void {
    this.pageSize.set(size);
  }

  setSort(field: string, direction: string): void {
    this.sortField.set(field);
    this.sortDirection.set(direction);
  }

  setSelectedIds(ids: number[]): void {
    this.selectedIds.set(ids);
  }

  setActiveTab(tab: string | null): void {
    this.activeTab.set(tab);
  }

  setSelectedRow(row: TRow | null): void {
    this.selectedRow.set(row);
  }

  /** Đổi giữa danh sách và trang chi tiết. `row` là bản ghi đang mở (null khi thêm mới). */
  setViewMode(mode: StockCardViewMode, row: TRow | null = null): void {
    this.viewMode.set(mode);
    this.editingRow.set(row);
  }

  /**
   * Xóa state của lớp cơ sở. Lớp con ghi đè thì **phải** gọi `super.reset()`, nếu không danh sách
   * và trang hiện tại còn sót lại khi quay lại màn.
   */
  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(0);
    this.pageSize.set(STOCK_CARD_DEFAULT_PAGE_SIZE);
    this.sortField.set(STOCK_CARD_DEFAULT_SORT.sortField);
    this.sortDirection.set(STOCK_CARD_DEFAULT_SORT.sortDirection);
    this.selectedIds.set([]);
    this.activeTab.set(null);
    this.selectedRow.set(null);
    this.viewMode.set('list');
    this.editingRow.set(null);
  }
}
