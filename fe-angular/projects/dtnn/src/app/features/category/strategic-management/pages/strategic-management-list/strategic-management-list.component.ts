import { Component, DestroyRef, inject, OnInit, signal, TemplateRef, ViewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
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
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { RowActionMenuItem, RowActionsComponent } from '../../../../../components/row-actions/row-actions.component';
import { STRATEGIC_LIST_COLUMNS } from './strategic-management-list.const';
import { StrategicFacade } from '../../strategic.facade';
import { STRATEGIC_MAX_LENGTH, STRATEGIC_PAGE_SIZE_OPTIONS, STRATEGIC_STATUS } from '../../constants/strategic.const';
import { Strategic } from '../../dto/strategic.dto';
import { formatDate } from '../../../../../utils/format-date';

const ROW_MENU_ITEMS: RowActionMenuItem[] = [{ labelKey: 'common.copy', icon: 'pi pi-copy', action: 'copy' }];
@Component({
  selector: 'cdtnn-strategic-management-list',
  standalone: true,
    imports: [
      CommonModule,
      ReactiveFormsModule,
      TranslatePipe,
      CmmHeadingDirective,
      CmmSearchInputComponent,
      CmmInputText,
      CmmSelectComponent,
      CmmButtonComponent,
      CmmTextDirective,
      CDTNNTableModule,
      CDTNNPaginatorModule,
      StatusBadgeDirective,
      RowActionsComponent,
    ],
  templateUrl: './strategic-management-list.component.html',
  styleUrl: './strategic-management-list.component.scss',
})
export class StrategicManagementListComponent implements OnInit {
  readonly facade = inject(StrategicFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('codeColTemplate', { static: true }) codeColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('updatedAtColTemplate', { static: true }) updatedAtColTemplate!: TemplateRef<unknown>;
  @ViewChild('reserveTargetColTemplate', { static: true }) reserveTargetColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;
    readonly pageSizeOptions = STRATEGIC_PAGE_SIZE_OPTIONS;
    readonly maxLength = STRATEGIC_MAX_LENGTH;
    readonly activeStatus = STRATEGIC_STATUS.ACTIVE;
    readonly rowMenuItems = ROW_MENU_ITEMS;
  /** Rule §11.10: mở màn ở chế độ **tìm nhanh**; bấm "Lọc nâng cao" mới hiện khối điều kiện. */
  readonly advancedFilterVisible = signal(false);
  readonly quickForm = this.fb.group({
    keyword: [''],
  });
  readonly filterForm = this.fb.group({
    code: [''],
    name: [''],
    status: [null as number | null],
  });

  columns: ColumnDefinition[][] = [];

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  ngOnInit(): void {
      this.columns = STRATEGIC_LIST_COLUMNS(
        this.codeColTemplate,
        this.statusColTemplate,
        this.dateColTemplate,
        this.updatedAtColTemplate,
        this.reserveTargetColTemplate,
        this.actionColTemplate,
      );
      this.facade.init();
    }

    toggleAdvancedFilter(): void {
        this.advancedFilterVisible.update((visible) => !visible);
      }
    
      /** Tìm nhanh (Enter hoặc nút kính lúp) — gộp luôn điều kiện lọc nâng cao nếu người dùng đã nhập. */
      handleSearch(): void {
        this.facade.search({ ...this.quickForm.getRawValue(), ...this.filterForm.getRawValue() });
      }

      /** `cmm-search-input` đã xoá ô qua FormControl rồi mới phát `onClear` — ở đây chỉ tìm lại. */
      handleClearQuickSearch(): void {
        this.handleSearch();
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
    
      /**
       * Nút refresh — xoá **hết** điều kiện, kể cả từ khoá tìm nhanh, và trả sort/trang về mặc định
       * (prototype `btnAdvRefresh` → `clearFilters()` xoá cả `searchQuickText`).
       */
      handleReset(): void {
        this.quickForm.reset({ keyword: '' });
        this.filterForm.reset({ code: '', name: '', status: null });
        this.facade.resetFilter();
      }
    
      handlePageChange(event: CDTNNPaginatorState): void {
        this.facade.changePage(event);
      }
    
      handleAdd(): void {
        this.facade.openFormDialog('add');
      }
    
      handleView(row: Strategic): void {
        this.facade.openFormDialog('view', row);
      }
    
      handleEdit(row: Strategic): void {
        this.facade.openFormDialog('edit', row);
      }
    
      handleDelete(row: Strategic): void {
        this.facade.confirmDelete(row);
      }
    
      handleMenuAction(action: string, row: Strategic): void {
        if (action === 'copy') {
          this.facade.openFormDialog('copy', row);
        }
      }
    
      /** Cột ngày: chuỗi ISO của backend -> `dd/MM/yyyy` (Rule §11.2). */
      displayDate(value?: string | null): string {
        return formatDate(value, false);
      }

      displayDateTime(value?: string | null): string {
        return formatDate(value, true);
      }

      displayReserveTarget(value?: number | null): string {
        return value == null ? '' : value.toLocaleString('vi-VN');
      }

       handleExport(): void {
    this.facade.exportExcel();
  }

  handleImport(): void {
    this.facade.openImportDialog();
  }
 
}