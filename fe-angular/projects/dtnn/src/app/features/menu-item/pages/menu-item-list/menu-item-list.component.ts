import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  effect,
  inject,
  type OnInit,
  signal,
  type TemplateRef,
  untracked,
  ViewChild,
} from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  type CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  type ColumnDefinition,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import {
  MENU_ITEM_ACTIVE,
  MENU_ITEM_PAGE_SIZE_OPTIONS,
} from '../../constants/menu-item.const';
import { MenuModuleOptionService } from '../../services/menu-module-option.service';
import { ProcessOptionService } from '@core/services/process-option.service';
import type { MenuItem, MenuItemProcess } from '../../dto/menu-item.dto';
import { MenuItemFacade } from '../../menu-item.facade';
import { MENU_ITEM_LIST_COLUMNS } from './menu-item-list.const';

@Component({
  selector: 'cdtnn-menu-item-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    RowActionsComponent,
  ],
  templateUrl: './menu-item-list.component.html',
  styleUrl: './menu-item-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [MenuItemFacade],
})
export class MenuItemListComponent implements OnInit {
  readonly facade = inject(MenuItemFacade);
  private readonly moduleOptionService = inject(MenuModuleOptionService);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);
  private readonly processOptionService = inject(ProcessOptionService);
  /** Nhãn nhóm hàng theo mã menu `{ MENU_CODE: { mã nhóm: tên } }` (AP_DOMAIN `{MENU_CODE}_CATEGORY_CODE`) cho cột đếm quy trình. */
  private readonly goodsLabels = signal<Record<string, Record<string, string>>>({});
  private readonly goodsLabelRequested = new Set<string>();

  @ViewChild('codeColTemplate', { static: true }) codeColTemplate!: TemplateRef<unknown>;
  @ViewChild('labelColTemplate', { static: true }) labelColTemplate!: TemplateRef<unknown>;
  @ViewChild('parentColTemplate', { static: true }) parentColTemplate!: TemplateRef<unknown>;
  @ViewChild('moduleColTemplate', { static: true }) moduleColTemplate!: TemplateRef<unknown>;
  @ViewChild('targetColTemplate', { static: true }) targetColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = MENU_ITEM_PAGE_SIZE_OPTIONS;
  readonly activeValue = MENU_ITEM_ACTIVE;

  readonly filterForm = this.fb.group({
    keyword: [''],
    moduleCode: [null as string | null],
    parentCode: [null as string | null],
    status: [null as number | null],
  });

  columns: ColumnDefinition[][] = [];

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
    // Nhóm hàng khai theo mã menu ⇒ nạp nhãn cho từng menu có quy trình đang hiện trên danh sách (mỗi mã một lần).
    effect(() => {
      for (const row of this.facade.list()) {
        if (row.procs?.length && !this.goodsLabelRequested.has(row.code)) {
          this.goodsLabelRequested.add(row.code);
          untracked(() => this.loadGoodsLabels(row.code));
        }
      }
    });
  }

  ngOnInit(): void {
    this.columns = MENU_ITEM_LIST_COLUMNS(
      this.codeColTemplate,
      this.labelColTemplate,
      this.parentColTemplate,
      this.moduleColTemplate,
      this.targetColTemplate,
      this.statusColTemplate,
      this.actionColTemplate,
    );
    this.facade.init();
  }

  get parentFilterOptions() {
    const roots = this.facade.rootGroups();
    return [
      { label: this.translate.instant('common.all'), value: null },
      { label: this.translate.instant('menuItem.filter.rootOnly'), value: 'ROOT' },
      ...roots.map((r) => ({
        label: `${r.code} — ${r.label}`,
        value: r.code,
      })),
    ];
  }

  private loadGoodsLabels(menuCode: string): void {
    this.processOptionService.goodsGroups(menuCode).subscribe((groups) => {
      const labels = Object.fromEntries(groups.map((g) => [g.value, g.label]));
      this.goodsLabels.update((all) => ({ ...all, [menuCode]: labels }));
    });
  }

  moduleLabel(code: string): string {
    return this.moduleOptionService.labelOf(code);
  }

  processBreakdown(menuCode: string, procs?: MenuItemProcess[]): string {
    if (!procs || procs.length === 0) {
      return '';
    }
    const map: Record<string, number> = {};
    for (const p of procs) {
      const g = p.categoryCode || 'Khác';
      map[g] = (map[g] || 0) + 1;
    }
    const labels = this.goodsLabels()[menuCode] ?? {};
    return Object.entries(map)
      .map(([k, count]) => `${labels[k] ?? k}: ${count}`)
      .join(' · ');
  }

  formatIconClass(icon?: string | null): string {
    if (!icon) {
      return '';
    }
    const trimmed = icon.trim();
    if (trimmed.startsWith('pi ')) {
      return `${trimmed} menu-item-list__tree-icon`;
    }
    if (trimmed.startsWith('pi-')) {
      return `pi ${trimmed} menu-item-list__tree-icon`;
    }
    return `pi pi-${trimmed} menu-item-list__tree-icon`;
  }

  handleSearch(): void {
    const raw = this.filterForm.getRawValue();
    this.facade.search({
      keyword: raw.keyword?.trim() || null,
      moduleCode: raw.moduleCode || null,
      parentCode: raw.parentCode || null,
      status: raw.status !== null && raw.status !== undefined ? Number(raw.status) : null,
    });
  }

  handleReset(): void {
    this.filterForm.reset({
      keyword: '',
      moduleCode: null,
      parentCode: null,
      status: null,
    });
    this.facade.resetFilter();
  }

  handleAdd(): void {
    this.facade.openFormDialog('add');
  }

  handleView(row: MenuItem): void {
    this.facade.openFormDialog('view', row);
  }

  handleEdit(row: MenuItem): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDelete(row: MenuItem): void {
    this.facade.confirmDelete(row);
  }

  onPageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }
}
