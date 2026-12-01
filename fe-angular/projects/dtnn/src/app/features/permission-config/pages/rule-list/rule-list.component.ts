import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal, TemplateRef, ViewChild, computed } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { TranslateService, TranslateModule } from '@ngx-translate/core';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  CmmToggleswitchComponent,
  ColumnDefinition,
  StatusType,
} from '@cdtnn-core/ui';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TooltipModule } from 'primeng/tooltip';
import { PERMISSION_CONFIG_PAGE_SIZE_OPTIONS, PERMISSION_STATUS, PERMISSION_STATUS_META } from '../../constants/permission-config.const';
import type { PermissionRule, PermissionStatus } from '../../dto/permission-rule.dto';
import { PermissionRuleFacade } from '../../permission-rule.facade';
import { PERMISSION_RULE_LIST_COLUMNS } from './rule-list.const';

/**
 * Màn danh sách Rule
 */
@Component({
  selector: 'dtnn-permission-rule-list',
  standalone: true,
  imports: [
    CommonModule,
    CmmSearchInputComponent,
    ReactiveFormsModule,
    TranslateModule,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    CmmButtonComponent,
    CmmSelectComponent,
    CmmTextDirective,
    CmmToggleswitchComponent,
    RowActionsComponent,
    TooltipModule,
  ],
  templateUrl: './rule-list.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PermissionRuleListComponent implements OnInit {
  readonly facade = inject(PermissionRuleFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = PERMISSION_CONFIG_PAGE_SIZE_OPTIONS;
  readonly statusActive = PERMISSION_STATUS.ACTIVE;
  columns: ColumnDefinition[][] = [];

  private readonly langTick = signal(0);

  readonly statusOptionsTranslated = computed(() => {
    this.langTick();
    return this.facade.statusOptions().map((opt) => ({
      ...opt,
      label: this.translate.instant(opt.label),
    }));
  });

  readonly filterForm = this.fb.group({
    keyword: [''],
    entityName: [null as string | null],
    status: [null as PermissionStatus | null],
  });

  constructor() {
    this.translate.onLangChange
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.langTick.update((n) => n + 1));
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  ngOnInit(): void {
    this.columns = PERMISSION_RULE_LIST_COLUMNS(this.statusColTemplate, this.actionColTemplate);
    this.facade.init();
  }

  handleSearch(): void {
    this.facade.search(this.filterForm.getRawValue());
  }

  handleReset(): void {
    this.filterForm.reset({ keyword: '', entityName: null, status: null });
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    this.facade.openFormDialog('ADD');
  }

  handleEdit(row: PermissionRule): void {
    this.facade.openFormDialog('EDIT', row);
  }

  handleDelete(row: PermissionRule): void {
    this.facade.confirmDelete(row);
  }

  handleToggleStatus(row: PermissionRule): void {
    this.facade.toggleStatus(row);
  }

  getStatusMeta(status: PermissionStatus): { label: string; status: StatusType } {
    return PERMISSION_STATUS_META[status];
  }
}
