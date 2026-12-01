import { Injectable, inject } from '@angular/core';
import {
  CDTNNPaginatorState,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { DOC_TYPE_DEFAULT_SORT } from '../doc-type/constants/doc-type.const';
import {
  type DocType,
  type DocTypeDialogMode,
  type DocTypePageResponse,
  type DocTypeSearchCriteria,
  type DocTypeSearchParams,
} from '../doc-type/dto/doc-type.dto';
import { DocTypeService } from '../doc-type/services/doc-type.service';
import { DocTypeStore } from '../doc-type/store/doc-type.store';

import { CopyDocTypeConfigDialogComponent } from './components/copy-doc-type-config-dialog/copy-doc-type-config-dialog.component';
import { DocTypeConfigDialogComponent } from './components/doc-type-config-dialog/doc-type-config-dialog.component';

const DOC_TYPE_CONFIG_DIALOG_WIDTH = 'min(1440px, calc(100vw - 48px))';
const DOC_TYPE_COPY_DIALOG_WIDTH = 'min(520px, calc(100vw - 48px))';

/**
 * Facade của màn "Hệ thống → Danh mục chứng từ" — bản ĐẦY ĐỦ 9 tab
 * (`DocTypeConfigDialogComponent`), khác với `DocTypeFacade` gốc ở 2 điểm:
 *
 * 1. `openFormDialog`/`openDetailDialog` gọi `GET /doc-type/{id}` lấy chi tiết ĐẦY ĐỦ (sections/
 *    fields/grids/rules/lookups/templateFields/listCols) trước khi mở popup — dòng trong bảng
 *    danh sách chỉ có `configCount` (badge đếm), không có 7 mảng cấu hình đó.
 * 2. `openCopyDialog()` mở popup chọn Chứng từ đích rồi gọi `POST /doc-type/copy-config` — chỉ SAO CHÉP
 *    phần cấu hình sang một chứng từ ĐÃ CÓ, không tạo `DOC_TYPE` mới.
 */
@Injectable()
export class DocTypeConfigFacade extends FacadeRegistry {
  private readonly service = inject(DocTypeService);
  private readonly store = inject(DocTypeStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);

  private currentCriteria: DocTypeSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;

  readonly statusOptions = [
    { label: this.translate.instant('common.all'), value: null },
    { label: this.translate.instant('common.active'), value: 1 },
    { label: this.translate.instant('common.inactive'), value: 0 },
  ];

  init(): void {
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
    this.currentCriteria = {};
  }

  search(criteria: DocTypeSearchCriteria): void {
    this.currentCriteria = { ...criteria };
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.store.setSort(DOC_TYPE_DEFAULT_SORT.sortField, DOC_TYPE_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(event.currentPage);
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  // ============================================================
  // ADD / EDIT
  // ============================================================

  openFormDialog(mode: DocTypeDialogMode, editData?: DocType): void {
    if (!editData?.docTypeId) {
      this.openConfigDialog(mode, editData);
      return;
    }

    // Dòng trong danh sách chỉ có configCount — nạp chi tiết đầy đủ trước khi mở popup.
    this.service.getById(editData.docTypeId).subscribe({
      next: (full: DocType) => this.openConfigDialog(mode, full),
      // Không mở bằng dòng danh sách: các mảng cấu hình ở đây là undefined. Nếu đổi thành [] rồi
      // lưu, backend sẽ hiểu là yêu cầu xoá toàn bộ cấu hình con của chứng từ.
      error: () => {
        // AppInterceptor chịu trách nhiệm hiển thị lỗi backend.
      },
    });
  }

  private openConfigDialog(mode: DocTypeDialogMode, editData?: DocType): void {
    this.dialogService
      .openDialog(
        DocTypeConfigDialogComponent,
        { mode, editData, statusOptions: this.statusOptions },
        { width: DOC_TYPE_CONFIG_DIALOG_WIDTH },
      )
      .subscribe((result) => {
        if (!result) {
          return;
        }
        // "Đã lưu cấu hình chứng từ {mã}" (§5) — màn này chỉ có Lưu cấu hình, không còn "cập nhật loại chứng từ".
        const code = (result as DocType).code ?? editData?.code;
        const message =
          mode === 'edit'
            ? this.translate.instant('docType.configForm.saveSuccess', { code })
            : this.translate.instant('docType.message.createSuccess');
        this.toastService.success(message);
        this.service.clearDocTypeCache();
        this.fetchList();
      });
  }

  // ============================================================
  // VIEW
  // ============================================================

  openDetailDialog(row: DocType): void {
    if (!row.docTypeId) {
      return;
    }
    this.service.getById(row.docTypeId).subscribe({
      next: (full: DocType) => this.showDetailDialog(full),
      error: () => {
        // AppInterceptor chịu trách nhiệm hiển thị lỗi backend.
      },
    });
  }

  private showDetailDialog(row: DocType): void {
    this.dialogService
      .openDialog(
        DocTypeConfigDialogComponent,
        { mode: 'view', editData: row, statusOptions: this.statusOptions },
        { width: DOC_TYPE_CONFIG_DIALOG_WIDTH },
      )
      .subscribe();
  }

  // ============================================================
  // COPY CONFIG — chép cấu hình sang chứng từ ĐÃ CÓ (cau-hinh-chung-tu.md §3.3)
  // ============================================================

  openCopyDialog(row: DocType): void {
    if (!row?.code || row.status !== 1) {
      return;
    }
    this.dialogService
      .openDialog(CopyDocTypeConfigDialogComponent, { source: row }, { width: DOC_TYPE_COPY_DIALOG_WIDTH })
      .subscribe((result) => {
        const copied = result as DocType | null | undefined;
        if (!copied) {
          return;
        }
        this.toastService.success(this.translate.instant('docType.copyConfig.success', { code: copied.code }));
        this.service.clearDocTypeCache();
        this.fetchList();
      });
  }

  // ============================================================
  // SOFT DELETE
  // ============================================================

  confirmDelete(row: DocType): void {
    const docTypeId = row?.docTypeId;
    if (!docTypeId) {
      return;
    }
    if (row.status === 0) {
      return;
    }

    const description = this.translate.instant('docType.message.deleteConfirm', { name: row.name || row.code });

    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('docType.message.deleteTitle'),
        description,
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.delete',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          this.service
            .update({
              docTypeId,
              code: row.code,
              name: row.name,
              numberingRule: row.numberingRule,
              status: 0,
            })
            .subscribe({
              next: () => {
                this.service.clearDocTypeCache();
                dialogRef.close(true);
                this.updateRowStatus(docTypeId, 0);
              },
              error: () => {
                // AppInterceptor chịu trách nhiệm hiển thị lỗi backend.
              },
            });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  private updateRowStatus(docTypeId: number, status: number): void {
    const updatedList = this.store.getList().map((item) => (item.docTypeId === docTypeId ? { ...item, status } : item));
    this.store.setList(updatedList, this.store.getTotalRecords());
  }

  // ============================================================
  // IMPORT / EXPORT EXCEL
  // ============================================================

  importExcel(file: File): void {
    this.service.importExcel(file).subscribe({
      next: () => {
        this.service.clearDocTypeCache();
        this.fetchList();
      },
      error: () => {
        // AppInterceptor chịu trách nhiệm hiển thị lỗi backend.
      },
    });
  }

  exportExcel(): void {
    const params: DocTypeSearchParams = {
      ...this.currentCriteria,
      page: this.store.getCurrentPage(),
      pageSize: this.store.getPageSize(),
      sortField: this.store.getSortField(),
      sortDirection: this.store.getSortDirection(),
    };

    this.service.exportExcel(params).subscribe({
      next: (blob: Blob) => {
        const url = window.URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = 'danh-sach-chung-tu.xlsx';
        link.click();
        window.URL.revokeObjectURL(url);
      },
      error: () => {
        // AppInterceptor chịu trách nhiệm hiển thị lỗi backend.
      },
    });
  }

  // ============================================================
  // FETCH LIST
  // ============================================================

  private fetchList(): void {
    this.store.setLoading(true);

    const params: DocTypeSearchParams = {
      ...this.currentCriteria,
      page: this.store.getCurrentPage(),
      pageSize: this.store.getPageSize(),
      sortField: this.store.getSortField(),
      sortDirection: this.store.getSortDirection(),
    };

    this.service.search(params).subscribe({
      next: (res: DocTypePageResponse) => {
        this.store.setList(res.content ?? [], res.totalElements ?? 0);
        this.store.setLoading(false);
      },
      error: () => {
        this.store.setList([], 0);
        this.store.setLoading(false);
      },
    });
  }
}
