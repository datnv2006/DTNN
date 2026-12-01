import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal, TemplateRef, ViewChild, computed } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmProgressSpinnerComponent,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  CmmToggleswitchComponent,
  ColumnDefinition,
  StatusBadgeDirective,
  StatusType,
} from '@cdtnn-core/ui';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TooltipModule } from 'primeng/tooltip';
import { debounceTime, distinctUntilChanged } from 'rxjs/operators';
import { AuditConfigFacade } from '../../audit-config.facade';
import { AUDIT_CONFIG_ENABLED_OPTIONS, AUDIT_CONFIG_FLAG, AUDIT_CONFIG_FLAG_META, AUDIT_CONFIG_PAGE_SIZE_OPTIONS } from '../../constants/audit-config.const';
import type { AuditConfig, AuditFlag } from '../../dto/audit-config.dto';
import { AUDIT_CONFIG_LIST_COLUMNS } from './audit-config-list.const';

/**
 * Màn cấu hình bật/tắt audit theo bảng.
 * @param facade Facade.
 * @param fb Form builder.
 * @param destroyRef Destroy ref.
 */
@Component({
  selector: 'dtnn-audit-config-list',
  standalone: true,
  imports: [
    CommonModule,
    CmmSearchInputComponent,
    ReactiveFormsModule,
    TranslateModule,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    CmmButtonComponent,
    CmmProgressSpinnerComponent,
    CmmSelectComponent,
    CmmTextDirective,
    CmmToggleswitchComponent,
    StatusBadgeDirective,
    RowActionsComponent,
    TooltipModule,
  ],
  templateUrl: './audit-config-list.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AuditConfigListComponent implements OnInit {
  readonly facade = inject(AuditConfigFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('enabledColTemplate', { static: true }) enabledColTemplate!: TemplateRef<unknown>;
  @ViewChild('flagColTemplate', { static: true }) flagColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = AUDIT_CONFIG_PAGE_SIZE_OPTIONS;
  readonly enabledOptions = AUDIT_CONFIG_ENABLED_OPTIONS;
  readonly flagYes = AUDIT_CONFIG_FLAG.YES;
  columns: ColumnDefinition[][] = [];

  /** Bộ đếm ngôn ngữ — mỗi lần đổi ngôn ngữ sẽ tăng, dùng làm dep cho `enabledOptionsTranslated`. */
  private readonly langTick = signal(0);

  /** Options đã được translate cho cmm-select (optionLabel chỉ định property name, không pipe translate).
   *  Phụ thuộc `langTick` nên tự cập nhật khi user đổi ngôn ngữ runtime. */
  readonly enabledOptionsTranslated = computed(() => {
    this.langTick();
    return this.enabledOptions.map((opt) => ({
      ...opt,
      label: this.translate.instant(opt.label),
    }));
  });

  readonly filterForm = this.fb.group({
    keyword: [''],
    enabled: [null as AuditFlag | null],
  });

  constructor() {
    // Đẩy tick mỗi lần đổi ngôn ngữ để `enabledOptionsTranslated` tính lại.
    this.translate.onLangChange
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.langTick.update((n) => n + 1));

    // Debounce search input để giảm số lần gọi API
    this.filterForm.controls.keyword.valueChanges
      .pipe(
        debounceTime(500),
        distinctUntilChanged(),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(() => {
        this.handleSearch();
      });

    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  ngOnInit(): void {
    this.columns = AUDIT_CONFIG_LIST_COLUMNS(this.enabledColTemplate, this.flagColTemplate, this.actionColTemplate);
    this.facade.init();
  }

  handleSearch(): void {
    this.facade.search(this.filterForm.getRawValue());
  }

  handleResetAndRefresh(): void {
    this.filterForm.reset({ keyword: '', enabled: null });
    this.facade.resetFilter();
    this.facade.refreshCache();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    this.facade.openFormDialog('ADD');
  }

  handleEdit(row: AuditConfig): void {
    this.facade.openFormDialog('EDIT', row);
  }

  handleDelete(row: AuditConfig): void {
    this.facade.confirmDelete(row);
  }

  handleToggleEnabled(row: AuditConfig): void {
    this.facade.toggleEnabled(row);
  }

  handleBulkEnableAll(): void {
    this.facade.bulkEnableAll();
  }

  handleBulkDisableAll(): void {
    this.facade.bulkDisableAll();
  }

  /**
   * Metadata cho cột log (logInsert/logUpdate/logDelete).
   * Nếu bảng không được kích hoạt (enabled = N), luôn hiển thị "Không hiệu lực"
   * để thể hiện các cờ này đang bị phụ thuộc.
   */
  flagLogMeta(flag: AuditFlag, enabled: AuditFlag): { label: string; status: StatusType } {
    if (enabled === AUDIT_CONFIG_FLAG.NO) {
      return { label: 'common.inactive', status: 'disabled' };
    }
    return AUDIT_CONFIG_FLAG_META[flag];
  }
}
