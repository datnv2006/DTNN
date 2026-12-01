import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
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
  CmmHeadingDirective,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  ColumnDefinition,
  StatusBadgeDirective,
  StatusType,
} from '@cdtnn-core/ui';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import {
  CLIENT_APP_CHANNEL,
  CLIENT_APP_CHANNEL_LABEL_KEY,
  CLIENT_APP_MAX_LENGTH,
  CLIENT_APP_PAGE_SIZE_OPTIONS,
  CLIENT_APP_STATUS,
  CLIENT_APP_STATUS_META,
} from '../../constants/client-app.const';
import type { NtfClientApp } from '../../dto/client-app.dto';
import { ClientAppFacade } from '../../client-app.facade';
import { CLIENT_APP_LIST_COLUMNS } from './client-app-list.const';

/**
 * Màn "Ứng dụng nhận thông báo" — khuôn `template-list`: list + tìm nhanh + lọc nâng cao + Thêm /
 * Xem / Sửa / Xoá (mềm). Component MỎNG: chỉ inject facade, giữ 2 FormGroup và forward event.
 */
@Component({
  selector: 'ntf-client-app-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslateModule,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmSearchInputComponent,
    CmmSelectComponent,
    CmmTextDirective,
    StatusBadgeDirective,
    RowActionsComponent,
  ],
  templateUrl: './client-app-list.component.html',
  styleUrl: './client-app-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ClientAppListComponent implements OnInit {
  readonly facade = inject(ClientAppFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('codeTemplate', { static: true }) codeTemplate!: TemplateRef<unknown>;
  @ViewChild('channelTemplate', { static: true }) channelTemplate!: TemplateRef<unknown>;
  @ViewChild('modulesTemplate', { static: true }) modulesTemplate!: TemplateRef<unknown>;
  @ViewChild('fcmTemplate', { static: true }) fcmTemplate!: TemplateRef<unknown>;
  @ViewChild('statusTemplate', { static: true }) statusTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = CLIENT_APP_PAGE_SIZE_OPTIONS;
  readonly maxLength = CLIENT_APP_MAX_LENGTH;
  readonly advancedFilterVisible = signal(false);
  columns: ColumnDefinition[][] = [];

  /** Tìm nhanh phủ mã + tên ứng dụng (backend `keyword`). */
  readonly quickForm = this.fb.group({ keyword: [''] });

  readonly filterForm = this.fb.group({
    channelCode: [null as string | null],
    moduleCode: [null as string | null],
    status: [null as number | null],
  });

  /** Nhãn DỊCH SẴN bằng `instant()`: `cmm-select` không chạy pipe `translate` cho `optionLabel`. */
  readonly channelOptions: { label: string; value: string }[] = [
    { label: this.translate.instant(CLIENT_APP_CHANNEL_LABEL_KEY['WEB']), value: CLIENT_APP_CHANNEL.WEB },
    { label: this.translate.instant(CLIENT_APP_CHANNEL_LABEL_KEY['MOBILE']), value: CLIENT_APP_CHANNEL.MOBILE },
  ];

  readonly statusOptions: { label: string; value: number }[] = [
    { label: this.translate.instant('common.active'), value: CLIENT_APP_STATUS.ACTIVE },
    { label: this.translate.instant('common.inactive'), value: CLIENT_APP_STATUS.INACTIVE },
  ];

  ngOnInit(): void {
    this.columns = CLIENT_APP_LIST_COLUMNS(
      this.codeTemplate,
      this.channelTemplate,
      this.modulesTemplate,
      this.fcmTemplate,
      this.statusTemplate,
      this.actionColTemplate,
    );
    this.facade.init();
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  /** Tìm nhanh và nút "Tìm kiếm" của lọc nâng cao dùng CHUNG hàm này — luôn gộp cả 2 form. */
  handleSearch(): void {
    const v = this.filterForm.getRawValue();
    this.facade.search({
      keyword: this.quickForm.getRawValue().keyword || undefined,
      channelCode: v.channelCode ?? undefined,
      moduleCode: v.moduleCode ?? undefined,
      status: v.status ?? undefined,
    });
  }

  /** "Làm mới" của lọc nâng cao chỉ xoá ô lọc nâng cao — GIỮ từ khoá tìm nhanh (DTNN_2026_PM-761). */
  handleReset(): void {
    this.filterForm.reset();
    this.handleSearch();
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

  handleView(row: NtfClientApp): void {
    this.facade.openFormDialog('view', row);
  }

  handleEdit(row: NtfClientApp): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDelete(row: NtfClientApp): void {
    this.facade.confirmDelete(row);
  }

  /** Xoá là xoá MỀM (`STATUS=0`) — dòng hết hiệu lực thì Sửa/Xóa vô nghĩa. */
  isInactive(row: NtfClientApp): boolean {
    return row.status !== CLIENT_APP_STATUS.ACTIVE;
  }

  toggleAdvanced(): void {
    this.advancedFilterVisible.update((v) => !v);
  }

  statusMeta(status: number): { label: string; status: StatusType } {
    return CLIENT_APP_STATUS_META[status] ?? { label: String(status), status: 'disabled' };
  }

  channelLabelKey(code: string): string {
    return CLIENT_APP_CHANNEL_LABEL_KEY[code] ?? code;
  }

  /** Mã phân hệ → tên từ `AP_DOMAIN`; chưa nạp / mã lạ thì hiện nguyên mã. */
  moduleLabels(codes?: string[] | null): string {
    const byCode = new Map<string, string>(this.facade.modules().map((m): [string, string] => [m.code, m.name]));
    return (codes ?? []).map((c): string => byCode.get(c) ?? c).join(', ');
  }
}
