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
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import {
  CDTNNPaginatorModule,
  type CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmCardComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  type ColumnDefinition,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate, toApiDate } from '@utils/format-date';
import { DatePicker } from 'primeng/datepicker';
import { debounceTime, distinctUntilChanged, merge, startWith } from 'rxjs';
import {
  DOCUMENT_MANAGEMENT_EXEC_STATUS_META,
  DOCUMENT_MANAGEMENT_MAX_LENGTH,
  DOCUMENT_MANAGEMENT_PAGE_SIZE_OPTIONS,
  type DocumentManagementBadge,
  NHAP_XUAT,
  type NhapXuat,
  type TrangThaiThucHien,
} from '../../constants/document-management.const';
import { DocumentManagementFacade } from '../../document-management.facade';
import type { DocumentManagement, DocumentManagementSearchCriteria } from '../../dto/document-management.dto';
import {
  canEditDocumentManagement,
  documentNoOf,
  lyDoOf,
  statusBadgeOf,
  statusLabelKeyOf,
} from '../../utils/document-management.util';
import { NHAP_XUAT_ITEMS, TRANG_THAI_ITEMS, translatedOptions } from '../../utils/document-management-options.util';
import { DOCUMENT_MANAGEMENT_LIST_COLUMNS } from './document-management-list.const';

/**
 * **Danh sách văn bản** — bố cục theo prototype `Van-ban/Danh-sach-van-ban/index.html`: tìm nhanh (Số văn bản · Trích yếu),
 * lọc nâng cao, thanh công cụ *Xuất danh sách* · *Thêm mới*. Gộp quyết định/công văn nhập (`QDNH`) và xuất (`QDXH`).
 * Thao tác trên dòng: Xem; Dự thảo chưa thực hiện thêm Sửa · Xóa. Gửi duyệt, In, Xuất PDF nằm trong form (chế độ Xem).
 */
@Component({
  selector: 'dtnn-document-management-list',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmButtonComponent,
    CmmCardComponent,
    CmmInputText,
    CmmSearchInputComponent,
    CmmSelectComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    RowActionsComponent,
    DatePicker,
  ],
  templateUrl: './document-management-list.component.html',
  styleUrl: './document-management-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocumentManagementListComponent implements OnInit {
  readonly facade = inject(DocumentManagementFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);

  @ViewChild('nhapXuatColTemplate', { static: true }) nhapXuatColTemplate!: TemplateRef<unknown>;
  @ViewChild('loaiHangColTemplate', { static: true }) loaiHangColTemplate!: TemplateRef<unknown>;
  @ViewChild('hinhThucColTemplate', { static: true }) hinhThucColTemplate!: TemplateRef<unknown>;
  @ViewChild('documentNoColTemplate', { static: true }) documentNoColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('execStatusColTemplate', { static: true }) execStatusColTemplate!: TemplateRef<unknown>;
  @ViewChild('lyDoColTemplate', { static: true }) lyDoColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = DOCUMENT_MANAGEMENT_PAGE_SIZE_OPTIONS;
  readonly maxLength = DOCUMENT_MANAGEMENT_MAX_LENGTH;
  readonly loaiHangOptions = this.facade.loaiHangOptions;
  readonly nhapXuatOptions = translatedOptions(this.translate, NHAP_XUAT_ITEMS);
  private readonly fixedTrangThaiOptions = translatedOptions(this.translate, TRANG_THAI_ITEMS);
  /** 5 trạng thái cố định + các trạng thái khác của danh mục (Hết hiệu lực). */
  readonly trangThaiOptions = computed(() => {
    const fixed = this.fixedTrangThaiOptions();
    const known = new Set(fixed.map((o) => o.value));
    const extra = Object.entries(this.facade.statusNames())
      .filter(([code]) => !known.has(code))
      .map(([value, label]) => ({ value, label }));
    return [...fixed, ...extra];
  });
  readonly nhapXuat = NHAP_XUAT;

  readonly advancedFilterVisible = signal(false);

  readonly quickForm = this.fb.group({ keyword: [''] });

  readonly filterForm = this.fb.group({
    nhapXuat: [null as NhapXuat | null],
    loaiHang: [null as string | null],
    hinhThuc: [null as string | null],
    documentNo: [''],
    ngayTu: [null as Date | null],
    ngayDen: [null as Date | null],
    donViBanHanh: [null as string | null],
    trangThai: [null as string | null],
  });

  /** Hình thức đổi theo Nhập/Xuất và Loại hàng; để trống thì gộp các bộ phù hợp. */
  private readonly selectedNhapXuat = toSignal(
    this.filterForm.controls.nhapXuat.valueChanges.pipe(startWith(this.filterForm.controls.nhapXuat.value)),
    { initialValue: null },
  );
  private readonly selectedLoaiHang = toSignal(
    this.filterForm.controls.loaiHang.valueChanges.pipe(startWith(this.filterForm.controls.loaiHang.value)),
    { initialValue: null },
  );
  readonly hinhThucFilterOptions = computed(() =>
    this.facade.hinhThucOptions(this.selectedNhapXuat(), this.selectedLoaiHang()),
  );

  private readonly allLabel = toSignal(this.translate.stream('common.all'), { initialValue: '' });
  readonly allPlaceholder = computed(() => this.allLabel() as string);

  columns: ColumnDefinition[][] = [];
  private lastKeyword = '';

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  ngOnInit(): void {
    this.columns = DOCUMENT_MANAGEMENT_LIST_COLUMNS({
      nhapXuat: this.nhapXuatColTemplate,
      loaiHang: this.loaiHangColTemplate,
      hinhThuc: this.hinhThucColTemplate,
      documentNo: this.documentNoColTemplate,
      date: this.dateColTemplate,
      status: this.statusColTemplate,
      execStatus: this.execStatusColTemplate,
      lyDo: this.lyDoColTemplate,
      action: this.actionColTemplate,
    });
    this.facade.init();
    this.setupRealtimeSearch();
    this.keepHinhThucValid();
  }

  /** Tìm nhanh realtime (debounce 300ms). */
  private setupRealtimeSearch(): void {
    this.quickForm.controls.keyword.valueChanges
      .pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe((value) => {
        if ((value ?? '').trim() !== this.lastKeyword.trim()) {
          this.handleSearch();
        }
      });
  }

  /** Đổi Nhập/Xuất hoặc Loại hàng: giữ Hình thức đang chọn nếu còn hợp lệ, ngược lại bỏ chọn. */
  private keepHinhThucValid(): void {
    merge(this.filterForm.controls.nhapXuat.valueChanges, this.filterForm.controls.loaiHang.valueChanges)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        const current = this.filterForm.controls.hinhThuc.value;
        const options = this.facade.hinhThucOptions(
          this.filterForm.controls.nhapXuat.value,
          this.filterForm.controls.loaiHang.value,
        );
        // Danh sách rỗng = chưa nạp xong, không xoá nhầm lựa chọn
        if (current && options.length && !options.some((o) => o.value === current)) {
          this.filterForm.controls.hinhThuc.setValue(null);
        }
      });
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((v) => !v);
  }

  /** Click / focus ô tìm nhanh: tự đóng khối lọc nâng cao (quy định chung MPI #19). */
  handleQuickSearchClick(): void {
    if (this.advancedFilterVisible()) {
      this.advancedFilterVisible.set(false);
    }
  }

  handleSearch(): void {
    this.lastKeyword = this.quickForm.getRawValue().keyword ?? '';
    this.facade.search(this.buildCriteria());
  }

  handleReset(): void {
    this.lastKeyword = '';
    this.quickForm.reset({ keyword: '' });
    this.filterForm.reset({
      nhapXuat: null,
      loaiHang: null,
      hinhThuc: null,
      documentNo: '',
      ngayTu: null,
      ngayDen: null,
      donViBanHanh: null,
      trangThai: null,
    });
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    this.router.navigate(['/document-management', 'new']);
  }

  handleExport(): void {
    this.facade.exportList();
  }

  handleView(row: DocumentManagement): void {
    this.router.navigate(['/document-management', row.id]);
  }

  handleEdit(row: DocumentManagement): void {
    this.router.navigate(['/document-management', row.id, 'edit']);
  }

  handleDelete(row: DocumentManagement): void {
    this.facade.confirmDelete(row);
  }

  canEdit(row: DocumentManagement): boolean {
    return canEditDocumentManagement(row);
  }

  // `let-value` của ô bảng là `any` — tra bảng meta qua hàm có kiểu để qua được `noImplicitAny`.
  statusBadge(value: string): DocumentManagementBadge {
    return statusBadgeOf(value);
  }

  /** Mã cố định → khoá i18n (để `translate` dịch); mã khác (Hết hiệu lực) → tên danh mục, ngx-translate trả nguyên chuỗi khi không phải khoá. */
  statusLabelKey(value: string): string {
    return statusLabelKeyOf(value) ?? this.facade.statusNames()[value] ?? value;
  }

  execBadge(value: TrangThaiThucHien): DocumentManagementBadge {
    return DOCUMENT_MANAGEMENT_EXEC_STATUS_META[value].badge;
  }

  execLabelKey(value: TrangThaiThucHien): string {
    return DOCUMENT_MANAGEMENT_EXEC_STATUS_META[value].labelKey;
  }

  documentNo(row: DocumentManagement): string {
    return documentNoOf(row);
  }

  lyDo(row: DocumentManagement): string {
    return lyDoOf(row);
  }

  displayDate(value?: string | null): string {
    return formatDate(value, false);
  }

  private buildCriteria(): DocumentManagementSearchCriteria {
    const f = this.filterForm.getRawValue();
    return {
      keyword: this.quickForm.getRawValue().keyword ?? '',
      nhapXuat: f.nhapXuat,
      loaiHang: f.loaiHang,
      hinhThuc: f.hinhThuc,
      documentNo: f.documentNo ?? '',
      ngayTu: toApiDate(f.ngayTu),
      ngayDen: toApiDate(f.ngayDen),
      donViBanHanh: f.donViBanHanh,
      trangThai: f.trangThai,
    };
  }
}
