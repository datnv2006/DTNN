import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  effect,
  ElementRef,
  inject,
  input,
  OnInit,
  signal,
  TemplateRef,
  untracked,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  ColumnDefinition,
  CommonDialogService,
} from '@cdtnn-core/ui';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TranslatePipe } from '@ngx-translate/core';
import { focusFormControl } from '@utils/focus-form-field';
import { formatDate, toApiDate } from '@utils/format-date';
import { formatNumber } from '@utils/format-number';
import { trimStringControls } from '@utils/trim-string-controls';
import { MinistryCascade } from '../../ministry-cascade';
import { toCodeOptions } from '../../ministry-options';
import { MINISTRY_KEYWORD_MAX_LENGTH, MINISTRY_PAGE_SIZE_OPTIONS } from '../../ministry.const';
import type { MinistryRecord } from '../../ministry.dto';
import type { MinistryFacadeBase } from '../../ministry.facade';
import { MinistryImportDialogComponent } from '../ministry-import-dialog/ministry-import-dialog.component';
import { ministryListColumns } from './ministry-list.const';

/**
 * Màn danh sách dùng chung của Nhập / Xuất hàng từ các Bộ/Ngành, theo khuôn `ap-domain-list`:
 * MỘT card — tiêu đề trái; phải là ô tìm nhanh + Lọc nâng cao + Nhập từ file + Xuất danh sách + Thêm mới;
 * khối lọc nâng cao (đóng sẵn), kẻ ngăn, bảng, phân trang.
 *
 * Màn cha (`MinistryImportListComponent` / `MinistryExportListComponent`) chỉ truyền facade của mình.
 */
@Component({
  selector: 'cdtnn-ministry-list',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    TranslatePipe,
    CmmSearchInputComponent,
    CmmSelectComponent,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CmmHeadingDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    RowActionsComponent,
  ],
  templateUrl: './ministry-list.component.html',
  styleUrl: './ministry-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MinistryListComponent implements OnInit {
  readonly facade = input.required<MinistryFacadeBase>();

  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly dialogService = inject(CommonDialogService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateTimeColTemplate', { static: true }) dateTimeColTemplate!: TemplateRef<unknown>;
  @ViewChild('numberColTemplate', { static: true }) numberColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = MINISTRY_PAGE_SIZE_OPTIONS;
  readonly keywordMax = MINISTRY_KEYWORD_MAX_LENGTH;
  /** Rule §11.10: mở màn ở chế độ tìm nhanh, bấm "Lọc nâng cao" mới hiện khối điều kiện. */
  readonly advancedFilterVisible = signal(false);

  readonly quickForm = this.fb.group({ keyword: [''] });
  readonly filterForm = this.fb.group({
    ministryCode: [null as string | null],
    method: [null as string | null],
    goodsCategoryId: [null as number | null],
    goodsId: [null as number | null],
    warehouseId: [null as number | null],
    dateFrom: [null as Date | null],
    dateTo: [null as Date | null],
  });

  readonly ministryOptions = computed(() => toCodeOptions(this.facade().ministries()));
  readonly methodOptions = computed(() => toCodeOptions(this.facade().methods()));

  cascade!: MinistryCascade;
  columns: ColumnDefinition[][] = [];

  constructor() {
    this.destroyRef.onDestroy(() => this.facade().destroy());
    afterNextRender(() => focusFormControl(this.host.nativeElement, 'keyword'));
    // Bộ mặc định về sau khi danh mục Bộ nạp xong — điền vào ô lọc để người dùng thấy điều kiện đang áp dụng.
    effect(() => {
      const code = this.facade().defaultMinistryCode();
      if (code) {
        untracked(() => this.filterForm.controls.ministryCode.setValue(code));
      }
    });
  }

  ngOnInit(): void {
    const facade = this.facade();
    this.cascade = new MinistryCascade(facade, true);
    this.columns = ministryListColumns(facade.config.i18n, {
      date: this.dateColTemplate,
      dateTime: this.dateTimeColTemplate,
      number: this.numberColTemplate,
      action: this.actionColTemplate,
    });
    this.filterForm.controls.ministryCode.valueChanges.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((code) => {
      this.filterForm.patchValue({ goodsCategoryId: null, goodsId: null, warehouseId: null }, { emitEvent: false });
      this.cascade.loadMinistry(code);
    });
    this.filterForm.controls.goodsCategoryId.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((categoryId) => {
        this.filterForm.patchValue({ goodsId: null }, { emitEvent: false });
        this.cascade.loadGoods(categoryId, this.filterForm.controls.ministryCode.value);
      });
    facade.init();
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((v) => !v);
  }

  /** Tìm nhanh (Enter / kính lúp / ×) và nút Tìm kiếm: gộp cả lọc nâng cao đang nhập. */
  handleSearch(): void {
    trimStringControls(this.quickForm);
    const f = this.filterForm.getRawValue();
    this.facade().search({
      keyword: this.quickForm.getRawValue().keyword ?? '',
      ministryCode: f.ministryCode || null,
      method: f.method || null,
      goodsCategoryId: f.goodsCategoryId,
      goodsId: f.goodsId,
      warehouseId: f.warehouseId,
      dateFrom: toApiDate(f.dateFrom),
      dateTo: toApiDate(f.dateTo),
    });
  }

  /** Làm mới: xoá lọc nâng cao, Bộ về Bộ mặc định, GIỮ từ khoá tìm nhanh (như ap-domain). */
  handleReset(): void {
    trimStringControls(this.quickForm);
    this.clearAdvancedFilter(this.facade().defaultMinistryCode());
    this.facade().resetFilter({ keyword: this.quickForm.getRawValue().keyword ?? '' });
  }

  private clearAdvancedFilter(ministryCode: string | null): void {
    this.filterForm.reset({ ministryCode });
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade().changePage(event);
  }

  handleAdd(): void {
    this.facade().openFormDialog('create', undefined, (ministryCode) => {
      this.quickForm.reset({ keyword: '' });
      this.clearAdvancedFilter(ministryCode);
    });
  }

  handleView(row: MinistryRecord): void {
    this.facade().openFormDialog('view', row);
  }

  handleEdit(row: MinistryRecord): void {
    this.facade().openFormDialog('edit', row);
  }

  handleDelete(row: MinistryRecord): void {
    this.facade().confirmDelete(row);
  }

  handleOpenImport(): void {
    this.dialogService
      .openDialog(MinistryImportDialogComponent, { facade: this.facade() }, { width: '560px' })
      .subscribe();
  }

  displayDate(value?: string | null): string {
    return formatDate(value);
  }

  displayDateTime(value?: string | null): string {
    return formatDate(value, true);
  }

  displayNumber(value: number | string | null | undefined): string {
    return formatNumber(value);
  }
}
