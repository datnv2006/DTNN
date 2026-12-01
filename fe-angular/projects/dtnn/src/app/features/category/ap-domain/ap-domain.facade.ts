import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { ApDomainFormDialogComponent } from './components/ap-domain-form-dialog/ap-domain-form-dialog.component';
import { AP_DOMAIN_COMMON_STATUS_TYPE, AP_DOMAIN_DEFAULT_SORT } from './constants/ap-domain.const';
import { ApDomain, ApDomainDialogMode, ApDomainDialogResult, ApDomainSearchCriteria } from './dto/ap-domain.dto';
import { ApDomainService } from './services/ap-domain.service';
import { ApDomainStore } from './store/ap-domain.store';

@Injectable()
export class ApDomainFacade extends FacadeRegistry {
  private readonly service = inject(ApDomainService);
  private readonly store = inject(ApDomainStore);
  private readonly dialogService = inject(CommonDialogService);
  /** Toast + hộp xác nhận dùng chung — câu chữ chuẩn component doc (Rule §11.7). */
  private readonly feedback = inject(CrudFeedbackService);

  private currentCriteria: ApDomainSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly statusOptions = this.store.getStatusOptions;

  init(): void {
    this.loadStatusOptions();
    this.fetchList();
  }

  /**
   * Facade khai ở `providers` của ROUTE ⇒ Angular giữ NGUYÊN instance qua các lần rời/quay lại màn
   * (injector của route không huỷ khi điều hướng). Không xoá điều kiện lọc ở đây thì quay lại màn,
   * ô tìm kiếm trống mà lưới vẫn lọc theo từ khoá cũ — nhìn như "không nạp lại" (đo 29/09).
   */
  destroy(): void {
    this.currentCriteria = {};
    this.store.reset();
  }

  loadStatusOptions(): void {
    this.service.getByTypeActive(AP_DOMAIN_COMMON_STATUS_TYPE).subscribe({
      next: (rows) =>
        this.store.setStatusOptions(rows.map((row) => ({ value: Number(row.value ?? row.code), label: row.name }))),
    });
  }

  search(criteria: ApDomainSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  /**
   * Bỏ điều kiện lọc, về trang đầu, sort mặc định. `keep` = điều kiện còn giữ lại
   * (nút Làm mới giữ từ khoá tìm nhanh); thêm mới / nhân bản thì bỏ hết.
   */
  resetFilter(keep: ApDomainSearchCriteria = {}): void {
    this.currentCriteria = keep;
    this.store.setCurrentPage(0);
    this.store.setSort(AP_DOMAIN_DEFAULT_SORT.sortField, AP_DOMAIN_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  /**
   * `CDTNNPaginatorState.currentPage` là **1-based** (trang 1 = 1), store giữ **0-based**.
   *
   * Không trừ 1 thì đổi số bản ghi/trang gửi lên `page: 2`: `handleRowsPerPageChange()` của
   * paginator emit `currentPage: 1` với nghĩa "về trang đầu", lưu thẳng rồi `fetchList()` cộng
   * thêm 1 thành 2. Bấm số trang cũng lệch y hệt.
   */
  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(Math.max(0, (event.currentPage ?? 1) - 1));
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  /**
   * Mở popup thêm / sửa / xem / nhân bản.
   *
   * Danh mục mở bằng **popup**, không phải trang riêng (Rule §11.10 — nhóm "các màn danh mục còn
   * lại"). Chế độ `view` chỉ đọc nên không cần làm mới danh sách khi đóng.
   *
   * Thêm mới / nhân bản thành công → **bỏ hết điều kiện lọc, về trang 1, sort mặc định**
   * (`createdAt DESC`) để bản ghi vừa tạo nằm ngay dòng đầu. Giữ nguyên bộ lọc cũ thì bản ghi
   * mới có thể không khớp điều kiện hoặc rơi sang trang khác — người dùng tưởng chưa lưu được.
   * `onCreated` để màn danh sách xoá nốt giá trị trên ô lọc (form nằm ở component, không ở facade).
   */
  openFormDialog(mode: ApDomainDialogMode, editData?: ApDomain, onCreated?: () => void): void {
    this.dialogService
      .openDialog(ApDomainFormDialogComponent, { mode, editData }, { width: '720px' })
      .subscribe((value) => {
        // `openDialog` trả Observable<unknown> -> thu hẹp kiểu ở đây, không ép ở chữ ký callback.
        const result = value as ApDomainDialogResult | null;
        if (!result) {
          return;
        }
        if (result.savedMode === 'edit') {
          this.feedback.showSuccess('apDomain.message.updateSuccess');
          this.fetchList();
          return;
        }
        this.feedback.showSuccess('apDomain.message.createSuccess');
        onCreated?.();
        this.resetFilter();
      });
  }

  /**
   * Xoá **mềm** (Rule §11.13) — câu chữ hộp xác nhận lấy từ `CrudFeedbackService`, không tự chế
   * riêng cho màn này (§11.7).
   */
  confirmDelete(row: ApDomain): void {
    this.feedback.confirmSoftDelete({
      delete$: () => this.service.delete(row.id),
      successKey: 'apDomain.message.deleteSuccess',
      onDone: () => this.fetchList(),
    });
  }

  private fetchList(): void {
    this.store.setLoading(true);
    this.service
      .search({
        ...this.currentCriteria,
        page: this.store.getCurrentPage() + 1,
        pageSize: this.store.getPageSize(),
        sortField: this.store.getSortField(),
        sortDirection: this.store.getSortDirection(),
      })
      .subscribe({
        next: (res) => {
          this.store.setList(res.content, res.totalElements);
          this.store.setLoading(false);
        },
        error: () => this.store.setLoading(false),
      });
  }
}
