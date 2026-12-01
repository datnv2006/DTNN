import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  OnInit,
  TemplateRef,
  ViewChild,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  ColumnDefinition,
  StatusBadgeDirective,
  StatusType,
} from '@cdtnn-core/ui';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { AuditClientAppFacade } from '../../audit-client-app.facade';
import {
  AUDIT_CLIENT_APP_INTERNAL_CODE,
  AUDIT_CLIENT_APP_MAX_LENGTH,
  AUDIT_CLIENT_APP_PAGE_SIZE_OPTIONS,
  AUDIT_CLIENT_APP_STATUS,
  AUDIT_CLIENT_APP_STATUS_META,
} from '../../constants/audit-client-app.const';
import type { AuditClientApp } from '../../dto/audit-client-app.dto';
import { AUDIT_CLIENT_APP_LIST_COLUMNS } from './audit-client-app-list.const';

/**
 * Màn "Ứng dụng ghi log" — danh mục app ghi vết thay đổi dữ liệu: lọc + Thêm / Xem / Sửa / Xoá (mềm).
 * Component MỎNG: chỉ inject facade, giữ FormGroup và forward event (Rule §3).
 */
@Component({
  selector: 'log-audit-client-app-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslateModule,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmTextDirective,
    StatusBadgeDirective,
    RowActionsComponent,
  ],
  templateUrl: './audit-client-app-list.component.html',
  styleUrl: './audit-client-app-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AuditClientAppListComponent implements OnInit {
  readonly facade = inject(AuditClientAppFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('codeTemplate', { static: true }) codeTemplate!: TemplateRef<unknown>;
  @ViewChild('statusTemplate', { static: true }) statusTemplate!: TemplateRef<unknown>;
  @ViewChild('dateTemplate', { static: true }) dateTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = AUDIT_CLIENT_APP_PAGE_SIZE_OPTIONS;
  readonly maxLength = AUDIT_CLIENT_APP_MAX_LENGTH;
  columns: ColumnDefinition[][] = [];

  /** Từ khoá khớp CHỨA mã/tên ứng dụng (backend `keyword`, không phân biệt hoa thường). */
  readonly filterForm = this.fb.group({
    keyword: [''],
    status: [null as number | null],
  });

  /**
   * Nhãn DỊCH SẴN: `cmm-select` không chạy pipe `translate` cho `optionLabel`. Dựng trong `computed`
   * bám `onLangChange` — `instant()` ở field initializer sẽ chốt tiếng Anh sau F5 (gói `vi` chưa nạp xong).
   */
  private readonly langTick = toSignal(this.translate.onLangChange, { initialValue: null });
  readonly statusOptions = computed(() => {
    this.langTick();
    return [
      { label: this.translate.instant('auditClientApp.status.active'), value: AUDIT_CLIENT_APP_STATUS.ACTIVE },
      { label: this.translate.instant('auditClientApp.status.inactive'), value: AUDIT_CLIENT_APP_STATUS.INACTIVE },
    ];
  });

  ngOnInit(): void {
    this.columns = AUDIT_CLIENT_APP_LIST_COLUMNS(
      this.codeTemplate,
      this.statusTemplate,
      this.dateTemplate,
      this.actionColTemplate,
    );
    this.facade.init();
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  handleSearch(): void {
    const v = this.filterForm.getRawValue();
    this.facade.search({ keyword: v.keyword || undefined, status: v.status ?? undefined });
  }

  handleReset(): void {
    this.filterForm.reset();
    this.facade.reset();
  }

  handlePageChange(state: CDTNNPaginatorState): void {
    this.facade.changePage(state);
  }

  handleSortChange(event: { field?: string; order?: number }): void {
    this.facade.changeSort(event);
  }

  handleAdd(): void {
    this.facade.openFormDialog('add');
  }

  handleView(row: AuditClientApp): void {
    this.facade.openFormDialog('view', row);
  }

  handleEdit(row: AuditClientApp): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDelete(row: AuditClientApp): void {
    this.facade.confirmDelete(row);
  }

  /** App nội bộ (`FPT`) — backend chặn xoá/ngừng dùng nên không hiện nút Xóa. */
  isInternal(row: AuditClientApp): boolean {
    return row.appCode === AUDIT_CLIENT_APP_INTERNAL_CODE;
  }

  statusMeta(status: number): { label: string; status: StatusType } {
    return AUDIT_CLIENT_APP_STATUS_META[status] ?? { label: String(status), status: 'disabled' };
  }

  /** `formatDate(value, withTime)` — tham số 2 là CÓ/KHÔNG kèm giờ, không phải chuỗi format. */
  displayDate(value?: string | null): string {
    return formatDate(value, true);
  }
}
