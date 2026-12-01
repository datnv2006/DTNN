import { Injectable, inject } from '@angular/core';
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
import type { Subscription } from 'rxjs';
import { EndpointConfigFormDialogComponent } from './components/endpoint-config-form-dialog/endpoint-config-form-dialog.component';
import { ENDPOINT_CONFIG_DEFAULT_SORT } from './constants/endpoint-config.const';
import type { EndpointConfig, EndpointConfigDialogMode, EndpointConfigSearchCriteria } from './dto/endpoint-config.dto';
import { EndpointConfigService } from './services/endpoint-config.service';
import { EndpointConfigStore } from './store/endpoint-config.store';

@Injectable()
export class EndpointConfigFacade extends FacadeRegistry {
  private readonly service = inject(EndpointConfigService);
  private readonly store = inject(EndpointConfigStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);

  private currentCriteria: EndpointConfigSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly summary = this.store.getSummary;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;

  /** Lần tải danh sách đang chạy — huỷ khi có lần mới (lọc ngay khi gõ bắn nhiều lần liên tiếp). */
  private listRequest?: Subscription;

  init(): void {
    this.fetchList();
  }

  destroy(): void {
    this.listRequest?.unsubscribe();
    this.store.reset();
  }

  search(criteria: EndpointConfigSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.store.setSort(ENDPOINT_CONFIG_DEFAULT_SORT.sortField, ENDPOINT_CONFIG_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    // `CDTNNPaginatorState.currentPage` là 1-BASED, store giữ 0-based rồi `fetchList` mới +1 khi
    // gọi API. Gán thẳng là lệch một trang: bấm "10 bản ghi" ở trang 1 sẽ đi hỏi trang 2 — danh
    // sách ngắn (2 bản ghi) thì trang 2 rỗng nên bảng trắng, F5 mới thấy lại.
    this.store.setCurrentPage((event.currentPage ?? 1) - 1);
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  openFormDialog(mode: EndpointConfigDialogMode, editData?: EndpointConfig): void {
    this.dialogService
      .openDialog(EndpointConfigFormDialogComponent, { mode, editData }, { width: '860px' })
      .subscribe((result) => {
        if (result) {
          // Popup đóng bằng bản ghi backend trả về sau khi lưu (đã chuẩn hóa mã thành chữ HOA).
          const saved = result as Partial<EndpointConfig>;
          this.toastService.success(
            this.translate.instant('endpointConfig.message.saveSuccess', { code: saved.code ?? editData?.code }),
          );
          this.fetchList();
        }
      });
  }

  /**
   * Xoá MỀM (chuyển Hết hiệu lực), không xoá cứng: `DOC_FIELD_KEY.SOURCE_REF` và
   * `DOC_TYPE_LOOKUP.ENDPOINT_CODE` trỏ vào điểm này bằng mã chứ không phải khóa ngoại. Điểm còn được
   * trỏ tới thì backend chặn và trả "Đang dùng ở: …" — hiện nguyên câu đó.
   */
  confirmDeactivate(row: EndpointConfig): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('endpointConfig.message.deactivateTitle'),
        description: this.translate.instant('endpointConfig.message.deactivateConfirm'),
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          this.service.deactivate(row.id).subscribe({
            next: () => {
              dialogRef.close(true);
              this.toastService.success(
                this.translate.instant('endpointConfig.message.deactivateSuccess', { code: row.code }),
              );
              this.fetchList();
            },
            // Lỗi (vd "Đang dùng ở: …") đã được AppInterceptor của app hiện toast — tự hiện thêm là
            // báo 2 lần. Chỉ giữ hộp xác nhận mở để người dùng đọc rồi Hủy.
            error: () => undefined,
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  private fetchList(): void {
    // Lọc ngay khi gõ bắn nhiều lần liên tiếp mà phản hồi không về đúng thứ tự: huỷ lần cũ để kết
    // quả của từ khóa CŨ không ghi đè kết quả của từ khóa MỚI. `loading` do lần mới tắt.
    this.listRequest?.unsubscribe();
    this.store.setLoading(true);
    this.listRequest = this.service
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
    this.fetchSummary();
  }

  /**
   * Đếm lại cùng lúc với danh sách: thêm, sửa loại, ngừng hoạt động đều gọi `fetchList`, nên số
   * tổng luôn khớp bảng. Lỗi thì ẩn dòng tổng chứ không chặn danh sách — đây chỉ là thông tin phụ.
   */
  private fetchSummary(): void {
    this.service.summary().subscribe({
      next: (summary) => this.store.setSummary(summary),
      error: () => this.store.setSummary(null),
    });
  }
}
