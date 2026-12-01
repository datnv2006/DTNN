import { Injectable, inject } from '@angular/core';
import {
  type CDTNNPaginatorState,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import { FacadeRegistry } from '@core/base/facade-registry';
import { TranslateService } from '@ngx-translate/core';
import { MenuItemFormDialogComponent } from './components/menu-item-form-dialog/menu-item-form-dialog.component';
import {
  MENU_ITEM_ACTIVE,
  MENU_ITEM_DEFAULT_SORT,
  MENU_ITEM_INACTIVE,
} from './constants/menu-item.const';
import type {
  MenuItem,
  MenuItemDialogMode,
  MenuItemSearchCriteria,
  MenuItemSearchParams,
} from './dto/menu-item.dto';
import { MenuItemService } from './services/menu-item.service';
import { MenuModuleOptionService } from './services/menu-module-option.service';
import { MenuItemStore } from './store/menu-item.store';

@Injectable()
export class MenuItemFacade extends FacadeRegistry {
  private readonly service = inject(MenuItemService);
  private readonly store = inject(MenuItemStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);
  private readonly moduleOptionService = inject(MenuModuleOptionService);

  private currentCriteria: MenuItemSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly rootGroups = this.store.getRootGroups;
  readonly summary = this.store.getSummary;

  /** Phân hệ từ AP_DOMAIN TYPE=MODULE_CODE (signal — nạp trong `init()`). */
  readonly moduleOptions = this.moduleOptionService.moduleOptions;

  readonly statusOptions = [
    { label: this.translate.instant('menuItem.status.active'), value: MENU_ITEM_ACTIVE },
    { label: this.translate.instant('menuItem.status.inactive'), value: MENU_ITEM_INACTIVE },
  ];

  init(): void {
    this.moduleOptionService.load();
    this.fetchRoots();
    this.fetchSummary();
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
  }

  search(criteria: MenuItemSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.store.setSort(MENU_ITEM_DEFAULT_SORT.sortField, MENU_ITEM_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    // `CDTNNPaginatorState.currentPage` là 1-BASED, store giữ 0-based để cdtnn-table tính đúng STT
    // và `fetchList` +1 khi gửi lên BE. Đồng bộ với quy chuẩn commit baef2cae.
    this.store.setCurrentPage((event.currentPage ?? 1) - 1);
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  fetchRoots(): void {
    this.service.getRootGroups().subscribe({
      next: (roots) => this.store.setRootGroups(roots || []),
      error: () => this.store.setRootGroups([]),
    });
  }

  fetchSummary(): void {
    this.service.getSummary().subscribe({
      next: (sum) => this.store.setSummary(sum),
      error: () => this.store.setSummary(null),
    });
  }

  fetchList(): void {
    this.store.setLoading(true);
    const params: MenuItemSearchParams = {
      ...this.currentCriteria,
      page: this.store.getCurrentPage() + 1,
      pageSize: this.store.getPageSize(),
      sortField: this.store.getSortField(),
      sortDirection: this.store.getSortDirection(),
    };

    this.service.search(params).subscribe({
      next: (res) => {
        const sortedList = this.sortTree(res.content || []);
        this.store.setList(sortedList, res.totalElements || 0);
        this.store.setLoading(false);
      },
      error: () => {
        this.store.setList([], 0);
        this.store.setLoading(false);
      },
    });
  }

  /**
   * Sắp xếp danh sách hiển thị cây nhiều cấp: Nhóm gốc đứng trước, các mục con nằm ngay sau nhóm cha của nó,
   * gắn thuộc tính `level` (0, 1, 2...) để thụt lề chuẩn trên bảng.
   */
  private sortTree(items: MenuItem[]): MenuItem[] {
    const childrenMap = new Map<string, MenuItem[]>();
    const roots: MenuItem[] = [];
    const itemCodes = new Set(items.map((i) => i.code));

    items.forEach((item) => {
      if (item.parentCode && itemCodes.has(item.parentCode)) {
        const list = childrenMap.get(item.parentCode) || [];
        list.push(item);
        childrenMap.set(item.parentCode, list);
      } else {
        roots.push(item);
      }
    });

    const sortByOrderAndCode = (a: MenuItem, b: MenuItem) => {
      const orderDiff = (a.sortOrder || 0) - (b.sortOrder || 0);
      if (orderDiff !== 0) {
        return orderDiff;
      }
      return (a.code || '').localeCompare(b.code || '');
    };

    roots.sort(sortByOrderAndCode);

    const result: MenuItem[] = [];
    const visited = new Set<string>();

    const traverse = (node: MenuItem, level: number) => {
      if (visited.has(node.code)) {
        return;
      }
      visited.add(node.code);
      node.level = level;
      result.push(node);

      const kids = childrenMap.get(node.code) || [];
      kids.sort(sortByOrderAndCode);
      kids.forEach((k) => {
        traverse(k, level + 1);
      });
    };

    roots.forEach((root) => {
      traverse(root, 0);
    });

    // Thêm các mục con chưa được duyệt (nếu có vòng lặp dữ liệu cũ)
    items.forEach((item) => {
      if (!visited.has(item.code)) {
        item.level = 0;
        result.push(item);
      }
    });

    return result;
  }

  openFormDialog(mode: MenuItemDialogMode, editData?: MenuItem): void {
    this.dialogService
      .openDialog(
        MenuItemFormDialogComponent,
        {
          mode,
          editData,
          rootGroups: this.store.getRootGroups(),
          allItems: this.store.getList(),
        },
        { width: '920px', dismissableMask: false }
      )
      .subscribe((result) => {
        if (result) {
          const saved = result as Partial<MenuItem>;
          const code = saved?.code ?? editData?.code ?? '';
          this.toastService.success(
            this.translate.instant('menuItem.message.saveSuccess', { code })
          );
          this.fetchRoots();
          this.fetchSummary();
          this.fetchList();
        }
      });
  }

  confirmDelete(row: MenuItem): void {
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('menuItem.message.deleteTitle'),
        description: this.translate.instant('menuItem.message.deleteConfirm', {
          code: row.code,
          label: row.label,
        }),
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.delete',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          this.service.delete(row.id).subscribe({
            next: () => {
              dialogRef.close(true);
              this.toastService.success(
                this.translate.instant('menuItem.message.deleteSuccess', { code: row.code })
              );
              this.fetchRoots();
              this.fetchSummary();
              this.fetchList();
            },
            // AppInterceptor đã hiện toast lỗi từ backend — không hiện thêm để tránh 2 toast.
            error: () => {
              /* Handled by AppInterceptor */
            },
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }
}
