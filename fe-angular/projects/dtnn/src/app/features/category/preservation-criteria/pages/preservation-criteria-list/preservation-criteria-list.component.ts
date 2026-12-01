import { CommonModule } from '@angular/common';
import {
    ChangeDetectionStrategy,
    Component,
    DestroyRef,
    ElementRef,
    inject,
    type OnInit,
    signal,
    type TemplateRef,
    ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { debounceTime, distinctUntilChanged } from 'rxjs';
import {
    CDTNNPaginatorModule,
    CDTNNTableModule,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmSearchInputComponent,
    CmmSelectComponent,
    CmmTextDirective,
    StatusBadgeDirective,
    type CDTNNPaginatorState,
    type ColumnDefinition,
} from '@cdtnn-core/ui';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { AP_DOMAIN_COMMON_STATUS_TYPE } from '@features/category/ap-domain/constants/ap-domain.const';
import { formatDate } from '@utils/format-date';
import {
    getDataTypeLabel,
    PRESERVATION_CRITERIA_DATA_TYPE_OPTIONS,
    PRESERVATION_CRITERIA_DOMAIN_TYPE,
    PRESERVATION_CRITERIA_MAX_LENGTH,
    PRESERVATION_CRITERIA_PAGE_SIZE_OPTIONS,
    PRESERVATION_CRITERIA_STATUS,
    PRESERVATION_CRITERIA_STATUS_OPTIONS,
} from '../../constants/preservation-criteria.const';
import { PreservationCriteriaTreeComponent } from '../../components/preservation-criteria-tree/preservation-criteria-tree.component';
import type {
    PreservationCriteria,
    PreservationCriteriaTreeNode,
    PreservationCriteriaTreePick,
} from '../../dto/preservation-criteria.dto';
import { PreservationCriteriaFacade } from '../../preservation-criteria.facade';
import { PreservationCriteriaService } from '../../services/preservation-criteria.service';
import { FilterService } from 'primeng/api';
import { setupVietnameseFilter, stripVietnameseAccents } from '@utils/vietnamese-filter.util';
import { PRESERVATION_CRITERIA_DETAIL_COLUMNS, PRESERVATION_CRITERIA_LIST_COLUMNS } from './preservation-criteria-list.const';

interface PreservationCriteriaSelectOption {
    label: string;
    value: string;
    search: string;
}

const toSelectOption = (name: string): PreservationCriteriaSelectOption => {
    const trimmed = name?.trim() ?? '';
    return {
        label: trimmed,
        value: trimmed,
        search: `${trimmed} ${stripVietnameseAccents(trimmed)}`,
    };
};

@Component({
    selector: 'dtnn-preservation-criteria-list',
    standalone: true,
    imports: [
        CmmSearchInputComponent,
        CommonModule,
        ReactiveFormsModule,
        TranslatePipe,
        CmmHeadingDirective,
        CmmSelectComponent,
        CmmButtonComponent,
        CmmTextDirective,
        CDTNNTableModule,
        CDTNNPaginatorModule,
        StatusBadgeDirective,
        RowActionsComponent,
        PreservationCriteriaTreeComponent,
    ],
    templateUrl: './preservation-criteria-list.component.html',
    styleUrl: './preservation-criteria-list.component.scss',
    changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PreservationCriteriaListComponent implements OnInit {
    readonly facade = inject(PreservationCriteriaFacade);
    private readonly fb = inject(FormBuilder);
    private readonly destroyRef = inject(DestroyRef);
    private readonly translateService = inject(TranslateService);
    private readonly service = inject(PreservationCriteriaService);
    private readonly filterService = inject(FilterService);

    @ViewChild('statusColTemplate', { static: true })
    statusColTemplate!: TemplateRef<unknown>;
    @ViewChild('dateColTemplate', { static: true })
    dateColTemplate!: TemplateRef<unknown>;
    @ViewChild('dataTypeColTemplate', { static: true })
    dataTypeColTemplate!: TemplateRef<unknown>;
    @ViewChild('actionColTemplate', { static: true })
    actionColTemplate!: TemplateRef<unknown>;
    @ViewChild('emptyDashColTemplate', { static: true })
    emptyDashColTemplate!: TemplateRef<unknown>;
    @ViewChild('codeColTemplate', { static: true })
    codeColTemplate!: TemplateRef<unknown>;

    readonly pageSizeOptions = PRESERVATION_CRITERIA_PAGE_SIZE_OPTIONS;
    /** Loại chỉ tiêu / Loại kiểm tra — danh mục dùng chung, nạp lúc mở màn. */
    readonly loaiChiTieuOptions = signal<PreservationCriteriaSelectOption[]>([]);
    readonly loaiKiemTraOptions = signal<PreservationCriteriaSelectOption[]>([]);
    readonly maxLength = PRESERVATION_CRITERIA_MAX_LENGTH;
    readonly activeStatus = PRESERVATION_CRITERIA_STATUS.ACTIVE;
    readonly dataTypeOptions = PRESERVATION_CRITERIA_DATA_TYPE_OPTIONS;
    /** Trạng thái — nạp từ `AP_DOMAIN CATSTATUS` (chi_tieu_so_bq.md); chưa nạp được thì dùng hai giá trị mặc định. */
    readonly statusOptions = signal<{ value: number; label: string }[]>(PRESERVATION_CRITERIA_STATUS_OPTIONS);

    // Options cho filter Loại hàng / Tên hàng - load động từ backend (dm-loai-hang-hoa)
    readonly loaiHangOptions = signal<PreservationCriteriaSelectOption[]>([]);
    readonly tenHangOptions = signal<PreservationCriteriaSelectOption[]>([]);
    private allTenHangOptions: PreservationCriteriaSelectOption[] = [];
    private readonly categoryNameToGoodsNames = new Map<string, string[]>();
    private readonly categoryNameToId = new Map<string, number | undefined>();

    /** Cây Loại hàng → Tên hàng bên trái; `treeSelected` luôn phản ánh Loại hàng / Tên hàng của bộ lọc nâng cao đang áp dụng. */
    readonly treeNodes = signal<PreservationCriteriaTreeNode[]>([]);
    readonly treeSelected = signal<PreservationCriteriaTreePick>({ loaiHang: null, tenHang: null });
    private initialSearchStarted = false;

    get allPlaceHolder(): string {
        return this.translateService.instant('common.all');
    }

    readonly advancedFilterVisible = signal(false);

    readonly quickForm = this.fb.group({
        keyword: [''],
    });

    readonly filterForm = this.fb.group({
        loaiHang: [null as string | null],
        tenHang: [null as string | null],
        loaiChiTieu: [null as string | null],
        loaiKiemTra: [null as string | null],
        kieuDuLieu: [null as string | null],
        trangThaiHl: [null as number | null],
    });

    columns: ColumnDefinition[][] = [];
    detailColumns: ColumnDefinition[][] = [];

    /** Bản ghi đang xem ở bảng chi tiết inline; null = ẩn bảng. */
    readonly detailRow = signal<PreservationCriteria | null>(null);
    @ViewChild('detailPanel') detailPanel?: ElementRef<HTMLElement>;

    constructor() {
        this.destroyRef.onDestroy(() => this.facade.destroy());
    }

    ngOnInit(): void {
        setupVietnameseFilter(this.filterService);
        this.detailColumns = PRESERVATION_CRITERIA_DETAIL_COLUMNS(
            this.statusColTemplate,
            this.dataTypeColTemplate,
            this.emptyDashColTemplate,
        );
        this.columns = PRESERVATION_CRITERIA_LIST_COLUMNS(
            this.statusColTemplate,
            this.dateColTemplate,
            this.dataTypeColTemplate,
            this.actionColTemplate,
            this.emptyDashColTemplate,
            this.codeColTemplate,
        );
        // Lần tìm đầu tiên do `startInitialSearch` (sau khi có cây): chọn sẵn Loại hàng đầu tiên, chỉ 1 request.
        this.loadFilterOptions();
        this.loadDomainFilterOptions();
        this.watchLoaiHangFilter();
        this.watchQuickSearchRealtime();
    }

    /** Lọc realtime khi gõ từ khoá — debounce để tránh gọi API dồn dập theo từng ký tự. */
    private watchQuickSearchRealtime(): void {
        this.quickForm.controls.keyword.valueChanges
            .pipe(
                debounceTime(300),
                distinctUntilChanged(),
                takeUntilDestroyed(this.destroyRef),
            )
            .subscribe(() => this.handleSearch());
    }

    /** Load các options cho dropdown filter Loại hàng / Tên hàng */
    private loadDomainFilterOptions(): void {
        this.service.getDomainOptions(PRESERVATION_CRITERIA_DOMAIN_TYPE.INDICATOR_TYPE).subscribe({
            next: (options) =>
                this.loaiChiTieuOptions.set(options.map((o) => ({ ...o, search: stripVietnameseAccents(o.label) }))),
            error: () => this.loaiChiTieuOptions.set([]),
        });
        this.service.getDomainOptions(PRESERVATION_CRITERIA_DOMAIN_TYPE.CHECK_TYPE).subscribe({
            next: (options) =>
                this.loaiKiemTraOptions.set(options.map((o) => ({ ...o, search: stripVietnameseAccents(o.label) }))),
            error: () => this.loaiKiemTraOptions.set([]),
        });
        this.service.getDomainOptions(AP_DOMAIN_COMMON_STATUS_TYPE).subscribe({
            next: (options) => {
                const statuses = options
                    .map((o) => ({ value: Number(o.value), label: o.label }))
                    .filter((o) => Number.isFinite(o.value));
                if (statuses.length > 0) {
                    this.statusOptions.set(statuses);
                }
            },
            error: () => this.statusOptions.set(PRESERVATION_CRITERIA_STATUS_OPTIONS),
        });
    }

    private loadFilterOptions(): void {
        this.service
            .getGoodsTree()
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: (tree) => {
                    const activeCategories = (tree ?? []).filter((c) => c.status === 1 || c.status == null);
                    this.categoryNameToGoodsNames.clear();
                    this.categoryNameToId.clear();

                    const allGoodsNamesSet = new Set<string>();

                    for (const cat of activeCategories) {
                        const catName = cat.name?.trim();
                        if (!catName) {
                            continue;
                        }
                        // Trùng tên loại hàng (vd 2 loại "Muối" cùng Hiệu lực): không có id duy nhất ⇒ để undefined, BE tra theo tên và gộp hàng của mọi loại cùng tên
                        this.categoryNameToId.set(catName, this.categoryNameToId.has(catName) ? undefined : cat.id);

                        const goodsList = (cat.goodsList ?? [])
                            .filter((g) => g.status === 1 || g.status == null)
                            .map((g) => g.name?.trim())
                            .filter((name): name is string => Boolean(name));

                        const distinctGoods = Array.from(new Set([...(this.categoryNameToGoodsNames.get(catName) ?? []), ...goodsList]));
                        this.categoryNameToGoodsNames.set(catName, distinctGoods);
                        distinctGoods.forEach((name) => {
                            allGoodsNamesSet.add(name);
                        });
                    }

                    if (this.loaiHangOptions().length === 0) {
                        const catOptions = activeCategories
                            .map((c) => c.name?.trim())
                            .filter((name): name is string => Boolean(name))
                            .filter((name, index, all) => all.indexOf(name) === index)
                            .map(toSelectOption);
                        this.loaiHangOptions.set(catOptions);
                    }

                    if (this.allTenHangOptions.length === 0 && allGoodsNamesSet.size > 0) {
                        this.allTenHangOptions = Array.from(allGoodsNamesSet).map(toSelectOption);
                        if (!this.filterForm.controls.loaiHang.value) {
                            this.tenHangOptions.set(this.allTenHangOptions);
                        }
                    }

                    const currentLoaiHang = this.filterForm.controls.loaiHang.value;
                    if (currentLoaiHang) {
                        this.updateTenHangOptionsByLoaiHang(currentLoaiHang);
                    }

                    // Cây: 2 cấp Loại hàng → Tên hàng, đúng thứ tự BE trả về, Loại hàng trùng tên đã gộp.
                    const nodes = Array.from(this.categoryNameToGoodsNames, ([name, goods]) => ({ name, goods }));
                    this.treeNodes.set(nodes);
                    this.startInitialSearch(nodes);
                },
                error: () => {
                    // Không tải được cây hàng hóa: vẫn phải nạp danh sách (không lọc), cây để trống.
                    this.startInitialSearch([]);
                },
            });

        this.service
            .getLoaiHangOptions()
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: (names) => {
                    if (names && names.length > 0) {
                        this.loaiHangOptions.set(names.map(toSelectOption));
                    }
                },
                error: () => {
                    if (this.loaiHangOptions().length === 0) {
                        this.loaiHangOptions.set([]);
                    }
                },
            });

        this.service
            .getTenHangOptions()
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: (names) => {
                    const options = (names ?? []).map(toSelectOption);
                    this.allTenHangOptions = options;
                    if (!this.filterForm.controls.loaiHang.value) {
                        this.tenHangOptions.set(options);
                    }
                },
                error: () => {
                    if (this.allTenHangOptions.length === 0) {
                        this.tenHangOptions.set([]);
                    }
                },
            });
    }

    /** Lắng nghe thay đổi của loại hàng để cập nhật danh sách tên hàng tương ứng */
    private watchLoaiHangFilter(): void {
        this.filterForm.controls.loaiHang.valueChanges
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe((loaiHang) => {
                this.updateTenHangOptionsByLoaiHang(loaiHang);
            });
    }

    private updateTenHangOptionsByLoaiHang(loaiHang: string | null): void {
        const currentTenHang = this.filterForm.controls.tenHang.value;

        if (!loaiHang) {
            this.tenHangOptions.set(this.allTenHangOptions);
            return;
        }

        const trimmedLoaiHang = loaiHang.trim();
        const categoryId = this.categoryNameToId.get(trimmedLoaiHang);

        const cachedGoodsNames = this.categoryNameToGoodsNames.get(trimmedLoaiHang);
        if (cachedGoodsNames) {
            const mappedOptions = cachedGoodsNames.map(toSelectOption);
            this.tenHangOptions.set(mappedOptions);
            if (currentTenHang && !mappedOptions.some((opt) => opt.value === currentTenHang)) {
                this.filterForm.controls.tenHang.setValue(null);
            }
        }

        this.service
            .getTenHangOptions(categoryId, trimmedLoaiHang)
            .pipe(takeUntilDestroyed(this.destroyRef))
            .subscribe({
                next: (names) => {
                    const serverOptions = (names ?? []).map(toSelectOption);
                    this.tenHangOptions.set(serverOptions);
                    this.categoryNameToGoodsNames.set(trimmedLoaiHang, serverOptions.map((o) => o.value));

                    const latestTenHang = this.filterForm.controls.tenHang.value;
                    if (latestTenHang && !serverOptions.some((opt) => opt.value === latestTenHang)) {
                        this.filterForm.controls.tenHang.setValue(null);
                    }
                },
                error: () => {
                    if (!cachedGoodsNames) {
                        this.tenHangOptions.set([]);
                        this.filterForm.controls.tenHang.setValue(null);
                    }
                },
            });
    }

    toggleAdvancedFilter(): void {
        this.advancedFilterVisible.update((visible) => !visible);
    }

    /** Click / focus vào ô tìm nhanh: tự động đóng bộ lọc nâng cao nếu đang mở */
    handleQuickSearchClick(): void {
        if (this.advancedFilterVisible()) {
            this.advancedFilterVisible.set(false);
        }
    }

    handleSearch(): void {
        const filter = this.filterForm.getRawValue();
        this.facade.search({
            ...this.quickForm.getRawValue(),
            ...filter,
        });
        this.treeSelected.set({ loaiHang: filter.loaiHang, tenHang: filter.tenHang });
    }

    /** Bấm nhãn ở cây ⇒ điền Loại hàng / Tên hàng vào bộ lọc nâng cao và tìm ngay (chi_tieu_so_bq.md). */
    onTreePick(pick: PreservationCriteriaTreePick): void {
        // Tách 2 lần patch: đổi Loại hàng kích hoạt `watchLoaiHangFilter`, có thể xóa Tên hàng không thuộc loại cũ.
        this.filterForm.patchValue({ loaiHang: pick.loaiHang });
        this.filterForm.patchValue({ tenHang: pick.tenHang });
        this.handleSearch();
    }

    /** Vào màn: tự chọn Loại hàng ĐẦU TIÊN của cây (không có "Tất cả loại hàng"); cây rỗng/lỗi thì nạp không lọc. */
    private startInitialSearch(nodes: PreservationCriteriaTreeNode[]): void {
        if (this.initialSearchStarted) {
            return;
        }
        this.initialSearchStarted = true;
        if (nodes.length > 0) {
            this.onTreePick({ loaiHang: nodes[0].name, tenHang: null });
        } else {
            this.facade.init();
        }
    }

    /**
     * Nút "Tìm kiếm" trong khối lọc nâng cao — **giữ khối mở** sau khi tìm.
     *
     * ⚠ Cố ý LỆCH prototype: `btnAdvSearch` bên đó gọi `onSearch()` rồi `setAdvOpen(false)`
     * (`shared/list-page-common.js` §`initAdvFilterAndTabs`). Thu khối lại làm người dùng không
     * còn thấy điều kiện vừa nhập trong khi lưới đã lọc theo chúng — phải bấm mở lại mới biết
     * đang lọc gì. hanx báo là lỗi 14/09; muốn thu thì bấm "Ẩn lọc nâng cao".
     */
    handleAdvancedSearch(): void {
        this.handleSearch();
    }

    handleReset(): void {
        // Làm mới chỉ xóa điều kiện lọc nâng cao, GIỮ ô tìm nhanh (chi_tieu_so_bq.md)
        const keyword = this.quickForm.getRawValue().keyword;
        this.filterForm.reset({
            loaiHang: null,
            tenHang: null,
            loaiChiTieu: null,
            loaiKiemTra: null,
            kieuDuLieu: null,
            trangThaiHl: null,
        });
        this.tenHangOptions.set(this.allTenHangOptions);
        this.treeSelected.set({ loaiHang: null, tenHang: null });
        this.facade.resetFilter({ keyword });
    }

    handlePageChange(event: CDTNNPaginatorState): void {
        this.facade.changePage(event);
    }

    handleAdd(): void {
        this.hideDetail();
        this.facade.openFormDialog('add');
    }

    handleImport(): void {
        this.facade.openImportDialog();
    }

    handleExport(): void {
        this.facade.exportToExcel();
    }

    /** Xem: không mở popup — hiện bảng "Chi tiết công việc bảo quản" ngay dưới danh sách và cuộn tới (chi_tieu_so_bq.md). */
    handleView(row: PreservationCriteria): void {
        this.detailRow.set(row);
        setTimeout(() => this.detailPanel?.nativeElement.scrollIntoView({ behavior: 'smooth', block: 'nearest' }));
    }

    hideDetail(): void {
        this.detailRow.set(null);
    }

    handleEdit(row: PreservationCriteria): void {
        this.hideDetail();
        this.facade.openFormDialog('edit', row);
    }

    handleDelete(row: PreservationCriteria): void {
        this.hideDetail();
        this.facade.confirmDelete(row);
    }

    /** Cột Ngày cập nhật: `dd/MM/yyyy HH:mm:ss` (chi_tieu_so_bq.md — thời điểm Lưu). */
    displayDate(value?: string | null): string {
        return formatDate(value, true);
    }

    /** Nhãn hiển thị của Kiểu dữ liệu */
    displayDataType(value?: string | null): string {
        return getDataTypeLabel(value);
    }
}
