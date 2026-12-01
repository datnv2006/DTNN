import {
  inject,
  Injectable,
  
} from '@angular/core';

import { FacadeRegistry } from '@core/base/facade-registry';

import { TranslateService } from '@ngx-translate/core';

import {
  CDTNNPaginatorState,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService
} from '@cdtnn-core/ui';

import { DynamicDialogRef } from 'primeng/dynamicdialog';

import { DocTypeService } from './services/doc-type.service';
import { DocTypeStore } from './store/doc-type.store';

import {
  DocType,
  DocTypeDialogMode,
  DocTypeSearchCriteria,
  DocTypeSearchParams,
  DocTypeRequest,
} from './dto/doc-type.dto';

import {
  DOC_TYPE_DEFAULT_SORT,
} from './constants/doc-type.const';

import {
  DocTypeFormDialogComponent,
} from './components/doc-type-form-dialog/doc-type-form-dialog.component';
import { ImportDocTypeDialogComponent } from './components/import-doc-type/import-doc-type-dialog.component';


interface DocTypeDialogResult {
  action: 'edit' | 'delete';
  data: DocType;
}


@Injectable()
export class DocTypeFacade extends FacadeRegistry {

  // ============================================================
  // DEPENDENCIES
  // ============================================================

  private readonly service =
    inject(DocTypeService);

  private readonly store =
    inject(DocTypeStore);

  private readonly dialogService =
    inject(CommonDialogService);

  private readonly translate =
    inject(TranslateService);

  private readonly toastService =
    inject(ToastService);

  // ============================================================
  // CURRENT CRITERIA
  // ============================================================

  /**
   * Không set status mặc định.
   *
   * Khi không chọn filter trạng thái:
   * => lấy cả status = 1 và status = 0.
   */
  private currentCriteria:
    DocTypeSearchCriteria = {};


  // ============================================================
  // STORE SIGNALS
  // ============================================================

  readonly list =
    this.store.getList;

  readonly totalRecords =
    this.store.getTotalRecords;

  readonly loading =
    this.store.getLoading;

  readonly currentPage =
    this.store.getCurrentPage;

  readonly pageSize =
    this.store.getPageSize;


  // ============================================================
  // STATUS OPTIONS
  // ============================================================

  readonly statusOptions = [
  {
    label: this.translate.instant('common.all'),
    value: -1,
  },
  {
    label: this.translate.instant('common.active'),
    value: 1,
  },
  {
    label: this.translate.instant('common.inactive'),
    value: 0,
  },
];


  // ============================================================
  // INIT
  // ============================================================

  /**
   * Khởi tạo facade.
   *
   * DocType không còn phụ thuộc vào DossierType,
   * nên chỉ cần load danh sách DocType.
   */
  
init(): void {
  this.store.setSort(
    DOC_TYPE_DEFAULT_SORT.sortField,
    DOC_TYPE_DEFAULT_SORT.sortDirection,
  );

  this.store.setCurrentPage(1);

  this.fetchList();
}



  // ============================================================
  // DESTROY
  // ============================================================

  destroy(): void {

    this.store.reset();

    this.currentCriteria = {};
  }


  // ============================================================
  // SEARCH
  // ============================================================

  search(
    criteria: DocTypeSearchCriteria,
  ): void {

    /**
     * Không tự động thêm status = 1.
     *
     * Không chọn status:
     * => lấy cả status 1 và status 0.
     */
    this.currentCriteria = {
      ...criteria,
    };

    // Store sử dụng page 0-based
    this.store.setCurrentPage(1);

    this.fetchList();
  }
refreshList(): void {
  this.service.clearDocTypeCache();
  this.fetchList();
}

  // ============================================================
  // RESET FILTER
  // ============================================================

  resetFilter(): void {

    this.currentCriteria = {};

    this.store.setCurrentPage(1);

    this.store.setSort(
      DOC_TYPE_DEFAULT_SORT.sortField,
      DOC_TYPE_DEFAULT_SORT.sortDirection,
    );

    this.fetchList();
  }


  // ============================================================
  // PAGINATION
  // ============================================================

  changePage(
    event: CDTNNPaginatorState,
  ): void {

    console.log(
      'DOC TYPE PAGINATION EVENT:',
      event,
    );

    this.store.setCurrentPage(
      event.currentPage,
    );

    this.store.setPageSize(
      event.recordPerPage,
    );

    this.fetchList();
  }


  // ============================================================
  // ADD / EDIT / COPY
  // ============================================================

openImportDialog(): void {
  this.dialogService
    .openDialog(
      ImportDocTypeDialogComponent,
      {},
      {
        width: '720px',
      },
    )
    .subscribe((result) => {
      if (result == null) {
        return;
      }

     const importedCount =
  typeof result === 'object' &&
  'importedCount' in result &&
  typeof result.importedCount === 'number'
    ? result.importedCount
    : null;

this.toastService.success(
  'Thành công',
  importedCount !== null
    ? `Đã nhập ${importedCount} bản ghi.`
    : 'Nhập dữ liệu thành công',
);
      this.service.clearDocTypeCache();
      this.fetchList();

    });
}

openFormDialog(
  mode: DocTypeDialogMode,
  editData?: DocType,
): void {

  this.dialogService
    .openDialog(
      DocTypeFormDialogComponent,
      {
        mode,
        editData,
        statusOptions: this.statusOptions,
      },
      {
        width: '720px',
      },
    )
  
.subscribe((result) => {
  if (!result) {
    return;
  }

  // Xóa cache sau khi thêm mới hoặc cập nhật.
  this.service.clearDocTypeCache();

  // Sau khi thêm mới hoặc sao chép, quay về trang đầu.
  if (mode === 'add' || mode === 'copy') {
    this.store.setCurrentPage(1);
  }

  // Đặt bản ghi mới nhất lên đầu danh sách.
  this.store.setSort('createdAt', 'DESC');

  // Tải lại danh sách.
  this.fetchList();

  this.toastService.success(
    mode === 'edit'
      ? 'Cập nhật thành công'
      : 'Thêm mới thành công',
  );
});

}


  // ============================================================
  // VIEW
  // ============================================================

 openDetailDialog(
  row: DocType,
): void {

  this.dialogService
    .openDialog(
      DocTypeFormDialogComponent,
      {
        mode: 'view',
        editData: row,
        statusOptions: this.statusOptions,
      },
      {
        width: '1024px',
      },
    )
    .subscribe((result) => {

      if (!result) {
        return;
      }

      const dialogResult =
        result as DocTypeDialogResult;

      if (
        dialogResult.action === 'edit'
      ) {

        this.openFormDialog(
          'edit',
          dialogResult.data,
        );

        return;
      }

      if (
        dialogResult.action === 'delete'
      ) {

        this.confirmDelete(
          dialogResult.data,
        );
      }
    });
}


  // ============================================================
  // SOFT DELETE
  // ============================================================

  /**
   * Xóa mềm:
   *
   * DB:
   *
   * status = 1
   *       ↓
   * status = 0
   *
   * Không DELETE record.
   *
   * FE:
   *
   * - Không remove row
   * - Không fetchList()
   * - Chỉ đổi status của row
   * - Nút Xóa sẽ disabled
   */
  confirmDelete(
    row: DocType,
  ): void {
const docTypeId = row?.docTypeId;

  if (docTypeId == null) {
    return;
  }
    // Đã hết hiệu lực thì không cho xóa tiếp
    if (row.status === 0) {
      return;
    }

    const description =
      this.translate.instant(
        'docType.message.deleteConfirm',
        {
          name:
            row.name ||
            row.code,
        },
      );

    this.dialogService
      .openDialog(
        DialogConfirmComponent,
        {
          title:
            this.translate.instant(
              'docType.message.deleteTitle',
            ),

          description,

          iconType:
            DIALOG_ICON_ENUM.DELETE,

          btnCancelLabel:
            'common.cancel',

          btnConfirmLabel:
            'common.delete',

          submitHandler: (
            dialogRef: DynamicDialogRef,
          ) => {

            // ==============================================
            // SOFT DELETE
            // ==============================================

            const request:
              DocTypeRequest = {

              docTypeId:
                row.docTypeId,

              code:
                row.code,

              name:
                row.name,
              numberingRule:
                row.numberingRule,

              status:
                0,
            };


            console.log(
              'SOFT DELETE DOC TYPE REQUEST:',
              request,
            );

        
this.service.delete(docTypeId).subscribe({
  next: () => {
    this.service.clearDocTypeCache();

    this.updateRowStatus(docTypeId, 0);

    dialogRef.close(true);

    this.toastService.success(
      'Thành công',
      'Xóa thành công',
    );
  },

  error: (err) => {
    console.error('Soft delete DocType failed:', err);
  },
});


          },


          closeHandler: (
            dialogRef: DynamicDialogRef,
          ) => {

            dialogRef.close(false);
          },

        },
      )
      .subscribe();
  }


  // ============================================================
  // UPDATE ROW STATUS
  // ============================================================

  /**
   * Không xóa row khỏi FE.
   *
   * Chỉ thay đổi:
   *
   * status 1 -> 0
   */
  private updateRowStatus(
    docTypeId: number,
    status: number,
  ): void {

    const currentList =
      this.store.getList();


    const updatedList =
      currentList.map(
        (item: DocType) => {

          if (
            item.docTypeId ===
            docTypeId
          ) {

            return {
              ...item,
              status,
            };
          }

          return item;
        },
      );


    console.log(
      'DOC TYPE LIST AFTER SOFT DELETE:',
      updatedList,
    );


    /**
     * Ghi lại list.
     *
     * totalRecords giữ nguyên.
     */
    this.store.setList(
      updatedList,
      this.store.getTotalRecords(),
    );
  }


  // ============================================================
  // IMPORT EXCEL
  // ============================================================

importExcel(file: File): void {
  this.service.importExcel(file).subscribe({
    next: (response: any) => {
      const data = response?.data ?? response;

      if (data?.success === false) {
        console.error(
          'Import Excel không thành công:',
          data?.message,
        );
        return;
      }

      // Xóa cache DocType sau khi import thành công.
      this.service.clearDocTypeCache();

      // Giữ nguyên trang hiện tại và kích thước trang.
      // Không gọi setCurrentPage(1).

      // Tải lại danh sách theo trang và bộ lọc hiện tại.
      this.fetchList();
    },

    error: (error: unknown) => {
      console.error('Import Excel thất bại:', error);
    },
  });
}


  // ============================================================
  // EXPORT EXCEL
  // ============================================================

  exportExcel(): void {

    const params:
      DocTypeSearchParams = {

      ...this.currentCriteria,

      /**
       * Store dùng page 0-based.
       */
      page:
        this.store.getCurrentPage(),

      pageSize:
        this.store.getPageSize(),

      sortField:
        this.store.getSortField(),

      sortDirection:
        this.store.getSortDirection(),
    };


    console.log(
      'EXPORT DOC TYPE PARAMS:',
      params,
    );


    this.service
      .exportExcel(params)
      .subscribe({

        next: (blob: Blob) => {

          const url =
            window.URL.createObjectURL(
              blob,
            );


          const link =
            document.createElement('a');

          link.href = url;

          link.download =
            'danh-sach-chung-tu.xlsx';

          link.click();


          window.URL.revokeObjectURL(
            url,
          );

        },


        error: (error: unknown) => {

          console.error(
            'Export Excel thất bại:',
            error,
          );

        },

      });
  }


  // ============================================================
  // FETCH DOC TYPE LIST
  // ============================================================

  private fetchList(): void {

    this.store.setLoading(true);


    const params:
      DocTypeSearchParams = {

      ...this.currentCriteria,

      /**
       * Store dùng page 0-based.
       *
       * Trang 1 => 0
       * Trang 2 => 1
       * Trang 3 => 2
       */
      page:
        this.store.getCurrentPage(),

      pageSize:
        this.store.getPageSize(),

      sortField:
        this.store.getSortField(),

      sortDirection:
        this.store.getSortDirection(),
    };


    console.log(
      '====================================',
    );

    console.log(
      'DOC TYPE SEARCH PARAMS:',
      params,
    );

    console.log(
      'CURRENT PAGE:',
      this.store.getCurrentPage(),
    );

    console.log(
      'PAGE SIZE:',
      this.store.getPageSize(),
    );

    console.log(
      'CURRENT CRITERIA:',
      this.currentCriteria,
    );

    console.log(
      '====================================',
    );


    this.service
      .search(params)
      .subscribe({

        next: (res) => {

          console.log(
            'DOC TYPE SEARCH RESPONSE:',
            res,
          );


          /**
           * Backend trả về danh sách DocType trực tiếp.
           *
           * Không còn map:
           * - dossierTypeId
           * - dossierTypeName
           *
           * vì DOC_TYPE không có DOSSIER_TYPE_ID.
           */
          const content:
            DocType[] =
            res.content ?? [];


          /**
           * KHÔNG filter status.
           *
           * status = 0 vẫn hiển thị.
           */
          this.store.setList(
            content,
            res.totalElements ?? 0,
          );


          this.store.setLoading(false);
        },


        error: (error) => {

          console.error(
            'Load danh sách chứng từ thất bại:',
            error,
          );


          this.store.setList(
            [],
            0,
          );


          this.store.setLoading(false);
        },

      });
  }



}
