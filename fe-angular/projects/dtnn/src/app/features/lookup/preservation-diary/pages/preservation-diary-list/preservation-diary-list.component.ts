import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  type OnInit,
  signal,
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
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmMessageComponent,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  CmmTreeComponent,
  type ColumnDefinition,
  StatusBadgeDirective,
  type StatusType,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate, toApiDate } from '@utils/format-date';
import type { TreeNode } from 'primeng/api';
import type { TreeNodeSelectEvent, TreeNodeUnSelectEvent } from 'primeng/tree';
import {
  approvalBadgeStatus,
  getApprovalStatusLabel,
  QUALITY_PAGE_SIZE_OPTIONS,
} from '../../../../quality/shared/constants/quality-common.const';
import type { QualityOption } from '../../../../quality/shared/dto/quality-common.dto';
import { QualityOptionService, type WarehouseTreeNode } from '../../../../quality/shared/services/quality-option.service';
import { INSPECTION_KIND_ORDER } from '../../constants/preservation-diary.const';

const WAREHOUSE_LEVEL_ICON: Record<string, string> = {
  DEPT: 'pi pi-sitemap',
  BRANCH: 'pi pi-building',
  SITE: 'pi pi-map-marker',
  BUILDING: 'pi pi-home',
  COMPARTMENT: 'pi pi-th-large',
  LOT: 'pi pi-box',
};
import type { PreservationDocHistory, PreservationLotRecord } from '../../dto/preservation-diary.dto';
import { PreservationDiaryFacade } from '../../preservation-diary.facade';
import {
  PRESERVATION_HISTORY_COLUMNS,
  PRESERVATION_LOT_LIST_COLUMNS,
  type PreservationLotColumnTemplates,
} from './preservation-diary-list.const';

@Component({
  selector: 'dtnn-preservation-diary-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmTextDirective,
    CmmButtonComponent,
    CmmSearchInputComponent,
    CmmSelectComponent,
    CmmDatepickerComponent,
    CmmTreeComponent,
    CmmMessageComponent,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
  ],
  templateUrl: './preservation-diary-list.component.html',
  styleUrl: './preservation-diary-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PreservationDiaryListComponent implements OnInit {
  readonly facade = inject(PreservationDiaryFacade);
  private readonly fb = inject(FormBuilder);
  private readonly optionService = inject(QualityOptionService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('textColTemplate', { static: true }) textColTemplate!: TemplateRef<unknown>;
  @ViewChild('qtyColTemplate', { static: true }) qtyColTemplate!: TemplateRef<unknown>;
  @ViewChild('importDateColTemplate', { static: true }) importDateColTemplate!: TemplateRef<unknown>;
  @ViewChild('docCountColTemplate', { static: true }) docCountColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = QUALITY_PAGE_SIZE_OPTIONS;
  readonly advancedFilterVisible = signal(false);

  // Dropdown options
  readonly warehouseRoots = signal<WarehouseTreeNode[]>([]);
  readonly goodsCategoryOptions = signal<QualityOption<number>[]>([]);
  readonly goodsNameOptions = signal<QualityOption<string>[]>([]);
  readonly inspectionKindOptions = signal<QualityOption<string>[]>([]);
  readonly docTypeOptions = signal<QualityOption<string>[]>([]);

  readonly selectedLocationPath = signal<string>('');
  readonly selectedLocationLevel = signal<string>('');

  columns: ColumnDefinition[][] = [];
  readonly historyColumns: ColumnDefinition[][] = PRESERVATION_HISTORY_COLUMNS;
  selectedRows: PreservationLotRecord[] = [];

  readonly selectedTreeNode = signal<TreeNode<WarehouseTreeNode> | null>(null);

  readonly warehouseTreeNodes = computed<TreeNode<WarehouseTreeNode>[]>(() => {
    const toTreeNode = (node: WarehouseTreeNode, parentPath = ''): TreeNode<WarehouseTreeNode> => {
      const currentPath = parentPath ? `${parentPath} / ${node.name}` : node.name;
      const children = (node.children ?? []).map((c) => toTreeNode(c, currentPath));
      const label =
        node.code && (node.whLevel === 'SITE' || node.whLevel === 'BRANCH')
          ? `${node.code} - ${node.name}`
          : node.name;
      return {
        key: String(node.id),
        data: { ...node, path: currentPath } as unknown as WarehouseTreeNode,
        label,
        icon: WAREHOUSE_LEVEL_ICON[node.whLevel] ?? 'pi pi-folder',
        children,
        leaf: children.length === 0,
      };
    };
    const tree = this.warehouseRoots().map((r) => toTreeNode(r));
    if (tree.length > 0) {
      tree[0].expanded = true;
    }
    return tree;
  });

  readonly quickForm = this.fb.group({
    keyword: [''],
  });

  readonly filterForm = this.fb.group({
    locationId: [null as number | null],
    goodsCategoryId: [null as number | null],
    goodsName: [null as string | null],
    inspectionKind: [null as string | null],
    docType: [null as string | null],
    fromDate: [null as Date | null],
    toDate: [null as Date | null],
  });

  get allPlaceholder(): string {
    return this.translate.instant('common.all');
  }

  readonly highlightSelected = (row: PreservationLotRecord): boolean => row.id === this.facade.selectedLot()?.id;

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  ngOnInit(): void {
    const templates: PreservationLotColumnTemplates = {
      text: this.textColTemplate,
      qty: this.qtyColTemplate,
      importDate: this.importDateColTemplate,
      docCount: this.docCountColTemplate,
      action: this.actionColTemplate,
    };
    this.columns = PRESERVATION_LOT_LIST_COLUMNS(templates);

    this.loadFilterOptions();
    this.facade.init();
  }

  private loadFilterOptions(): void {
    // 1. Cây đơn vị / vị trí lưu kho
    this.optionService
      .warehouseTree()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((roots) => {
        this.warehouseRoots.set(roots);
      });

    // 2. Loại hàng
    this.optionService
      .goodsCategories()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((cats) => {
        this.goodsCategoryOptions.set(cats);
      });

    // 3. Tên hàng hóa
    this.optionService
      .goodsNames()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((names) => {
        this.goodsNameOptions.set(names);
      });

    // 4. Loại kiểm tra (hợp INSPECTION_KIND_LT và INSPECTION_KIND_VT từ AP_DOMAIN)
    this.optionService
      .inspectionKinds([])
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((kinds) => {
        const sorted = [...kinds].sort((a, b) => {
          const orderA = INSPECTION_KIND_ORDER[a.value] ?? INSPECTION_KIND_ORDER[a.label] ?? 999;
          const orderB = INSPECTION_KIND_ORDER[b.value] ?? INSPECTION_KIND_ORDER[b.label] ?? 999;
          return orderA - orderB;
        });
        this.inspectionKindOptions.set(sorted);
      });

    // 5. Loại biên bản/phiếu (DOC_TYPE từ Danh mục chứng từ)
    this.optionService
      .docTypes()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((types) => {
        this.docTypeOptions.set(types);
      });
  }

  handleTreeNodeSelect(event: TreeNodeSelectEvent): void {
    const node = event.node as TreeNode<WarehouseTreeNode>;
    this.selectedTreeNode.set(node);
    const data = node?.data;
    if (data) {
      this.filterForm.patchValue({ locationId: data.id });
      this.selectedLocationLevel.set(data.whLevel ?? '');
      const path = (data as { path?: string }).path ?? node.label ?? '';
      this.selectedLocationPath.set(path);
    } else {
      this.filterForm.patchValue({ locationId: null });
      this.selectedLocationLevel.set('');
      this.selectedLocationPath.set('');
    }
    this.handleAdvancedSearch();
  }

  handleTreeNodeUnselect(_event: TreeNodeUnSelectEvent): void {
    this.selectedTreeNode.set(null);
    this.filterForm.patchValue({ locationId: null });
    this.selectedLocationLevel.set('');
    this.selectedLocationPath.set('');
    this.handleAdvancedSearch();
  }

  handleGoodsCategoryChange(categoryId: number | null): void {
    this.filterForm.patchValue({ goodsName: null });
    this.optionService
      .goodsNames(categoryId)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((names) => {
        this.goodsNameOptions.set(names);
      });
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((v) => !v);
  }

  handleSearch(): void {
    const rawFilter = this.filterForm.getRawValue();
    const criteria = {
      quickKeyword: this.quickForm.getRawValue().keyword ?? '',
      locationId: rawFilter.locationId,
      locationLevel: this.selectedLocationLevel(),
      locationPath: this.selectedLocationPath(),
      goodsCategoryId: rawFilter.goodsCategoryId,
      goodsName: rawFilter.goodsName || undefined,
      inspectionKind: rawFilter.inspectionKind || undefined,
      docType: rawFilter.docType || undefined,
      fromDate: toApiDate(rawFilter.fromDate),
      toDate: toApiDate(rawFilter.toDate),
    };

    this.facade.search(criteria);
  }

  handleAdvancedSearch(): void {
    this.handleSearch();
  }

  handleReset(): void {
    this.quickForm.reset({ keyword: '' });
    this.filterForm.reset({
      locationId: null,
      goodsCategoryId: null,
      goodsName: null,
      inspectionKind: null,
      docType: null,
      fromDate: null,
      toDate: null,
    });
    this.selectedTreeNode.set(null);
    this.selectedLocationPath.set('');
    this.selectedLocationLevel.set('');
    this.handleGoodsCategoryChange(null);
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleRowClick(row: Record<string, unknown>): void {
    this.facade.selectLot(row as unknown as PreservationLotRecord);
  }

  handleViewBook(event: Event, row: PreservationLotRecord): void {
    event?.stopPropagation();
    this.facade.openPreservationBookModal(row);
  }

  handleViewDoc(doc: PreservationDocHistory): void {
    const lot = this.facade.selectedLot();
    if (lot) {
      this.facade.openDocPreviewModal(doc, lot);
    }
  }

  handleExport(): void {
    this.facade.exportExcel();
  }

  handleExportPdf(): void {
    this.facade.exportPdf();
  }

  /**
   * Định dạng số lượng kèm đơn vị tính theo chuẩn nghiệp vụ tra-cuu-nhat-ky-bao-quan.md:139:
   * Nếu không có số lượng (null/undefined/NaN) -> trả về '—', TUYỆT ĐỐI KHÔNG fallback về 0 hay 0kg.
   * Nếu có đơn vị tính thì nối thêm ' ' + uom, KHÔNG gán cứng 'kg' hay 'tấn'.
   */
  formatQuantity(qty?: number | null, uom?: string | null): string {
    if (qty === null || qty === undefined || Number.isNaN(qty) || qty <= 0) {
      return '—';
    }
    const formatted = new Intl.NumberFormat('vi-VN').format(qty);
    const unit = (uom ?? '').trim();
    return unit ? `${formatted} ${unit}` : formatted;
  }

  formatDisplayDate(val?: string | null): string {
    return formatDate(val, false) || '—';
  }

  statusBadgeType(val?: string | null): StatusType {
    return approvalBadgeStatus(val);
  }

  statusLabel(val?: string | null): string {
    if (!val || val === '-' || val === '—') {
      return '-';
    }
    return getApprovalStatusLabel(val);
  }

  /**
   * Gom nhóm danh sách chứng từ theo Loại kiểm tra.
   * Dòng đầu tiên của nhóm thì in tên Loại kiểm tra, các dòng sau để trống.
   * Nếu chứng từ không có Loại kiểm tra (rỗng) thì để trống ô đó, không tạo nhóm.
   */
  isFirstOfGroup(docs: PreservationDocHistory[], index: number): boolean {
    if (!docs[index]?.inspectionKind) {
      return false;
    }
    if (index === 0) {
      return true;
    }
    return docs[index].inspectionKind !== docs[index - 1]?.inspectionKind;
  }
}
