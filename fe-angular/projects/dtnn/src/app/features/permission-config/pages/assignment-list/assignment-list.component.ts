import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, OnInit, signal, TemplateRef, ViewChild, computed } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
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
import {
  PERMISSION_CONFIG_PAGE_SIZE_OPTIONS,
  PERMISSION_STATUS,
  PERMISSION_STATUS_META,
  SUBJECT_TYPE_ICONS,
} from '../../constants/permission-config.const';
import type { PermissionAssignment } from '../../dto/permission-assignment.dto';
import type { PermissionStatus, SubjectType } from '../../dto/permission-rule.dto';
import { PermissionAssignmentFacade } from '../../permission-assignment.facade';
import { PermissionDomainService } from '../../services/permission-domain.service';
import { PERMISSION_ASSIGNMENT_LIST_COLUMNS } from './assignment-list.const';

/**
 * Màn danh sách Assignment
 */
@Component({
  selector: 'dtnn-permission-assignment-list',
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
  templateUrl: './assignment-list.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PermissionAssignmentListComponent implements OnInit {
  readonly facade = inject(PermissionAssignmentFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('subjectTypeColTemplate', { static: true }) subjectTypeColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = PERMISSION_CONFIG_PAGE_SIZE_OPTIONS;
  /** Loại đối tượng từ AP_DOMAIN DP_SUBJECT_TYPE (chỉ loại đang bật) — nhãn sửa ở Danh mục dùng chung */
  readonly subjectTypeOptions = toSignal(inject(PermissionDomainService).getSubjectTypes(), { initialValue: [] });
  readonly statusActive = PERMISSION_STATUS.ACTIVE;
  readonly subjectTypeIcons = SUBJECT_TYPE_ICONS;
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
    subjectType: [null as SubjectType | null],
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
    this.columns = PERMISSION_ASSIGNMENT_LIST_COLUMNS(
      this.subjectTypeColTemplate,
      this.statusColTemplate,
      this.actionColTemplate
    );
    this.facade.init();
  }

  handleSearch(): void {
    this.facade.search(this.filterForm.getRawValue());
  }

  handleReset(): void {
    this.filterForm.reset({ keyword: '', subjectType: null, entityName: null, status: null });
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    this.facade.openFormDialog('ADD');
  }

  handleEdit(row: PermissionAssignment): void {
    this.facade.openFormDialog('EDIT', row);
  }

  handleDelete(row: PermissionAssignment): void {
    this.facade.confirmDelete(row);
  }

  handleToggleStatus(row: PermissionAssignment): void {
    this.facade.toggleStatus(row);
  }

  getStatusMeta(status: PermissionStatus): { label: string; status: StatusType } {
    return PERMISSION_STATUS_META[status];
  }

  /** Loại đang tắt ở AP_DOMAIN không có trong danh sách -> hiện mã gốc */
  getSubjectTypeLabel(type: SubjectType): string {
    return this.subjectTypeOptions().find((opt) => opt.value === type)?.label ?? type;
  }

  getSubjectTypeIcon(type: SubjectType): string {
    return this.subjectTypeIcons[type];
  }
}
