import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, type OnInit, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  CmmTreeSelectComponent,
  CDTNNTableModule,
  CustomCdtnnPaginatorComponent,
  CommonDialogService,
  type ColumnDefinition,
  type CDTNNPaginatorState,
} from '@cdtnn-core/ui';
import type { TreeNode } from 'primeng/api';
import { SilentHttpError } from '@core/silent-error.interceptor';
import { formatDate, toApiDate } from '@utils/format-date';
import { saveAs } from 'file-saver';
import { catchError, finalize, from, map, of, type Observable, type Subscription, switchMap } from 'rxjs';
import { DocumentPrintPreviewDialogComponent } from '../../document-dynamic/components/document-print-preview-dialog/document-print-preview-dialog.component';
import { blobErrorMessage } from '../../document-dynamic/utils/blob-error.util';
import type { QualityOption } from '../../quality/shared/dto/quality-common.dto';
import { QualityOptionService, type WarehouseTreeNode } from '../../quality/shared/services/quality-option.service';
import type { StockMovement, StockMovementDocument, StockMovementFilter } from './stock-movement.dto';
import { StockMovementService } from './stock-movement.service';

@Component({
  selector: 'dtnn-stock-movement',
  standalone: true,
  imports: [
    CommonModule,
    TranslatePipe,
    ReactiveFormsModule,
    CmmButtonComponent,
    CmmSearchInputComponent,
    CmmSelectComponent,
    CmmDatepickerComponent,
    CmmHeadingDirective,
    CmmTextDirective,
    CmmTreeSelectComponent,
    CDTNNTableModule,
    CustomCdtnnPaginatorComponent,
  ],
  templateUrl: './stock-movement.component.html',
  styleUrl: './stock-movement.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StockMovementComponent implements OnInit {
  private readonly service = inject(StockMovementService);
  private readonly options = inject(QualityOptionService);
  private readonly dialog = inject(CommonDialogService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder);
  private readonly translate = inject(TranslateService);
  private readonly language = toSignal(this.translate.onLangChange);
  private listRequest?: Subscription;
  private docsRequest?: Subscription;
  private goodsRequest?: Subscription;
  private appliedFilter: StockMovementFilter = {};
  readonly advancedOpen = signal(false);
  readonly loading = signal(false);
  readonly docsLoading = signal(false);
  readonly exporting = signal(false);
  readonly error = signal('');
  readonly docsError = signal('');
  readonly optionsError = signal('');
  readonly exportError = signal('');
  readonly rows = signal<StockMovement[]>([]);
  readonly docs = signal<StockMovementDocument[]>([]);
  readonly selected = signal<StockMovement | null>(null);
  readonly total = signal(0);
  readonly page = signal(0);
  readonly size = signal(10);
  readonly pageSizes = [10, 20, 50];
  readonly pageSizeOptions = this.pageSizes.map((value) => ({ value, label: String(value) }));
  readonly pages = computed(() => Math.max(1, Math.ceil(this.total() / this.size())));
  readonly from = computed(() => (this.total() ? this.page() * this.size() + 1 : 0));
  readonly to = computed(() => Math.min((this.page() + 1) * this.size(), this.total()));
  readonly warehouses = signal<WarehouseTreeNode[]>([]);
  readonly warehouseOptions = computed(() => {
    const build = (nodes: WarehouseTreeNode[]): TreeNode<WarehouseTreeNode>[] => nodes.map((node) => ({
      key: String(node.id), label: node.name, data: node, children: build(node.children ?? []),
    }));
    return build(this.warehouses());
  });
  readonly warehouseSelection = computed(() => {
    const find = (nodes: TreeNode<WarehouseTreeNode>[]): TreeNode<WarehouseTreeNode> | null => {
      for (const node of nodes) {
        if (node.data?.id === this.warehouseId()) { return node; }
        const child = find(node.children ?? []);
        if (child) { return child; }
      }
      return null;
    };
    return find(this.warehouseOptions());
  });
  readonly movementColumns: ColumnDefinition[][] = [[
    { index: 1, field: 'goodsCategoryName', header: 'stockMovement.category' }, { index: 2, field: 'goodsCode', header: 'stockMovement.goodsCode' },
    { index: 3, field: 'goodsName', header: 'stockMovement.goodsName' }, { index: 4, field: 'siteName', header: 'warehouse.level.site' },
    { index: 5, field: 'buildingName', header: 'warehouse.level.building' }, { index: 6, field: 'location', header: 'stockMovement.locationDetail' },
    { index: 7, field: 'quantity', header: 'stockMovement.quantity', thClassName: 'text-right' }, { index: 8, field: 'uom', header: 'stockMovement.uom' },
    { index: 9, field: 'movementType', header: 'stockMovement.direction' }, { index: 10, field: 'movementDate', header: 'stockMovement.movementDate' },
  ]];
  readonly documentColumns: ColumnDefinition[][] = [[
    { index: 1, field: 'docTypeName', header: 'stockMovement.docType' }, { index: 2, field: 'docNo', header: 'stockMovement.docNo' },
    { index: 3, field: 'docDate', header: 'stockMovement.docDate' }, { index: 4, field: 'creator', header: 'stockMovement.creator' },
    { index: 5, field: 'action', header: 'common.action' },
  ]];
  readonly categories = signal<QualityOption<number>[]>([]);
  readonly goods = signal<QualityOption<number>[]>([]);
  readonly directions = computed<QualityOption<string>[]>(() => {
    this.language();
    return [
      { label: this.translate.instant('stockMovement.import'), value: 'IMPORT' },
      { label: this.translate.instant('stockMovement.export'), value: 'EXPORT' },
    ];
  });
  readonly quickForm = this.fb.group({ keyword: [''] });
  readonly filterForm = this.fb.group({
    warehouseId: [null as number | null],
    goodsCategoryId: [null as number | null],
    goodsId: [null as number | null],
    movementType: [null as 'IMPORT' | 'EXPORT' | null],
    fromDate: [null as Date | null],
    toDate: [null as Date | null],
  });
  private readonly warehouseId = toSignal(this.filterForm.controls.warehouseId.valueChanges, { initialValue: null });
  ngOnInit(): void {
    this.loadOptions();
    this.search();
  }
  loadOptions(): void {
    this.optionsError.set('');
    this.options
      .warehouseTree()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => this.warehouses.set(rows),
        error: () => this.optionsError.set('stockMovement.treeLoadFailed'),
      });
    this.options
      .goodsCategories()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => this.categories.set(rows),
        error: () => this.optionsError.set('stockMovement.categoriesLoadFailed'),
      });
    this.loadGoods(null);
  }
  loadGoods(categoryId: number | null): void {
    this.goodsRequest?.unsubscribe();
    this.filterForm.patchValue({ goodsId: null });
    this.goods.set([]);
    this.goodsRequest = this.options
      .goodsOptions(categoryId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (rows) => this.goods.set(rows),
        error: () => this.optionsError.set('stockMovement.goodsLoadFailed'),
      });
  }
  selectLocation(info: { id: number | null } | null): void {
    this.filterForm.patchValue({ warehouseId: info?.id ?? null });
    this.search();
  }
  search(closeAdvanced = false): void {
    const value = this.filterForm.getRawValue();
    const fromDate = toApiDate(value.fromDate);
    const toDate = toApiDate(value.toDate);
    if (fromDate && toDate && fromDate > toDate) {
      this.error.set('stockMovement.invalidDateRange');
      return;
    }
    this.appliedFilter = { ...value, keyword: this.quickForm.getRawValue().keyword?.trim(), fromDate, toDate };
    if (closeAdvanced) {
      this.advancedOpen.set(false);
    }
    this.page.set(0);
    this.loadPage();
  }
  reset(): void {
    this.quickForm.reset({ keyword: '' });
    this.filterForm.reset();
    this.loadGoods(null);
    this.search();
  }
  loadPage(): void {
    this.listRequest?.unsubscribe();
    const selected = this.selected();
    this.docsRequest?.unsubscribe();
    this.docs.set([]);
    this.docsError.set('');
    this.docsLoading.set(!!selected);
    this.loading.set(true);
    this.error.set('');
    this.exportError.set('');
    this.rows.set([]);
    this.listRequest = this.service
      .search({ ...this.appliedFilter }, this.page(), this.size())
      .pipe(
        switchMap((result) => {
          const current = result.content?.find((row) => row.id === selected?.id) ?? null;
          if (!selected || current) {
            return of({ result, selected: current });
          }
          // A selected row may belong to another page. Recheck it against the
          // complete applied filter and data scope before keeping its dossier.
          return this.service.search({ ...this.appliedFilter, movementId: selected.id }, 0, 1).pipe(
            map((match) => ({ result, selected: match.content?.find((row) => row.id === selected.id) ?? null })),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loading.set(false)),
      )
      .subscribe({
        next: ({ result, selected }) => {
          this.rows.set(result.content ?? []);
          this.total.set(result.totalElements ?? 0);
          if (selected) {
            this.selectRow(selected);
          } else {
            this.clearSelection();
          }
        },
        error: (error: unknown) => {
          this.clearSelection();
          this.total.set(0);
          this.error.set(this.message(error, 'stockMovement.listLoadFailed'));
        },
      });
  }
  changePage(page: number): void {
    if (page < 0 || page >= this.pages() || this.loading()) {
      return;
    }
    this.page.set(page);
    this.loadPage();
  }
  changePagination(event: CDTNNPaginatorState): void {
    if (this.loading()) { return; }
    const sizeChanged = event.recordPerPage !== this.size();
    const page = event.currentPage - 1;
    if (!sizeChanged && page === this.page()) { return; }
    this.size.set(event.recordPerPage);
    this.page.set(sizeChanged ? 0 : page);
    this.loadPage();
  }
  selectRow(row: StockMovement): void {
    this.docsRequest?.unsubscribe();
    this.selected.set(row);
    this.docs.set([]);
    this.docsError.set('');
    this.docsLoading.set(true);
    this.docsRequest = this.service
      .documents(row.id)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.docsLoading.set(false)),
      )
      .subscribe({
        next: (docs) => this.docs.set(docs),
        error: (error: unknown) => this.docsError.set(this.message(error, 'stockMovement.documentsLoadFailed')),
      });
  }
  private clearSelection(): void {
    this.docsRequest?.unsubscribe();
    this.selected.set(null);
    this.docs.set([]);
    this.docsError.set('');
    this.docsLoading.set(false);
  }
  preview(doc: StockMovementDocument): void {
    this.dialog.openDialog(
      DocumentPrintPreviewDialogComponent,
      { source$: this.service.preview(doc.id), canDecide: false, banner: `${doc.docTypeName} · ${doc.docNo}` },
      { width: '1100px' },
    );
  }
  exportList(): void {
    this.download(this.service.export({ ...this.appliedFilter }), 'tra_cuu_lich_su_bien_dong_hang.xlsx');
  }
  exportDocuments(): void {
    const row = this.selected();
    if (!row || this.docsLoading() || this.docsError()) {
      return;
    }
    const no = row.voucherNo.replace(/[^\p{L}\p{N}_.-]+/gu, '-');
    this.download(this.service.exportDocuments(row.id), `bo-chung-tu-${no}.xlsx`);
  }
  private download(source: Observable<Blob>, filename: string): void {
    if (this.exporting()) {
      return;
    }
    this.exporting.set(true);
    this.exportError.set('');
    source
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        catchError((error: unknown) =>
          from(blobErrorMessage(error instanceof SilentHttpError ? error.response : error)).pipe(
            switchMap((message) => {
              this.exportError.set(message || 'stockMovement.exportFailed');
              return of(null);
            }),
          ),
        ),
        finalize(() => this.exporting.set(false)),
      )
      .subscribe((blob) => {
        if (blob) {
          saveAs(blob, filename);
        }
      });
  }
  displayDate(value: string | null): string {
    return formatDate(value, false) || '—';
  }
  private message(error: unknown, fallback: string): string {
    const response = (error instanceof SilentHttpError ? error.response : error) as {
      error?: { detail?: string; message?: string };
    };
    return response?.error?.detail || response?.error?.message || fallback;
  }
}
