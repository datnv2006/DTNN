import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  OnInit,
  signal,
  TemplateRef,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, FormsModule, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmCardComponent,
  CmmDatepickerComponent,
  CmmDividerComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmMessageComponent,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  ColumnDefinition,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TranslatePipe } from '@ngx-translate/core';
import { toApiDate } from '@utils/format-date';
import { trimStringControls } from '@utils/trim-string-controls';
import { debounceTime, Subject } from 'rxjs';
import { INSPECTION_ORG_PAGE_SIZE_OPTIONS } from '../../constants/inspection-org.const';
import { InspectionOrgDto, InspectionOrgSearchParams } from '../../dto/inspection-org.dto';
import { InspectionOrgFacade } from '../../inspection-org.facade';
import { wardsOfProvince } from '../../utils/inspection-org-address.util';
import { INSPECTION_ORG_LIST_COLUMNS } from './inspection-org-list.const';

/** Giá trị rỗng ban đầu của Lọc nâng cao; `null` = option "Tất cả" của cmm-select. */
const EMPTY_FILTER = {
  shortName: '',
  orgType: null as string | null,
  representative: '',
  representativeIdNo: '',
  province: null as string | null,
  ward: null as string | null,
  registrationNo: '',
  phone: '',
  email: '',
  registrationEffectiveFrom: null as Date | null,
  registrationEffectiveTo: null as Date | null,
  registrationExpiryFrom: null as Date | null,
  registrationExpiryTo: null as Date | null,
  foundedFrom: null as Date | null,
  foundedTo: null as Date | null,
  updatedFrom: null as Date | null,
  updatedTo: null as Date | null,
  updatedBy: '',
  status: null as number | null,
};

@Component({
  selector: 'cdtnn-inspection-org-list',
  standalone: true,
  imports: [
    CommonModule,
    CmmSearchInputComponent,
    FormsModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmInputText,
    CmmSelectComponent,
    CmmDatepickerComponent,
    CmmCardComponent,
    CmmDividerComponent,
    CmmMessageComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CmmHeadingDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    RowActionsComponent,
    StatusBadgeDirective,
  ],
  templateUrl: './inspection-org-list.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class InspectionOrgListComponent implements OnInit {
  readonly facade = inject(InspectionOrgFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);

  @ViewChild('codeColTemplate', { static: true }) codeColTemplate!: TemplateRef<unknown>;
  @ViewChild('textColTemplate', { static: true }) textColTemplate!: TemplateRef<unknown>;
  @ViewChild('orgTypeColTemplate', { static: true }) orgTypeColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = INSPECTION_ORG_PAGE_SIZE_OPTIONS;

  /** 4 trường lọc theo khoảng ngày (Từ ngày – Đến ngày); khớp thứ tự trong doc §3.1. */
  readonly dateRanges = [
    {
      key: 'effective',
      labelKey: 'inspectionOrg.field.registrationEffectiveDate',
      from: 'registrationEffectiveFrom',
      to: 'registrationEffectiveTo',
    },
    {
      key: 'expiry',
      labelKey: 'inspectionOrg.field.registrationExpiryDate',
      from: 'registrationExpiryFrom',
      to: 'registrationExpiryTo',
    },
    { key: 'founded', labelKey: 'inspectionOrg.field.foundedDate', from: 'foundedFrom', to: 'foundedTo' },
    { key: 'updated', labelKey: 'inspectionOrg.field.updatedAt', from: 'updatedFrom', to: 'updatedTo' },
  ] as const;

  quickSearchText = signal('');
  isAdvFilterOpen = signal(false);

  readonly filterForm = this.fb.group({ ...EMPTY_FILTER });

  /** Tỉnh đang chọn trong bộ lọc — nguồn để lọc danh sách Phường/Xã. */
  private readonly selectedProvince = signal<string | null>(null);

  /** Chưa chọn tỉnh thì ô Phường/Xã của bộ lọc liệt kê mọi phường/xã; chọn tỉnh thì chỉ phường/xã của tỉnh đó. */
  readonly wardFilterOptions = computed(() =>
    wardsOfProvince(this.selectedProvince(), this.facade.provinceOptions(), this.facade.wardOptions(), true),
  );

  columns: ColumnDefinition[][] = [];
  private readonly searchSubject = new Subject<string>();

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
    this.searchSubject.pipe(debounceTime(300), takeUntilDestroyed()).subscribe(() => this.executeSearch());

    this.filterForm.controls.province.valueChanges.pipe(takeUntilDestroyed()).subscribe((province) => {
      this.selectedProvince.set(province);
      // Đổi tỉnh: phường/xã đã chọn không còn thuộc tỉnh mới thì bỏ chọn.
      const ward = this.filterForm.controls.ward.value;
      if (ward && !this.wardFilterOptions().some((w) => w.value === ward)) {
        this.filterForm.controls.ward.setValue(null);
      }
    });
  }

  ngOnInit(): void {
    this.columns = INSPECTION_ORG_LIST_COLUMNS({
      code: this.codeColTemplate,
      text: this.textColTemplate,
      orgType: this.orgTypeColTemplate,
      date: this.dateColTemplate,
      status: this.statusColTemplate,
      action: this.actionColTemplate,
    });
    this.facade.init();
  }

  toggleAdvFilter(): void {
    this.isAdvFilterOpen.set(!this.isAdvFilterOpen());
  }

  handleQuickSearchChange(val: string): void {
    this.quickSearchText.set(val);
    this.searchSubject.next(val);
  }

  /** Focus vào ô tìm nhanh thì đóng Lọc nâng cao (giá trị đã nhập vẫn giữ và vẫn áp dụng) — như prototype. */
  handleQuickSearchFocus(): void {
    this.isAdvFilterOpen.set(false);
  }

  /**
   * Bấm Tìm kiếm / Enter — trim và **ghi ngược** lên ô để người dùng thấy đúng điều kiện đang lọc.
   * Luồng gõ phím (debounce) chỉ trim giá trị gửi đi trong `executeSearch()`, KHÔNG ghi ngược:
   * đang gõ `"abc "` mà ô tự nuốt dấu cách thì không gõ tiếp được chữ thứ hai.
   */
  handleSearch(): void {
    this.quickSearchText.set(this.quickSearchText().trim());
    trimStringControls(this.filterForm);
    this.executeSearch();
  }

  /**
   * Làm mới (trong panel Lọc nâng cao): chỉ xoá các điều kiện lọc nâng cao, KHÔNG đụng ô tìm nhanh
   * (doc `danh_muc_TCGD.md` §3.1) rồi tìm lại — nên từ khoá tìm nhanh đang có vẫn được áp dụng.
   */
  handleReset(): void {
    this.filterForm.reset({ ...EMPTY_FILTER });
    this.executeSearch();
  }

  /** Chỉ xoá giá trị trên ô lọc — nạp lại danh sách là việc của facade. */
  private clearFilterForms(): void {
    this.quickSearchText.set('');
    this.filterForm.reset({ ...EMPTY_FILTER });
  }

  private executeSearch(): void {
    const raw = this.filterForm.getRawValue();
    const criteria: Partial<InspectionOrgSearchParams> = {
      keyword: this.quickSearchText().trim() || undefined,
      shortName: raw.shortName?.trim() || undefined,
      orgType: raw.orgType || undefined,
      representative: raw.representative?.trim() || undefined,
      representativeIdNo: raw.representativeIdNo?.trim() || undefined,
      province: raw.province || undefined,
      ward: raw.ward || undefined,
      registrationNo: raw.registrationNo?.trim() || undefined,
      phone: raw.phone?.trim() || undefined,
      email: raw.email?.trim() || undefined,
      registrationEffectiveFrom: toApiDate(raw.registrationEffectiveFrom) ?? undefined,
      registrationEffectiveTo: toApiDate(raw.registrationEffectiveTo) ?? undefined,
      registrationExpiryFrom: toApiDate(raw.registrationExpiryFrom) ?? undefined,
      registrationExpiryTo: toApiDate(raw.registrationExpiryTo) ?? undefined,
      foundedFrom: toApiDate(raw.foundedFrom) ?? undefined,
      foundedTo: toApiDate(raw.foundedTo) ?? undefined,
      updatedFrom: toApiDate(raw.updatedFrom) ?? undefined,
      updatedTo: toApiDate(raw.updatedTo) ?? undefined,
      updatedBy: raw.updatedBy?.trim() || undefined,
      status: raw.status !== null ? raw.status : undefined,
    };
    this.facade.search(criteria);
  }

  handleSort(event: { field?: string; order?: number }): void {
    this.facade.changeSort(event);
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleRetry(): void {
    this.facade.fetchList();
  }

  handleAdd(): void {
    this.facade.openFormDialog('create', undefined, () => this.clearFilterForms());
  }

  handleView(row: InspectionOrgDto): void {
    this.facade.openFormDialog('view', row);
  }

  handleEdit(row: InspectionOrgDto): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDelete(row: InspectionOrgDto): void {
    this.facade.confirmDelete(row);
  }

  handleImport(): void {
    this.facade.openImportDialog();
  }

  handleExport(): void {
    this.facade.exportExcel();
  }
}
