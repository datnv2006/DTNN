import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { AP_DOMAIN_COMMON_STATUS_TYPE } from '../ap-domain/constants/ap-domain.const';
import { ApDomainService } from '../ap-domain/services/ap-domain.service';
import { GoodsComponentFormDialogComponent } from './components/goods-component-form-dialog/goods-component-form-dialog.component';
import { GoodsComponentImportDialogComponent } from './components/goods-component-import-dialog/goods-component-import-dialog.component';
import { GoodsComponentType } from './constants/goods-component.const';
import {
  GoodsComponent,
  GoodsComponentDialogMode,
  GoodsComponentFormDialogData,
  GoodsComponentFormDialogResult,
  GoodsComponentSearchCriteria,
  GoodsComponentSelection,
} from './dto/goods-component.dto';
import { GoodsComponentService } from './services/goods-component.service';
import { GoodsComponentStore } from './store/goods-component.store';

@Injectable()
export class GoodsComponentFacade extends FacadeRegistry {
  private readonly service = inject(GoodsComponentService);
  private readonly apDomainService = inject(ApDomainService);
  private readonly store = inject(GoodsComponentStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly toastService = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly feedback = inject(CrudFeedbackService);

  /** Từ khóa tìm nhanh + điều kiện lọc nâng cao — giữ nguyên khi đổi tab / chọn nút cây. */
  private currentCriteria: GoodsComponentSearchCriteria = {};

  readonly activeType = this.store.getActiveType;
  readonly tree = this.store.getTree;
  readonly selection = this.store.getSelection;
  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly statusOptions = this.store.getStatusOptions;

  init(): void {
    this.loadStatusOptions();
    this.loadTree();
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
  }

  /** Dropdown Trạng thái nạp từ AP_DOMAIN TYPE=CATSTATUS — cùng nguồn với các màn danh mục khác. */
  private loadStatusOptions(): void {
    this.apDomainService.getByTypeActive(AP_DOMAIN_COMMON_STATUS_TYPE).subscribe({
      next: (rows) =>
        this.store.setStatusOptions(
          (rows ?? []).map((row) => ({ value: Number(row.value ?? row.code), label: row.name })),
        ),
      error: () => this.store.setStatusOptions([]),
    });
  }

  /** Đổi tab: danh sách + số đếm trên cây theo tab mới, về trang 1; nút cây, từ khóa, bộ lọc được giữ. */
  changeTab(type: GoodsComponentType): void {
    if (type === this.store.getActiveType()) {
      return;
    }
    this.store.setActiveType(type);
    this.store.setCurrentPage(0);
    this.loadTree();
    this.fetchList();
  }

  /** Bấm nút cây → lọc; `null` = bỏ chọn (bấm lại nút đang chọn). */
  selectNode(selection: GoodsComponentSelection | null): void {
    this.store.setSelection(selection);
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  search(criteria: GoodsComponentSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    if (this.store.getPageSize() !== event.recordPerPage) {
      this.store.setPageSize(event.recordPerPage);
      this.store.setCurrentPage(0);
    } else {
      this.store.setCurrentPage(Math.max(0, event.currentPage - 1));
    }
    this.fetchList();
  }

  // ============================================================
  // DIALOGS
  // ============================================================

  openFormDialog(mode: GoodsComponentDialogMode, editData?: GoodsComponent): void {
    const type = this.store.getActiveType();
    const selection = this.store.getSelection();

    if (mode === 'add' && selection?.nodeType !== 'GOODS') {
      // Chưa chọn nút, hoặc chỉ chọn Loại hàng: phụ kiện/bộ phận gắn vào hàng hóa cụ thể.
      this.feedback.showWarning('goodsComponent.validation.pickGoodsFirst');
      return;
    }

    const data: GoodsComponentFormDialogData = { mode, componentType: type, selection, editData };

    this.dialogService.openDialog(GoodsComponentFormDialogComponent, data, { width: '520px' }).subscribe((value) => {
      const result = value as GoodsComponentFormDialogResult | null;
      if (!result) {
        return;
      }
      this.feedback.showSuccess(
        `goodsComponent.message.${result.savedMode === 'edit' ? 'updateSuccess' : 'createSuccess'}.${type}`,
      );
      this.refresh();
    });
  }

  openImportDialog(): void {
    const type = this.store.getActiveType();

    this.dialogService
      .openDialog(GoodsComponentImportDialogComponent, { componentType: type }, { width: '720px' })
      .subscribe((result) => {
        if (result == null) {
          return;
        }
        const importedCount =
          typeof result === 'object' && 'importedCount' in result && typeof result.importedCount === 'number'
            ? result.importedCount
            : null;
        this.feedback.showSuccess(
          importedCount !== null ? `goodsComponent.message.importSuccess.${type}` : 'goodsComponent.message.importDone',
          { count: importedCount },
        );
        this.refresh();
      });
  }

  /** Xóa mềm (chuyển Hết hiệu lực) — hộp xác nhận dùng chung của `CrudFeedbackService`. */
  confirmDelete(row: GoodsComponent): void {
    this.feedback.confirmSoftDelete({
      delete$: () => this.service.delete(row.id),
      successKey: 'goodsComponent.message.deleteSuccess',
      onDone: () => this.refresh(),
    });
  }

  // ============================================================
  // DATA
  // ============================================================

  /** Tải lại danh sách và số đếm trên cây (sau Thêm / Sửa / Xóa / Nhập). */
  private refresh(): void {
    this.loadTree();
    this.fetchList();
  }

  private loadTree(): void {
    this.service.getTree(this.store.getActiveType()).subscribe({
      next: (nodes) => this.store.setTree(nodes ?? []),
      error: (err) => {
        this.store.setTree([]);
        this.showError(err, 'common.loadFailed');
      },
    });
  }

  private fetchList(): void {
    const selection = this.store.getSelection();

    this.store.setLoading(true);
    this.service
      .search({
        ...this.currentCriteria,
        componentType: this.store.getActiveType(),
        goodsId: selection?.nodeType === 'GOODS' ? selection.id : null,
        goodsCategoryId: selection?.nodeType === 'CATEGORY' ? selection.id : null,
        page: this.store.getCurrentPage() + 1,
        pageSize: this.store.getPageSize(),
      })
      .subscribe({
        next: (res) => {
          this.store.setList(res.content ?? [], res.totalElements ?? 0);
          this.store.setLoading(false);
        },
        error: (err) => {
          this.store.setLoading(false);
          this.showError(err, 'common.loadFailed');
        },
      });
  }

  private showError(err: unknown, fallbackKey: string): void {
    const body = (err as { error?: { error?: string; message?: string } })?.error;
    const detail = body?.error || body?.message || '';
    this.toastService.error(this.translate.instant(fallbackKey), detail, { sticky: true });
  }
}
