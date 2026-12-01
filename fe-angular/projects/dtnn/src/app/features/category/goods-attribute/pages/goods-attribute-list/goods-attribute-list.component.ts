import { CommonModule } from '@angular/common';
import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  ElementRef,
  inject,
  OnInit,
  signal,
  TemplateRef,
  ViewChild,
} from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';
import { RowActionMenuItem, RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { focusFormControl } from '@utils/focus-form-field';
import { formatDate } from '@utils/format-date';
import { trimStringControls } from '@utils/trim-string-controls';
import { GOODS_ATTRIBUTE_PAGE_SIZE_OPTIONS } from '../../constants/goods-attribute.const';
import { GoodsAttribute } from '../../dto/goods-attribute.dto';
import { GoodsAttributeFacade } from '../../goods-attribute.facade';
import { GOODS_ATTRIBUTE_LIST_COLUMNS } from './goods-attribute-list.const';

@Component({
  selector: 'cdtnn-goods-attribute-list',
  standalone: true,
  imports: [
    CommonModule,
    CmmSearchInputComponent,
    ReactiveFormsModule,
    TranslatePipe,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    RowActionsComponent,
    StatusBadgeDirective,
  ],
  templateUrl: './goods-attribute-list.component.html',
  styleUrl: './goods-attribute-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoodsAttributeListComponent implements OnInit {
  readonly facade = inject(GoodsAttributeFacade);
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  constructor() {
    // Facade/store khai ở providers của ROUTE ⇒ sống qua lần rời màn. Thiếu dòng này thì quay lại màn
    // lưới giữ nguyên trang/sort/từ khoá cũ (2 màn ap-domain, goods-category đã có từ trước).
    this.destroyRef.onDestroy(() => this.facade.destroy());
    // Quy định chung #40: mở màn là con trỏ vào ô nhập đầu tiên — ô tìm nhanh.
    afterNextRender(() => focusFormControl(this.host.nativeElement, 'quickSearch'));
  }

  @ViewChild('codeColTemplate', { static: true })
  codeColTemplate!: TemplateRef<unknown>;

  @ViewChild('dataTypeColTemplate', { static: true })
  dataTypeColTemplate!: TemplateRef<unknown>;

  @ViewChild('goodsCategoryColTemplate', { static: true })
  goodsCategoryColTemplate!: TemplateRef<unknown>;

  @ViewChild('updatedAtColTemplate', { static: true })
  updatedAtColTemplate!: TemplateRef<unknown>;

  @ViewChild('updatedByColTemplate', { static: true })
  updatedByColTemplate!: TemplateRef<unknown>;

  @ViewChild('statusColTemplate', { static: true })
  statusColTemplate!: TemplateRef<unknown>;

  @ViewChild('actionColTemplate', { static: true })
  actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = GOODS_ATTRIBUTE_PAGE_SIZE_OPTIONS;
  readonly isAdvFilterOpen = signal(false);

  readonly rowMenuItems: RowActionMenuItem[] = [
    {
      labelKey: 'goodsAttribute.toolbar.copy',
      icon: 'pi pi-copy',
      action: 'copy',
    },
  ];
  readonly emptyMenuItems: RowActionMenuItem[] = [];

  // Quick search form
  readonly quickSearchForm = this.fb.group({
    quickSearch: [''],
  });

  // Advanced filter form
  readonly filterForm = this.fb.group({
    kieuDuLieu: [null as string | null],
    goodsCategoryId: [null as number | null],
  });

  columns = GOODS_ATTRIBUTE_LIST_COLUMNS(
    {
      code: this.codeColTemplate,
      dataType: this.dataTypeColTemplate,
      goodsCategory: this.goodsCategoryColTemplate,
      updatedAt: this.updatedAtColTemplate,
      updatedBy: this.updatedByColTemplate,
      status: this.statusColTemplate,
      action: this.actionColTemplate,
    },
    this.translate,
  );

  /** KHÔNG tự chèn mục "Tất cả" vào mảng: template bật `allLabel` của `cmm-select`, giá trị `null` trùng với `showClear`. */
  readonly advFilterDataTypeOptions = this.facade.dataTypeOptions;

  /**
   * Bỏ mục "Tất cả" (`value: 0`) mà API/fallback trả kèm. Mục đó CHỈ dành cho form thêm/sửa,
   * nơi "áp dụng cho mọi loại hàng hóa" là một lựa chọn nghiệp vụ thật (`value: 0` lọc ra đúng
   * thuộc tính áp dụng chung). Ở bộ lọc, "Tất cả" = bỏ lọc ⇒ dùng `allLabel` (`null`) của `cmm-select`.
   */
  readonly advFilterGoodsCategoryOptions = computed(() =>
    this.facade.goodsCategoryOptions().filter((o) => o.value !== 0),
  );

  ngOnInit(): void {
    this.columns = GOODS_ATTRIBUTE_LIST_COLUMNS(
      {
        code: this.codeColTemplate,
        dataType: this.dataTypeColTemplate,
        goodsCategory: this.goodsCategoryColTemplate,
        updatedAt: this.updatedAtColTemplate,
        updatedBy: this.updatedByColTemplate,
        status: this.statusColTemplate,
        action: this.actionColTemplate,
      },
      this.translate,
    );
    this.facade.init();
  }

  toggleAdvFilter(): void {
    this.isAdvFilterOpen.update((v) => !v);
  }

  /** Tìm nhanh — gộp luôn điều kiện lọc nâng cao; ô chữ được trim trước khi gửi. */
  handleQuickSearch(): void {
    trimStringControls(this.quickSearchForm);
    this.facade.search({
      quickSearch: this.quickSearchForm.get('quickSearch')?.value || '',
      kieuDuLieu: this.filterForm.get('kieuDuLieu')?.value || undefined,
      goodsCategoryId: this.filterForm.get('goodsCategoryId')?.value ?? undefined,
    });
  }

  /** Nút "Tìm kiếm" ở lọc nâng cao — cùng điều kiện với tìm nhanh. */
  handleSearchAdv(): void {
    this.handleQuickSearch();
  }

  /** Nút Làm mới — md: chỉ xoá lọc nâng cao, **giữ** từ khoá tìm nhanh; sort/trang về mặc định. */
  handleResetAdv(): void {
    this.clearAdvFilterForm();
    trimStringControls(this.quickSearchForm);
    this.facade.resetFilter({ quickSearch: this.quickSearchForm.get('quickSearch')?.value || '' });
  }

  /** Xoá hết ô lọc (cả tìm nhanh) — dùng sau thêm mới / nhân bản. Nạp lại danh sách là việc của facade. */
  private clearFilterForms(): void {
    this.quickSearchForm.reset({ quickSearch: '' });
    this.clearAdvFilterForm();
  }

  private clearAdvFilterForm(): void {
    this.filterForm.reset({
      kieuDuLieu: null,
      goodsCategoryId: null,
    });
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    this.facade.openFormDialog('add', undefined, () => this.clearFilterForms());
  }

  handleView(row: GoodsAttribute): void {
    this.facade.openDetailDialog(row);
  }

  handleEdit(row: GoodsAttribute): void {
    this.facade.openFormDialog('edit', row);
  }

  handleCopy(row: GoodsAttribute): void {
    this.facade.openFormDialog('copy', row, () => this.clearFilterForms());
  }

  handleMenuAction(action: string, row: GoodsAttribute): void {
    if (action === 'copy') {
      this.handleCopy(row);
    }
  }

  handleDelete(row: GoodsAttribute): void {
    this.facade.confirmDelete(row);
  }

  formatDate(dateVal?: string | null): string {
    return formatDate(dateVal, false);
  }

  isActive(row?: GoodsAttribute): boolean {
    const st = row?.status ?? row?.trangThaiHl;
    return st === 1 || st === '1' || st === 'HieuLuc';
  }

  isSystem(row?: GoodsAttribute): boolean {
    const isSys: any = row?.isSystem;
    const isSysFlag: any = row?.thuocTinhHeThong;
    return isSys === 1 || isSys === true || isSys === '1' || isSysFlag === true || isSysFlag === 1 || isSysFlag === '1';
  }

  canEdit(row?: GoodsAttribute): boolean {
    return this.isActive(row);
  }

  canDelete(row?: GoodsAttribute): boolean {
    return this.isActive(row);
  }

  handleExport(): void {
    this.facade.exportExcel();
  }

  handleImport(): void {
    this.facade.openImportDialog();
  }
}
