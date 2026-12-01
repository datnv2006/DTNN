import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  type OnInit,
  type TemplateRef,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  type CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTagComponent,
  CmmTextDirective,
  type ColumnDefinition,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { debounceTime } from 'rxjs';
import {
  ENDPOINT_CONFIG_ACTIVE,
  ENDPOINT_AUTH_TYPE_OPTIONS,
  ENDPOINT_CONFIG_PAGE_SIZE_OPTIONS,
  ENDPOINT_STATUS_OPTIONS,
  ENDPOINT_TYPE,
  ENDPOINT_TYPE_OPTIONS,
  hasOwnAuth,
} from '../../constants/endpoint-config.const';
import type { EndpointConfig } from '../../dto/endpoint-config.dto';
import { EndpointConfigFacade } from '../../endpoint-config.facade';
import { translatedOptions } from '../../endpoint-config.options';
import { ENDPOINT_CONFIG_LIST_COLUMNS } from './endpoint-config-list.const';

/** Gõ xong khoảng này mới lọc — cùng mẫu với các màn danh mục khác (vd Loại quy định). */
const KEYWORD_DEBOUNCE_MS = 300;

@Component({
  selector: 'cdtnn-endpoint-config-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTagComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
  ],
  templateUrl: './endpoint-config-list.component.html',
  styleUrl: './endpoint-config-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [EndpointConfigFacade],
})
export class EndpointConfigListComponent implements OnInit {
  readonly facade = inject(EndpointConfigFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('nameColTemplate', { static: true }) nameColTemplate!: TemplateRef<unknown>;
  @ViewChild('typeColTemplate', { static: true }) typeColTemplate!: TemplateRef<unknown>;
  @ViewChild('authColTemplate', { static: true }) authColTemplate!: TemplateRef<unknown>;
  @ViewChild('cacheColTemplate', { static: true }) cacheColTemplate!: TemplateRef<unknown>;
  @ViewChild('usedByColTemplate', { static: true }) usedByColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = ENDPOINT_CONFIG_PAGE_SIZE_OPTIONS;
  readonly activeValue = ENDPOINT_CONFIG_ACTIVE;

  /** Nhãn lấy lại khi file ngôn ngữ nạp xong — `instant()` lúc khởi tạo từng kẹt ở mã `endpointConfig.type.…`. */
  readonly typeOptions = translatedOptions(this.translate, ENDPOINT_TYPE_OPTIONS);
  readonly activeOptions = translatedOptions(this.translate, ENDPOINT_STATUS_OPTIONS);

  readonly filterForm = this.fb.group({
    keyword: [''],
    endpointType: [null as string | null],
    active: [null as number | null],
  });

  columns: ColumnDefinition[][] = [];

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());

    // Lọc ngay khi gõ (diem-ket-noi.md §3.1). KHÔNG dùng distinctUntilChanged: "Đặt lại" xóa ô
    // mà không phát sự kiện, nên lần gõ lại đúng từ khóa cũ sẽ bị bỏ qua.
    this.filterForm.controls.keyword.valueChanges
      .pipe(debounceTime(KEYWORD_DEBOUNCE_MS), takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.handleSearch());

    // Chọn Loại / Trạng thái là lọc luôn — không bắt người dùng bấm thêm Tìm kiếm.
    this.filterForm.controls.endpointType.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.handleSearch());
    this.filterForm.controls.active.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.handleSearch());
  }

  ngOnInit(): void {
    this.columns = ENDPOINT_CONFIG_LIST_COLUMNS(
      this.nameColTemplate,
      this.typeColTemplate,
      this.authColTemplate,
      this.cacheColTemplate,
      this.usedByColTemplate,
      this.statusColTemplate,
      this.actionColTemplate,
    );
    this.facade.init();
  }

  /** Nhãn của loại điểm (key i18n, nhãn §1 của tài liệu); mã lạ thì hiện nguyên mã để còn lần ra dữ liệu hỏng. */
  typeLabel(value: string): string {
    return ENDPOINT_TYPE_OPTIONS.find((option) => option.value === value)?.label ?? value;
  }

  /**
   * Nhãn ô Xác thực (key i18n hoặc chữ sẵn như "Basic"); mã lạ thì hiện nguyên mã. Không khai xác
   * thực riêng (trống/NONE): điểm nội bộ đi theo phiên đăng nhập, điểm bên thứ 3 thì không xác thực.
   */
  authLabel(row: Pick<EndpointConfig, 'endpointType' | 'authType'>): string {
    if (!hasOwnAuth(row.authType)) {
      return this.isInternalType(row.endpointType) ? 'endpointConfig.auth.session' : 'endpointConfig.auth.none';
    }
    const authType = row.authType as string;
    return ENDPOINT_AUTH_TYPE_OPTIONS.find((option) => option.value === authType.toUpperCase())?.label ?? authType;
  }

  hasOwnAuth(authType: string | null | undefined): boolean {
    return hasOwnAuth(authType);
  }

  /** Chip Loại: nội bộ xanh lá, bên thứ 3 màu chủ đạo — như prototype (typeChip của diem-ket-noi.js). */
  isInternalType(value: string): boolean {
    return value === ENDPOINT_TYPE.INTERNAL_LOOKUP;
  }

  /**
   * Dòng phụ dưới Tên gọi như prototype: `GET http://category-service/api/warehouse/lookup`.
   * Nối thẳng gốc + đường dẫn, không tự chèn "/" — hiện đúng chuỗi sẽ được gọi, lệch dấu "/" thì
   * người khai nhìn ra ngay.
   */
  requestLine(row: EndpointConfig): string {
    return `${row.httpMethod ?? ''} ${row.baseUrl ?? ''}${row.path ?? ''}`.trim();
  }

  handleSearch(): void {
    const raw = this.filterForm.getRawValue();
    this.facade.search({
      keyword: raw.keyword?.trim() || null,
      endpointType: raw.endpointType,
      active: raw.active,
    });
  }

  handleReset(): void {
    // emitEvent: false — nếu không, 3 ô bị xóa sẽ bắn thêm 3 lần lọc bên cạnh `resetFilter`.
    this.filterForm.reset({ keyword: '', endpointType: null, active: null }, { emitEvent: false });
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    this.facade.openFormDialog('add');
  }

  handleView(row: EndpointConfig): void {
    this.facade.openFormDialog('view', row);
  }

  handleEdit(row: EndpointConfig): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDeactivate(row: EndpointConfig): void {
    this.facade.confirmDeactivate(row);
  }
}
