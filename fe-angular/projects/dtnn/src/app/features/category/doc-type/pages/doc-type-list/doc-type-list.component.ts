import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  OnInit,
  TemplateRef,
  ViewChild,
  inject,
} from '@angular/core';

import { CommonModule, DatePipe } from '@angular/common';
import {
  RowActionMenuItem,
  RowActionsComponent,
} from '@components/row-actions/row-actions.component';
import {
  FormBuilder,
  ReactiveFormsModule,
    FormsModule
} from '@angular/forms';

import { TranslatePipe } from '@ngx-translate/core';

import {
  DialogService,
} from 'primeng/dynamicdialog';

import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  ColumnDefinition,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  StatusBadgeDirective,
   CmmSearchInputComponent,
  ToastService,
} from '@cdtnn-core/ui';

import { DocTypeFacade } from '../../doc-type.facade';

import {
  DocType,
} from '../../dto/doc-type.dto';

import {
  DOC_TYPE_PAGE_SIZE_OPTIONS,
} from '../../constants/doc-type.const';

import {
  DOC_TYPE_LIST_COLUMNS,
} from './doc-type-list.const';

import { ImportDocTypeDialogComponent } from
  '../../components/import-doc-type/import-doc-type-dialog.component';


@Component({
  selector: 'cdtnn-doc-type-list',

  standalone: true,

  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    DatePipe,
CmmSearchInputComponent,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
  FormsModule,
    CDTNNTableModule,
    CDTNNPaginatorModule,
  RowActionsComponent,
    StatusBadgeDirective,
  ],

  templateUrl:
    './doc-type-list.component.html',

  styleUrl:
    './doc-type-list.component.scss',

  changeDetection:
    ChangeDetectionStrategy.OnPush,

  providers: [
    DocTypeFacade,
    DialogService,
  ],
})
export class DocTypeListComponent
  implements OnInit {

  // ============================================================
  // DEPENDENCIES
  // ============================================================

  readonly facade =
    inject(DocTypeFacade);

  private readonly fb =
    inject(FormBuilder);

  private readonly destroyRef =
    inject(DestroyRef);

  private readonly dialogService =
    inject(DialogService);

  private readonly toastService =
    inject(ToastService);


  // ============================================================
  // ADVANCED FILTER
  // ============================================================

  showAdvancedFilter = false;


  // ============================================================
  // QUICK SEARCH
  // ============================================================

  quickSearchValue = '';

  private quickSearchTimer:
    ReturnType<typeof setTimeout> | null = null;


  // ============================================================
  // FILE INPUT
  // ============================================================

  @ViewChild('fileInput')
  fileInput!: ElementRef<HTMLInputElement>;


  // ============================================================
  // TABLE TEMPLATES
  // ============================================================

  /**
   * Template mã chứng từ.
   */
  @ViewChild('codeColTemplate', {
    static: true,
  })
  codeColTemplate!: TemplateRef<unknown>;


  /**
   * Template ngày cập nhật.
   */
  @ViewChild('updatedAtColTemplate', {
    static: true,
  })
  updatedAtColTemplate!: TemplateRef<unknown>;


  /**
   * Template trạng thái.
   */
  @ViewChild('statusColTemplate', {
    static: true,
  })
  statusColTemplate!: TemplateRef<unknown>;


  /**
   * Template thao tác.
   */
  @ViewChild('actionColTemplate', {
    static: true,
  })
  actionColTemplate!: TemplateRef<unknown>;


  // ============================================================
  // PAGINATION
  // ============================================================

  readonly pageSizeOptions =
    DOC_TYPE_PAGE_SIZE_OPTIONS;

readonly rowMenuItems: RowActionMenuItem[] = [
  {
    labelKey: 'common.copy',
    icon: 'pi pi-copy',
    action: 'copy',
  },
];
  // ============================================================
  // FILTER FORM
  // ============================================================

  readonly filterForm =
    this.fb.group({

      code: [''],

      name: [''],

      status: [
       -1
      ],

    });


  // ============================================================
  // TABLE COLUMNS
  // ============================================================

  columns: ColumnDefinition[][] = [];


  // ============================================================
  // CONSTRUCTOR
  // ============================================================

  constructor() {

    this.destroyRef.onDestroy(() => {

      if (this.quickSearchTimer) {

        clearTimeout(
          this.quickSearchTimer,
        );

        this.quickSearchTimer = null;

      }

      this.facade.destroy();

    });

  }


  // ============================================================
  // INIT
  // ============================================================

  ngOnInit(): void {

    this.columns =
      DOC_TYPE_LIST_COLUMNS(
        this.codeColTemplate,
        this.updatedAtColTemplate,
        this.statusColTemplate,
        this.actionColTemplate,
      );

    this.facade.init();

  }


  // ============================================================
  // ADVANCED FILTER
  // ============================================================

  toggleAdvancedFilter(): void {

    this.showAdvancedFilter =
      !this.showAdvancedFilter;

  }


  // ============================================================
  // QUICK SEARCH
  // ============================================================

  handleQuickSearchChange(value: string): void {
  this.quickSearchValue = value;

  if (this.quickSearchTimer) {
    clearTimeout(this.quickSearchTimer);
  }

  this.quickSearchTimer = setTimeout(() => {
    this.handleSearch();
    this.quickSearchTimer = null;
  }, 300);
}


  // ============================================================
  // SEARCH
  // ============================================================

  handleSearch(): void {

    const raw =
      this.filterForm.getRawValue();


    const code =
      raw.code?.trim().toUpperCase() ||
      null;


    const name =
      raw.name?.trim() ||
      null;


    const keyword =
      this.quickSearchValue.trim() ||
      null;


    this.facade.search({

      keyword,

      code,

      name,

      status:
        raw.status === -1 ? null : raw.status,

    });

  }


  // ============================================================
  // RESET
  // ============================================================

  handleReset(): void {

    this.filterForm.reset({

      code: '',

      name: '',

      status: -1,

    });


    this.quickSearchValue = '';


    if (this.quickSearchTimer) {

      clearTimeout(
        this.quickSearchTimer,
      );

      this.quickSearchTimer = null;

    }


    this.facade.resetFilter();

  }


  // ============================================================
  // PAGINATION
  // ============================================================

  handlePageChange(
    event: CDTNNPaginatorState,
  ): void {

    this.facade.changePage(event);

  }
getRowMenuItems(row: DocType): RowActionMenuItem[] {
    return row?.status === 1 ? this.rowMenuItems : [];
  }

 handleMenuAction(action: string, row: DocType): void {
  if (row?.status !== 1) {
    return;
  }

  if (action === 'copy') {
    this.handleCopy(row);
  }
}

  // ============================================================
  // VIEW
  // ============================================================

  handleView(
    row: DocType,
  ): void {

    if (!row) {
      return;
    }

    this.facade.openDetailDialog(row);

  }


  // ============================================================
  // EDIT
  // ============================================================

  handleEdit(
    row: DocType,
  ): void {

    if (!row) {
      return;
    }

    this.facade.openFormDialog(
      'edit',
      row,
    );

  }


  // ============================================================
  // DELETE
  // ============================================================

  handleDelete(
    row: DocType,
  ): void {

    if (!row) {
      return;
    }


    /**
     * Đã không hiệu lực thì không được xóa.
     */
    if (row.status === 0) {
      return;
    }


    this.facade.confirmDelete(row);

  }


  // ============================================================
  // ADD
  // ============================================================

  handleAdd(): void {

    this.facade.openFormDialog(
      'add',
    );

  }


  // ============================================================
  // IMPORT
  // ============================================================



handleImport(): void {
  const dialogRef = this.dialogService.open(
    ImportDocTypeDialogComponent,
    {
      header: '',
      width: '720px',
      modal: true,
      closable: true,
      dismissableMask: true,
      contentStyle: { padding: '0' },
    },
  );

  if (!dialogRef) {
    return;
  }

  dialogRef.onClose.subscribe((result: unknown) => {
    // Chỉ làm mới danh sách khi dialog báo import thành công.
    if (result == null || result === false) {
      return;
    }

    // Xóa cache và tải lại dữ liệu, giữ nguyên trang hiện tại.
    this.facade.refreshList();

    const importedCount =
      typeof result === 'object' &&
      'importedCount' in result &&
      typeof result.importedCount === 'number'
        ? result.importedCount
        : null;

    this.toastService.success(
      'Thành công',
      importedCount !== null
        ? `Đã nhập ${importedCount} bản ghi`
        : 'Nhập dữ liệu thành công',
    );
  });
}



  // ============================================================
  // FILE SELECTED
  // ============================================================

  /**
   * Method này được giữ lại để tương thích với HTML hiện tại:
   *
   * (change)="handleFileSelected($event)"
   *
   * Nếu HTML vẫn có input file thì method này sẽ xử lý file
   * trực tiếp.
   */
  handleFileSelected(
    event: Event,
  ): void {

    const input =
      event.target as HTMLInputElement;


    if (!input?.files?.length) {
      return;
    }


    const file =
      input.files[0];


    this.processExcelFile(file);


    /**
     * Cho phép chọn lại cùng một file.
     */
    input.value = '';

  }


  // ============================================================
  // PROCESS EXCEL FILE
  // ============================================================

  private processExcelFile(
    file: File,
  ): void {

    if (!file) {
      return;
    }


    const extension =
      file.name
        .split('.')
        .pop()
        ?.toLowerCase();


    /**
     * Chỉ cho phép file Excel.
     */
    if (
      extension !== 'xlsx' &&
      extension !== 'xls'
    ) {
      return;

    }


    /**
     * Gọi facade để import Excel.
     */
    this.facade.importExcel(file);

  }


  // ============================================================
  // EXPORT
  // ============================================================

  handleExport(): void {

    this.facade.exportExcel();

  }
handleCopy(row: DocType): void {
  if (!row) {
    return;
  }

  // Chỉ cho phép sao chép bản ghi còn hiệu lực
  if (row.status !== 1) {
    return;
  }

  const copyData: Partial<DocType> = {
    code: '',
    name: row.name,
    numberingRule: row.numberingRule,
    description: row.description,
    status: row.status,
  };

  this.facade.openFormDialog(
    'copy',
    copyData as DocType,
  );
}
}