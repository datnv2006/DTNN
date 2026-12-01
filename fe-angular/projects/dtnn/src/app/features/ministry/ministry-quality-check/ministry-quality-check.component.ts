import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  signal,
  type OnInit,
  type TemplateRef,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  type CDTNNPaginatorState,
  type ColumnDefinition,
} from '@cdtnn-core/ui';
import { ApDomainService } from '@features/category/ap-domain/services/ap-domain.service';
import type { QualityOption } from '@features/quality/shared/dto/quality-common.dto';
import { TranslatePipe } from '@ngx-translate/core';
import { formatDate, toApiDate } from '@utils/format-date';
import {
  catchError,
  combineLatest,
  distinctUntilChanged,
  finalize,
  of,
  startWith,
  switchMap,
  type Subscription,
  tap,
} from 'rxjs';
import type {
  MinistryQualityCheckDto,
  MinistryQualityCheckFilter,
  MinistryWarehouseOption,
} from './ministry-quality-check.dto';
import { MinistryQualityCheckService } from './ministry-quality-check.service';

const PAGE_SIZE_OPTIONS = [
  { value: 10, label: '10' },
  { value: 20, label: '20' },
  { value: 50, label: '50' },
];

const CHECK_RESULT_OPTIONS: QualityOption<string>[] = [
  { value: 'PASS', label: 'Đạt - PASS' },
  { value: 'FAIL', label: 'Không đạt - FAIL' },
];

const EMPTY_FILTER: MinistryQualityCheckFilter = {
  keyword: '',
  ministryCode: '',
  goodsCategoryId: null,
  goodsId: null,
  warehouseId: null,
  inspectionKind: '',
  checkDateFrom: '',
  checkDateTo: '',
  inspectorName: '',
  minutesNo: '',
  checkResult: '',
  statusDesc: '',
};

@Component({
  selector: 'dtnn-ministry-quality-check',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmSearchInputComponent,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmSelectComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
  ],
  templateUrl: './ministry-quality-check.component.html',
  styleUrl: './ministry-quality-check.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MinistryQualityCheckComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly service = inject(MinistryQualityCheckService);
  private readonly apDomainService = inject(ApDomainService);
  private listRequest?: Subscription;
  private detailRequest?: Subscription;

  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = PAGE_SIZE_OPTIONS;
  readonly advancedFilterVisible = signal(false);
  readonly currentPage = signal(0);
  readonly pageSize = signal(PAGE_SIZE_OPTIONS[0].value);
  readonly loading = signal(false);
  readonly totalRecords = signal(0);
  readonly detailLoading = signal(false);
  readonly detail = signal<MinistryQualityCheckDto | null>(null);
  readonly records = signal<MinistryQualityCheckDto[]>([]);
  readonly ministryOptions = signal<{ label: string; value: string }[]>([]);
  readonly inspectionKindOptions = signal<QualityOption<string>[]>([]);
  readonly checkResultOptions = signal(CHECK_RESULT_OPTIONS);
  readonly goodsCategoryOptions = signal<QualityOption<number>[]>([]);
  readonly goodsOptions = signal<QualityOption<number>[]>([]);
  readonly warehouseOptions = signal<QualityOption<number>[]>([]);
  readonly goodsCategoryOptionsLoading = signal(false);
  readonly goodsOptionsLoading = signal(false);
  readonly warehouseOptionsLoading = signal(false);
  private readonly appliedFilter = signal(EMPTY_FILTER);

  readonly quickForm = this.fb.group({ keyword: [''] });
  readonly filterForm = this.fb.group({
    ministryCode: [null as string | null],
    goodsCategoryId: [null as number | null],
    goodsId: [null as number | null],
    warehouseId: [null as number | null],
    inspectionKind: [null as string | null],
    checkDateFrom: [null as Date | null],
    checkDateTo: [null as Date | null],
    inspectorName: [''],
    minutesNo: [''],
    checkResult: [null as string | null],
    statusDesc: [''],
  });

  columns: ColumnDefinition[][] = [];

  ngOnInit(): void {
    this.columns = [
      [
        { header: 'ministryQualityCheck.column.checkId', field: 'checkId', width: '100px', index: 1 },
        { header: 'ministryQualityCheck.column.ministryCode', field: 'ministryCode', width: '150px', index: 2 },
        { header: 'ministryQualityCheck.column.goodsCategoryId', field: 'goodsCategoryId', width: '150px', index: 3 },
        { header: 'ministryQualityCheck.column.goodsId', field: 'goodsId', width: '120px', index: 4 },
        { header: 'ministryQualityCheck.column.warehouseId', field: 'warehouseId', width: '130px', index: 5 },
        { header: 'ministryQualityCheck.column.inspectionKind', field: 'inspectionKind', width: '160px', index: 6 },
        {
          header: 'ministryQualityCheck.column.checkDate',
          field: 'checkDate',
          width: '140px',
          customTemplate: this.dateColTemplate,
          index: 7,
        },
        { header: 'ministryQualityCheck.column.inspectorName', field: 'inspectorName', width: '180px', index: 8 },
        { header: 'ministryQualityCheck.column.minutesNo', field: 'minutesNo', width: '180px', index: 9 },
        { header: 'ministryQualityCheck.column.checkResult', field: 'checkResult', width: '120px', index: 10 },
        { header: 'ministryQualityCheck.column.statusDesc', field: 'statusDesc', width: '220px', index: 11 },
        { header: 'ministryQualityCheck.column.note', field: 'note', width: '220px', index: 12 },
      ],
    ];
    this.destroyRef.onDestroy(() => {
      this.listRequest?.unsubscribe();
      this.detailRequest?.unsubscribe();
    });
    this.watchMinistrySelection();
    this.watchGoodsCategorySelection();
    this.watchWarehouseSelection();
    this.loadMinistryOptions();
    this.loadInspectionKindOptions();
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((visible) => !visible);
  }

  handleSearch(): void {
    const filter = this.filterForm.getRawValue();
    this.appliedFilter.set({
      keyword: this.quickForm.controls.keyword.value?.trim() ?? '',
      ministryCode: filter.ministryCode?.trim() ?? '',
      goodsCategoryId: filter.goodsCategoryId ?? null,
      goodsId: filter.goodsId ?? null,
      warehouseId: filter.warehouseId ?? null,
      inspectionKind: filter.inspectionKind?.trim() ?? '',
      checkDateFrom: toApiDate(filter.checkDateFrom) ?? '',
      checkDateTo: toApiDate(filter.checkDateTo) ?? '',
      inspectorName: filter.inspectorName?.trim() ?? '',
      minutesNo: filter.minutesNo?.trim() ?? '',
      checkResult: filter.checkResult?.trim() ?? '',
      statusDesc: filter.statusDesc?.trim() ?? '',
    });
    this.currentPage.set(0);
    this.fetchList();
  }

  handleReset(): void {
    const defaultMinistryCode = this.getDefaultMinistryCode();
    this.quickForm.reset({ keyword: '' });
    this.filterForm.reset({
      ministryCode: defaultMinistryCode,
      goodsCategoryId: null,
      goodsId: null,
      warehouseId: null,
      inspectionKind: null,
      checkDateFrom: null,
      checkDateTo: null,
      inspectorName: '',
      minutesNo: '',
      checkResult: null,
      statusDesc: '',
    });
    this.appliedFilter.set({
      ...EMPTY_FILTER,
      ministryCode: defaultMinistryCode ?? '',
    });
    this.currentPage.set(0);
    this.detail.set(null);
    this.fetchList();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.currentPage.set(Math.max(0, (event.currentPage ?? 1) - 1));
    if (this.pageSizeOptions.some((option) => option.value === event.recordPerPage)) {
      this.pageSize.set(event.recordPerPage);
    }
    this.fetchList();
  }

  handleRowClick(row: Record<string, unknown>): void {
    if (typeof row['checkId'] !== 'number') {
      return;
    }
    this.detailRequest?.unsubscribe();
    this.detail.set(null);
    this.detailLoading.set(true);
    this.detailRequest = this.service
      .getById(row['checkId'])
      .pipe(finalize(() => this.detailLoading.set(false)))
      .subscribe({
        next: (record) => this.detail.set(record),
      });
  }

  displayDate(value: string | null): string {
    return formatDate(value, false);
  }

  private fetchList(): void {
    this.listRequest?.unsubscribe();
    this.records.set([]);
    this.totalRecords.set(0);
    this.loading.set(true);
    this.listRequest = this.service
      .search(this.appliedFilter(), this.currentPage(), this.pageSize())
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (response) => {
          this.records.set(response.content);
          this.totalRecords.set(response.totalElements);
        },
      });
  }

  private loadMinistryOptions(): void {
    this.apDomainService.getByTypeActive('MINISTRY').subscribe({
      next: (rows) => {
        const options = (rows ?? [])
          .filter((row) => row.value?.trim().toUpperCase() === 'DTQG')
          .map((row) => ({
            value: row.code,
            label: `${row.code} - ${row.name}`,
          }));
        this.ministryOptions.set(options);
        const defaultMinistryCode = options[0]?.value ?? null;
        this.filterForm.controls.ministryCode.setValue(defaultMinistryCode);
        this.appliedFilter.update((filter) => ({
          ...filter,
          ministryCode: defaultMinistryCode ?? '',
        }));
        this.fetchList();
      },
      error: () => {
        this.ministryOptions.set([]);
        this.fetchList();
      },
    });
  }

  private loadInspectionKindOptions(): void {
    this.apDomainService.getByTypeActive('INSTYPE').subscribe({
      next: (rows) =>
        this.inspectionKindOptions.set(
          (rows ?? []).map((row) => ({
            value: row.code,
            label: `${row.code} - ${row.name}`,
          })),
        ),
      error: () => this.inspectionKindOptions.set([]),
    });
  }

  private getDefaultMinistryCode(): string | null {
    return this.ministryOptions()[0]?.value ?? null;
  }

  private watchWarehouseSelection(): void {
    const warehouseControl = this.filterForm.controls.warehouseId;

    this.filterForm.controls.ministryCode.valueChanges
      .pipe(
        startWith(this.filterForm.controls.ministryCode.value),
        distinctUntilChanged(),
        tap(() => {
          warehouseControl.reset(null, { emitEvent: false });
          this.warehouseOptions.set([]);
        }),
        switchMap((ministryCode) => {
          this.warehouseOptionsLoading.set(true);
          return this.service.getWarehouses(ministryCode).pipe(
            catchError(() => of([])),
            finalize(() => this.warehouseOptionsLoading.set(false)),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((rows) => {
        this.warehouseOptions.set(rows.flatMap((row: MinistryWarehouseOption) => {
          const value = row.warehouseId ?? row.id ?? row.value;
          const label = [
            row.warehouseLabel,
            row.label,
            row.warehouseName,
            row.whName,
            row.name,
            row.warehouseCode,
            row.whCode,
            row.code,
          ].find((candidate) => candidate?.trim());
          if (value == null || !label) {
            return [];
          }
          const name = [row.warehouseName, row.whName, row.name, row.label]
            .find((candidate) => candidate?.trim());
          const code = [row.warehouseCode, row.whCode, row.code]
            .find((candidate) => candidate?.trim());
          const displayLabel =
            row.warehouseLabel?.trim() ||
            row.label?.trim() ||
            `${code ? `${code.trim()} - ` : ''}${name?.trim() || label.trim()}`;
          return [{ value, label: displayLabel }];
        }));
      });
  }

  private watchMinistrySelection(): void {
    const categoryControl = this.filterForm.controls.goodsCategoryId;

    this.filterForm.controls.ministryCode.valueChanges
      .pipe(
        startWith(this.filterForm.controls.ministryCode.value),
        distinctUntilChanged(),
        tap(() => {
          categoryControl.reset(null);
          this.goodsCategoryOptions.set([]);
        }),
        switchMap((ministryCode) => {
          this.goodsCategoryOptionsLoading.set(true);
          return this.service.getGoodsCategories(ministryCode).pipe(
            catchError(() => of([])),
            finalize(() => this.goodsCategoryOptionsLoading.set(false)),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((rows) => {
        this.goodsCategoryOptions.set(rows.flatMap((row) => {
          const id = row.goodsCategoryId ?? row.id ?? row.value;
          const name = row.categoryName ?? row.goodsCategoryName ?? row.goodsClassName ?? row.label;
          if (id == null || !name?.trim()) {
            return [];
          }
          const code = (row.categoryCode ?? row.code)?.trim();
          return [{ value: id, label: `${code ? `${code} - ` : ''}${name.trim()}` }];
        }));
      });
  }

  private watchGoodsCategorySelection(): void {
    const goodsControl = this.filterForm.controls.goodsId;
    const ministryCode$ = this.filterForm.controls.ministryCode.valueChanges.pipe(
      startWith(this.filterForm.controls.ministryCode.value),
      distinctUntilChanged(),
    );
    const goodsCategoryId$ = this.filterForm.controls.goodsCategoryId.valueChanges.pipe(
      startWith(this.filterForm.controls.goodsCategoryId.value),
      distinctUntilChanged(),
    );

    combineLatest([ministryCode$, goodsCategoryId$])
      .pipe(
        distinctUntilChanged(
          ([previousMinistry, previousCategory], [ministry, category]) =>
            previousMinistry === ministry && previousCategory === category,
        ),
        tap(() => {
          goodsControl.reset(null, { emitEvent: false });
          this.goodsOptions.set([]);
        }),
        switchMap(([ministryCode, goodsCategoryId]) => {
          this.goodsOptionsLoading.set(true);
          return this.service.getGoods(goodsCategoryId, ministryCode).pipe(
            catchError(() => of([])),
            finalize(() => this.goodsOptionsLoading.set(false)),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((rows) => {
        this.goodsOptions.set(rows.flatMap((row) => {
          const id = row.goodsId ?? row.id ?? row.value;
          const name = row.name ?? row.goodsName ?? row.label;
          if (id == null || !name?.trim()) {
            return [];
          }
          const code = row.code ?? row.goodsCode;
          return [{ value: id, label: `${code ? `${code} - ` : ''}${name.trim()}` }];
        }));
      });
  }

}
