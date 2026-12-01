import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  type OnInit,
  signal,
  type TemplateRef,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { debounceTime, distinctUntilChanged } from 'rxjs';
import {
  CDTNNPaginatorModule,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  StatusBadgeDirective,
  type CDTNNPaginatorState,
  type ColumnDefinition,
} from '@cdtnn-core/ui';
import { RowActionsComponent, type RowActionMenuItem } from '@components/row-actions/row-actions.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import {
  REGULATION_TYPE_MAX_LENGTH,
  REGULATION_TYPE_PAGE_SIZE_OPTIONS,
  REGULATION_TYPE_STATUS,
} from '../../constants/regulation-type.const';
import type { RegulationType } from '../../dto/regulation-type.dto';
import { RegulationTypeFacade } from '../../regulation-type.facade';
import { RegulationTypeService } from '../../services/regulation-type.service';
import { REGULATION_TYPE_LIST_COLUMNS } from './regulation-type-list.const';

const ROW_MENU_ITEMS: RowActionMenuItem[] = [{ labelKey: 'common.copy', icon: 'pi pi-copy', action: 'copy' }];

@Component({
  selector: 'dtnn-regulation-type-list',
  standalone: true,
  imports: [
    CmmSearchInputComponent,
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    RowActionsComponent,
  ],
  templateUrl: './regulation-type-list.component.html',
  styleUrl: './regulation-type-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RegulationTypeListComponent implements OnInit {
  readonly facade = inject(RegulationTypeFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translateService = inject(TranslateService);
  private readonly service = inject(RegulationTypeService);

  @ViewChild('docCodeColTemplate', { static: true })
  docCodeColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true })
  statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true })
  dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('issuerCodeColTemplate', { static: true })
  issuerCodeColTemplate!: TemplateRef<unknown>;
  @ViewChild('standardTypeColTemplate', { static: true })
  standardTypeColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true })
  actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = REGULATION_TYPE_PAGE_SIZE_OPTIONS;
  readonly maxLength = REGULATION_TYPE_MAX_LENGTH;
  readonly activeStatus = REGULATION_TYPE_STATUS.ACTIVE;
  readonly rowMenuItems = ROW_MENU_ITEMS;

  // Options cho filter - sẽ được load động từ backend
  readonly standardTypeOptions = signal<{ label: string; value: string }[]>([]);
  readonly issuerCodeOptions = signal<{ label: string; value: string }[]>([]);

  get allPlaceHolder(): string {
    return this.translateService.instant('common.all');
  }

  readonly statusOptions = this.facade.statusOptions;

  readonly advancedFilterVisible = signal(false);

  readonly quickForm = this.fb.group({
    keyword: [''],
  });

  readonly filterForm = this.fb.group({
    standardType: [null as string | null],
    issuerCode: [null as string | null],
    status: [null as number | null],
  });

  private lastKeywordSearch: string = '';

  columns: ColumnDefinition[][] = [];

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  ngOnInit(): void {
    this.columns = REGULATION_TYPE_LIST_COLUMNS(
      this.docCodeColTemplate,
      this.statusColTemplate,
      this.dateColTemplate,
      this.issuerCodeColTemplate,
      this.standardTypeColTemplate,
      this.actionColTemplate,
    );
    this.facade.init();
    this.loadFilterOptions();
    this.setupRealtimeSearch();
  }

  /** Lắng nghe thay đổi từ khóa tìm nhanh để tìm kiếm realtime (debounce 300ms) */
  private setupRealtimeSearch(): void {
    this.quickForm.controls.keyword.valueChanges
      .pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe((val) => {
        if ((val ?? '').trim() !== (this.lastKeywordSearch ?? '').trim()) {
          this.handleSearch();
        }
      });
  }

  /** Load các options cho dropdown filter */
  private loadFilterOptions(): void {
    // Load loại tài liệu
    this.service
      .getStandardTypes()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (types) => {
          const options = types.map((item) => ({
            label: item.name,
            value: item.code,
          }));
          this.standardTypeOptions.set(options);
        },
        error: () => {
          this.standardTypeOptions.set([]);
        },
      });

    // Load cơ quan ban hành
    this.service
      .getByTypeActive('MINISTRY')
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => {
          const options = rows.map((item) => ({
            label: item.name, // Hiển thị: "Bộ Tài chính"
            value: item.code, // Lưu vào DB: "BTC"
          }));
          this.issuerCodeOptions.set(options);
        },
        error: () => {
          this.issuerCodeOptions.set([]);
        },
      });
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((visible) => !visible);
  }

  /**
   * Click / focus vào ô tìm nhanh: tự động đóng bộ lọc nâng cao nếu đang mở
   * (SRS mục 3.1 & Quy định chung MPI #19).
   */
  handleQuickSearchClick(): void {
    if (this.advancedFilterVisible()) {
      this.advancedFilterVisible.set(false);
    }
  }

  handleSearch(): void {
    const quickVal = this.quickForm.getRawValue();
    this.lastKeywordSearch = quickVal.keyword ?? '';
    this.facade.search({
      ...quickVal,
      ...this.filterForm.getRawValue(),
    });
  }

  /**
   * Nút "Tìm kiếm" trong khối lọc nâng cao — **giữ khối mở** sau khi tìm.
   *
   * ⚠ Cố ý LỆCH prototype: `btnAdvSearch` bên đó gọi `onSearch()` rồi `setAdvOpen(false)`
   * (`shared/list-page-common.js` §`initAdvFilterAndTabs`). Thu khối lại làm người dùng không
   * còn thấy điều kiện vừa nhập trong khi lưới đã lọc theo chúng — phải bấm mở lại mới biết
   * đang lọc gì. hanx báo là lỗi 14/09; muốn thu thì bấm "Ẩn lọc nâng cao".
   */
  handleAdvancedSearch(): void {
    this.handleSearch();
  }

  handleReset(): void {
    this.lastKeywordSearch = '';
    this.quickForm.reset({ keyword: '' });
    this.filterForm.reset({
      standardType: null,
      issuerCode: null,
      status: null,
    });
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

  handleExport(): void {
    this.facade.exportToExcel();
  }

  handleView(row: RegulationType): void {
    this.facade.openFormDialog('view', row);
  }

  handleEdit(row: RegulationType): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDelete(row: RegulationType): void {
    this.facade.confirmDelete(row);
  }

  handleMenuAction(action: string, row: RegulationType): void {
    if (action === 'copy') {
      this.facade.openFormDialog('copy', row);
    }
  }

  /** Cột ngày: chuỗi ISO của backend -> `dd/MM/yyyy HH:mm:ss` (Rule §11.2). */
  displayDate(value?: string | null): string {
    return formatDate(value, false);
  }

  /** Map issuerCode (BTC) -> issuerName (Bộ Tài chính) */
  getIssuerName(code: string, rowData?: any): string {
    if (rowData?.issuerName) {
      return rowData.issuerName;
    }
    if (!code) {
      return '';
    }
    const option = this.issuerCodeOptions().find((opt) => opt.value === code);
    return option?.label || code;
  }

  /** Map standardType (LUAT) -> standardTypeName (Luật) */
  getStandardTypeName(code: string, rowData?: any): string {
    if (!code) {
      return '';
    }
    if (code === 'OTHER' && rowData?.standardTypeOther) {
      return rowData.standardTypeOther;
    }
    const option = this.standardTypeOptions().find((opt) => opt.value === code);
    return option?.label || code;
  }
}
