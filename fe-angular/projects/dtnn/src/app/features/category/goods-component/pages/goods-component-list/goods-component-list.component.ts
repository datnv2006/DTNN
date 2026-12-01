import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  type OnInit,
  computed,
  signal,
  type TemplateRef,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTabComponent,
  CmmTabListComponent,
  CmmTabsComponent,
  CmmTextDirective,
  StatusBadgeDirective,
  type CDTNNPaginatorState,
  type ColumnDefinition,
} from '@cdtnn-core/ui';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { debounceTime, distinctUntilChanged } from 'rxjs';
import { GoodsComponentTreeComponent } from '../../components/goods-component-tree/goods-component-tree.component';
import {
  GOODS_COMPONENT_MAX_LENGTH,
  GOODS_COMPONENT_PAGE_SIZE_OPTIONS,
  GOODS_COMPONENT_STATUS,
  GOODS_COMPONENT_STATUS_ALL,
  GOODS_COMPONENT_TYPES,
  type GoodsComponentType,
} from '../../constants/goods-component.const';
import type { GoodsComponent, GoodsComponentSelection } from '../../dto/goods-component.dto';
import { GoodsComponentFacade } from '../../goods-component.facade';
import { GOODS_COMPONENT_LIST_COLUMNS } from './goods-component-list.const';

@Component({
  selector: 'dtnn-goods-component-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmTextDirective,
    CmmButtonComponent,
    CmmSearchInputComponent,
    CmmSelectComponent,
    CmmDatepickerComponent,
    CmmTabsComponent,
    CmmTabListComponent,
    CmmTabComponent,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    RowActionsComponent,
    GoodsComponentTreeComponent,
  ],
  templateUrl: './goods-component-list.component.html',
  styleUrl: './goods-component-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GoodsComponentListComponent implements OnInit {
  readonly facade = inject(GoodsComponentFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);

  @ViewChild('codeColTemplate', { static: true }) codeColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly types = GOODS_COMPONENT_TYPES;
  readonly pageSizeOptions = GOODS_COMPONENT_PAGE_SIZE_OPTIONS;
  private readonly translate = inject(TranslateService);
  private readonly allLabel = toSignal(this.translate.stream('common.all'), { initialValue: '' });

  /** Dropdown Trạng thái: "Tất cả" (không lọc) + các giá trị từ AP_DOMAIN CATSTATUS. */
  readonly statusOptions = computed(() => [
    { label: this.allLabel(), value: GOODS_COMPONENT_STATUS_ALL },
    ...this.facade.statusOptions(),
  ]);
  readonly maxLength = GOODS_COMPONENT_MAX_LENGTH;
  readonly activeStatus = GOODS_COMPONENT_STATUS.ACTIVE;

  readonly advancedFilterVisible = signal(false);

  readonly quickForm = this.fb.group({ keyword: [''] });

  readonly filterForm = this.fb.group({
    updatedFrom: [null as Date | null],
    updatedTo: [null as Date | null],
    status: [GOODS_COMPONENT_STATUS_ALL as number],
  });

  columns: ColumnDefinition[][] = [];

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  ngOnInit(): void {
    this.columns = GOODS_COMPONENT_LIST_COLUMNS(
      this.codeColTemplate,
      this.statusColTemplate,
      this.dateColTemplate,
      this.actionColTemplate,
    );
    this.facade.init();

    // Gõ tới đâu lọc tới đó.
    this.quickForm.controls.keyword.valueChanges
      .pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.handleSearch());
  }

  handleTabChange(value: unknown): void {
    this.facade.changeTab(value as GoodsComponentType);
  }

  handleNodePick(selection: GoodsComponentSelection | null): void {
    this.facade.selectNode(selection);
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((visible) => !visible);
  }

  /** Tìm nhanh và lọc nâng cao kết hợp AND với nhau và với nút đang chọn trên cây. */
  handleSearch(): void {
    const filter = this.filterForm.getRawValue();
    this.facade.search({
      keyword: this.quickForm.controls.keyword.value,
      ...filter,
      // "Tất cả" = không lọc theo trạng thái.
      status: filter.status === GOODS_COMPONENT_STATUS_ALL ? null : filter.status,
    });
  }

  /** Xóa toàn bộ điều kiện lọc nâng cao VÀ ô tìm nhanh, rồi lọc lại. */
  handleReset(): void {
    this.quickForm.reset({ keyword: '' }, { emitEvent: false });
    this.filterForm.reset({ updatedFrom: null, updatedTo: null, status: GOODS_COMPONENT_STATUS_ALL });
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    this.facade.openFormDialog('add');
  }

  handleImport(): void {
    this.facade.openImportDialog();
  }

  handleView(row: GoodsComponent): void {
    this.facade.openFormDialog('view', row);
  }

  handleEdit(row: GoodsComponent): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDelete(row: GoodsComponent): void {
    this.facade.confirmDelete(row);
  }

  /** `dd/MM/yyyy HH:mm:ss` */
  displayDate(value?: string | null): string {
    return formatDate(value, true);
  }
}
