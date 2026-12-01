import { CommonModule } from '@angular/common';
import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  OnInit,
  signal,
  TemplateRef,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, FormsModule, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  ColumnDefinition,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';
import { RowActionMenuItem, RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TranslatePipe } from '@ngx-translate/core';
import { focusElement } from '@utils/focus-form-field';
import { trimStringControls } from '@utils/trim-string-controls';
import { debounceTime, Subject } from 'rxjs';
import { GOODS_CATEGORY_PAGE_SIZE_OPTIONS } from '../../constants/goods-category.const';
import { GoodsCategoryDto } from '../../dto/goods-category.dto';
import { GoodsCategoryFacade } from '../../goods-category.facade';
import { GOODS_CATEGORY_LIST_COLUMNS } from './goods-category-list.const';

@Component({
  selector: 'cdtnn-goods-category-list',
  standalone: true,
  imports: [
    CommonModule,
    CmmSearchInputComponent,
    FormsModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmInputText,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CmmHeadingDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    RowActionsComponent,
    StatusBadgeDirective,
  ],
  templateUrl: './goods-category-list.component.html',
  styleUrl: './goods-category-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoodsCategoryListComponent implements OnInit {
  readonly facade = inject(GoodsCategoryFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  @ViewChild('codeColTemplate', { static: true }) codeColTemplate!: TemplateRef<unknown>;
  @ViewChild('nameColTemplate', { static: true }) nameColTemplate!: TemplateRef<unknown>;
  @ViewChild('ministryColTemplate', { static: true }) ministryColTemplate!: TemplateRef<unknown>;
  @ViewChild('purposeColTemplate', { static: true }) purposeColTemplate!: TemplateRef<unknown>;
  @ViewChild('updatedAtColTemplate', { static: true }) updatedAtColTemplate!: TemplateRef<unknown>;
  @ViewChild('updatedByColTemplate', { static: true }) updatedByColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = GOODS_CATEGORY_PAGE_SIZE_OPTIONS;

  quickSearchText = signal('');
  isAdvFilterOpen = signal(false);

  readonly filterForm = this.fb.group({
    goodsClassName: [''],
    // null = option "Tất cả" (allLabel) của cmm-select; '' không khớp option nào
    ministryCode: [null as string | null],
    // null = "Tất cả"
    purpose: [null as string | null],
    status: [null as number | null],
  });

  columns: ColumnDefinition[][] = [];
  private readonly searchSubject = new Subject<string>();

  readonly rowMenuItems: RowActionMenuItem[] = [{ labelKey: 'common.copy', icon: 'pi pi-copy', action: 'copy' }];

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
    this.searchSubject.pipe(debounceTime(300), takeUntilDestroyed()).subscribe(() => {
      this.executeSearch();
    });
    // Quy định chung #40: mở màn là con trỏ vào ô nhập đầu tiên — ô tìm nhanh (chạy bằng ngModel,
    // không có `formcontrolname` nên tra theo `inputId`).
    afterNextRender(() => focusElement(this.host.nativeElement.querySelector('#searchQuickText')));
  }

  ngOnInit(): void {
    this.columns = GOODS_CATEGORY_LIST_COLUMNS({
      code: this.codeColTemplate,
      name: this.nameColTemplate,
      ministry: this.ministryColTemplate,
      purpose: this.purposeColTemplate,
      updatedAt: this.updatedAtColTemplate,
      updatedBy: this.updatedByColTemplate,
      status: this.statusColTemplate,
      action: this.actionColTemplate,
    });
    this.facade.init();
  }

  toggleAdvFilter(): void {
    this.isAdvFilterOpen.set(!this.isAdvFilterOpen());
  }

  handleQuickSearchChange(val: string): void {
    this.quickSearchText.set(val);
    this.searchSubject.next(val);
  }


  /**
   * Bấm Tìm kiếm / Enter — trim và **ghi ngược** lên ô để người dùng thấy đúng điều kiện đang lọc.
   * Luồng gõ phím (debounce) chỉ trim giá trị gửi đi trong `executeSearch()`, KHÔNG ghi ngược:
   * đang gõ `"gạo "` mà ô tự nuốt dấu cách thì không gõ tiếp được chữ thứ hai.
   */
  handleSearch(): void {
    this.quickSearchText.set(this.quickSearchText().trim());
    trimStringControls(this.filterForm);
    this.executeSearch();
  }

  /** Nút Làm mới — md: chỉ xoá lọc nâng cao, **giữ** từ khoá tìm nhanh; sort/trang về mặc định. */
  handleReset(): void {
    this.clearAdvFilterForm();
    this.quickSearchText.set(this.quickSearchText().trim());
    this.facade.resetFilter({ keyword: this.quickSearchText() || undefined });
  }

  /** Xoá hết ô lọc (cả tìm nhanh) — dùng sau thêm mới / nhân bản. Nạp lại danh sách là việc của facade. */
  private clearFilterForms(): void {
    this.quickSearchText.set('');
    this.clearAdvFilterForm();
  }

  private clearAdvFilterForm(): void {
    this.filterForm.reset({
      goodsClassName: '',
      ministryCode: null,
      purpose: null,
      status: null,
    });
  }

  private executeSearch(): void {
    const raw = this.filterForm.getRawValue();
    const goodsClassName = raw.goodsClassName?.trim() || undefined;
    this.facade.search({
      goodsClassName,
      categoryName: goodsClassName,
      ministryCode: raw.ministryCode || undefined,
      purpose: raw.purpose || undefined,
      status: raw.status !== null ? raw.status : undefined,
      keyword: this.quickSearchText().trim() || undefined,
    });
  }

  /** Sắp xếp theo cột — DTNN_2026_PM-133 */
  handleSort(event: { field?: string; order?: number }): void {
    this.facade.changeSort(event);
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleRetry(): void {
    this.facade.fetchList();
  }

  getRowMenuItems(row: GoodsCategoryDto): RowActionMenuItem[] {
    return row.status === 1 ? this.rowMenuItems : [];
  }

  handleMenuAction(action: string, row: GoodsCategoryDto): void {
    if (action === 'copy') {
      this.handleCopy(row);
    }
  }

  handleAdd(): void {
    this.facade.openFormDialog('create', undefined, () => this.clearFilterForms());
  }

  handleView(row: GoodsCategoryDto): void {
    this.facade.openFormDialog('view', row);
  }

  handleEdit(row: GoodsCategoryDto): void {
    this.facade.openFormDialog('edit', row);
  }

  handleCopy(row: GoodsCategoryDto): void {
    this.facade.openFormDialog('copy', row, () => this.clearFilterForms());
  }

  handleDelete(row: GoodsCategoryDto): void {
    this.facade.confirmDelete(row);
  }

  handleImport(): void {
    this.facade.openImportDialog();
  }

  handleExport(): void {
    this.facade.exportExcel();
  }
}
