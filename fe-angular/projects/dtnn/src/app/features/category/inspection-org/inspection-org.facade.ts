import { inject, Injectable, signal } from '@angular/core';
import {
  CDTNNPaginatorState,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { saveAs } from 'file-saver';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { finalize, timeout } from 'rxjs';
import { AP_DOMAIN_COMMON_STATUS_TYPE } from '../ap-domain/constants/ap-domain.const';
import { ApDomainService } from '../ap-domain/services/ap-domain.service';
import { InspectionOrgFormDialogComponent } from './components/inspection-org-form-dialog/inspection-org-form-dialog.component';
import { InspectionOrgImportDialogComponent } from './components/inspection-org-import-dialog/inspection-org-import-dialog.component';
import {
  INSPECTION_ORG_AP_DOMAIN,
  INSPECTION_ORG_DEFAULT_SORT,
  INSPECTION_ORG_LIST_MAX_TYPE_LABELS,
} from './constants/inspection-org.const';
import {
  InspectionOrgDialogMode,
  InspectionOrgDto,
  InspectionOrgImportResultDto,
  InspectionOrgSearchParams,
} from './dto/inspection-org.dto';
import { InspectionOrgService } from './services/inspection-org.service';
import { InspectionOrgStore } from './store/inspection-org.store';
import { toCodeOptions, toProvinceOptions, toWardOptions } from './utils/inspection-org-address.util';

const EXPORT_FILE_NAME = 'Quan-ly-to-chuc-danh-gia-su-phu-hop.xlsx';

@Injectable()
export class InspectionOrgFacade extends FacadeRegistry {
  private readonly service = inject(InspectionOrgService);
  private readonly apDomainService = inject(ApDomainService);
  private readonly store = inject(InspectionOrgStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);
  private readonly feedback = inject(CrudFeedbackService);

  private currentCriteria: Partial<InspectionOrgSearchParams> = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly orgTypeOptions = this.store.getOrgTypeOptions;
  readonly statusOptions = this.store.getStatusOptions;
  readonly provinceOptions = this.store.getProvinceOptions;
  readonly wardOptions = this.store.getWardOptions;
  readonly slowResponse = signal<boolean>(false);
  /** Đang xuất Excel — khóa nút Xuất để không bấm chồng lần hai. */
  readonly exporting = signal<boolean>(false);

  init(): void {
    this.loadOrgTypeOptions();
    this.loadStatusOptions();
    this.loadProvinceOptions();
    this.loadWardOptions();
    this.fetchList();
  }

  /**
   * Facade khai ở `providers` của ROUTE ⇒ sống qua các lần rời/quay lại màn. Phải xoá điều kiện lọc,
   * kẻo quay lại màn ô tìm kiếm trống mà lưới vẫn lọc theo từ khoá cũ (xem GoodsCategoryFacade.destroy).
   */
  destroy(): void {
    this.currentCriteria = {};
    this.store.reset();
  }

  /** Loại tổ chức — `AP_DOMAIN ORG_TYPE`: hiển thị tên, lưu mã. Lỗi tải thì để rỗng, không chặn màn. */
  loadOrgTypeOptions(): void {
    this.apDomainService.getByTypeActive(INSPECTION_ORG_AP_DOMAIN.ORG_TYPE).subscribe({
      next: (rows) => this.store.setOrgTypeOptions(toCodeOptions(rows)),
      error: () => this.store.setOrgTypeOptions([]),
    });
  }

  /** Dropdown Trạng thái — nguồn `AP_DOMAIN CATSTATUS` như Danh mục loại hàng hóa (không hardcode). */
  loadStatusOptions(): void {
    this.apDomainService.getByTypeActive(AP_DOMAIN_COMMON_STATUS_TYPE).subscribe({
      next: (rows) =>
        this.store.setStatusOptions(
          (rows ?? []).map((row) => ({ value: Number(row.value ?? row.code), label: row.name })),
        ),
      error: () => this.store.setStatusOptions([]),
    });
  }

  loadProvinceOptions(): void {
    this.apDomainService.getByTypeActive(INSPECTION_ORG_AP_DOMAIN.PROVINCE).subscribe({
      next: (rows) => this.store.setProvinceOptions(toProvinceOptions(rows)),
      error: () => this.store.setProvinceOptions([]),
    });
  }

  /** Phường/Xã nạp MỘT lần cho cả danh sách, lọc theo tỉnh ở client (`wardsOfProvince`). */
  loadWardOptions(): void {
    this.apDomainService.getByTypeActive(INSPECTION_ORG_AP_DOMAIN.WARD).subscribe({
      next: (rows) => this.store.setWardOptions(toWardOptions(rows)),
      error: () => this.store.setWardOptions([]),
    });
  }

  /**
   * Ô Loại tổ chức trên danh sách: tối đa 2 nhãn nối `; `, nhiều hơn thì thêm `; ...` (khớp prototype).
   * Mã không tra được nhãn thì hiện nguyên mã.
   */
  formatOrgTypes(codes?: string[] | null): string {
    if (!codes?.length) {
      return '—';
    }
    const options = this.store.getOrgTypeOptions();
    const labels = codes.map((c) => options.find((o) => o.value === c)?.label ?? c);
    if (labels.length <= INSPECTION_ORG_LIST_MAX_TYPE_LABELS) {
      return labels.join('; ');
    }
    return `${labels.slice(0, INSPECTION_ORG_LIST_MAX_TYPE_LABELS).join('; ')}; ...`;
  }

  formatDate(dateVal?: string | null): string {
    return formatDate(dateVal) || '—';
  }

  search(criteria: Partial<InspectionOrgSearchParams>): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(1);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(1);
    this.store.setSort(INSPECTION_ORG_DEFAULT_SORT.sortField, INSPECTION_ORG_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  /** Sắp xếp theo cột — chạy phía server nên phải nạp lại và về trang 1. Sự kiện từ p-table: `{ field, order: 1 | -1 }`. */
  changeSort(event: { field?: string; order?: number } | null | undefined): void {
    const field = event?.field;
    if (!field) {
      return;
    }
    const direction = event?.order === -1 ? 'DESC' : 'ASC';
    if (this.store.getSortField() === field && this.store.getSortDirection() === direction) {
      return;
    }
    this.store.setSort(field, direction);
    this.store.setCurrentPage(1);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(event.currentPage);
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  /**
   * Thêm mới thành công → bỏ hết điều kiện lọc, về trang 1, sort mặc định (`createdAt DESC`) để bản ghi
   * vừa tạo nằm ngay dòng đầu. `onCreated` để màn danh sách xoá nốt giá trị trên ô lọc (form nằm ở component).
   */
  openFormDialog(mode: InspectionOrgDialogMode, editData?: InspectionOrgDto, onCreated?: () => void): void {
    this.dialogService
      .openDialog(
        InspectionOrgFormDialogComponent,
        {
          mode,
          editData,
          orgTypeOptions: this.store.getOrgTypeOptions(),
          provinceOptions: this.store.getProvinceOptions(),
          wardOptions: this.store.getWardOptions(),
        },
        { width: '820px', dismissableMask: true },
      )
      .subscribe((res: unknown) => {
        const result = res as { isEdit?: boolean } | null | undefined;
        if (!result) {
          return;
        }
        const isEdit = Boolean(result.isEdit || mode === 'edit');
        this.toastService.success(
          this.translate.instant(isEdit ? 'inspectionOrg.message.updateSuccess' : 'inspectionOrg.message.createSuccess'),
        );
        if (isEdit) {
          this.fetchList();
          return;
        }
        onCreated?.();
        this.resetFilter();
      });
  }

  openImportDialog(): void {
    this.dialogService
      .openDialog(InspectionOrgImportDialogComponent, {}, { width: '560px', dismissableMask: true })
      .subscribe((result: unknown) => this.handleImportResult(result));
  }

  private handleImportResult(result: unknown): void {
    if (!result || typeof result !== 'object') {
      return;
    }
    const res = result as Partial<InspectionOrgImportResultDto>;
    const successCount = res.successCount ?? 0;
    const errorCount = res.errorCount ?? 0;

    if (successCount > 0) {
      this.toastService.success(this.translate.instant('inspectionOrg.message.importSuccessWithCount', { count: successCount }));
      if (errorCount > 0) {
        this.toastService.warn(this.translate.instant('inspectionOrg.message.importHasErrors', { errorCount }));
      }
      this.store.setCurrentPage(1);
      this.fetchList();
    } else if (errorCount > 0) {
      this.toastService.error(this.translate.instant('inspectionOrg.message.importFailedAll', { errorCount }));
    }
  }

  /** Xuất toàn bộ bản ghi khớp bộ lọc hiện tại (không phụ thuộc trang đang xem). */
  exportExcel(): void {
    if (this.exporting()) {
      return;
    }
    this.exporting.set(true);
    this.service
      .exportExcel({
        ...this.currentCriteria,
        sortField: this.store.getSortField(),
        sortDirection: this.store.getSortDirection(),
      })
      .pipe(finalize(() => this.exporting.set(false)))
      .subscribe({
        next: (blob) => {
          saveAs(blob, EXPORT_FILE_NAME);
          this.toastService.success(this.translate.instant('inspectionOrg.message.exportSuccess'));
        },
        error: (err) => this.showError(err, 'inspectionOrg.message.exportFailed'),
      });
  }

  /**
   * Xóa mềm. Hộp xác nhận nêu rõ MST + Tên tổ chức (doc §3.3) — khác `CrudFeedbackService.confirmSoftDelete`
   * vốn dùng câu chữ chung không có tên bản ghi, nên tự dựng hộp ở đây và chỉ mượn `showSuccess`.
   */
  confirmDelete(row: InspectionOrgDto): void {
    const id = row.id;
    if (id == null) {
      return;
    }
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: 'common.deleteTitle',
        description: this.translate.instant('inspectionOrg.message.deleteConfirm', {
          taxCode: row.taxCode,
          name: row.name,
          status: this.translate.instant('common.inactive'),
        }),
        iconType: DIALOG_ICON_ENUM.DELETE,
        subtitle: 'common.deleteSubtitle',
        btnCancelLabel: 'common.back',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          this.service.delete(id).subscribe({
            next: () => {
              dialogRef.close(true);
              this.feedback.showSuccess('inspectionOrg.message.deleteSuccess');
              this.fetchList();
            },
            error: () => dialogRef.close(false),
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  showError(err: unknown, fallbackKey: string): void {
    const body = (err as { error?: { error?: string; message?: string; detail?: string } })?.error;
    const detail = body?.detail || body?.error || body?.message || '';
    this.toastService.error(this.translate.instant(fallbackKey), detail, { sticky: true });
  }

  fetchList(): void {
    this.slowResponse.set(false);
    this.store.setLoading(true);
    const params: InspectionOrgSearchParams = {
      ...this.currentCriteria,
      page: this.store.getCurrentPage(),
      pageSize: this.store.getPageSize(),
      sortField: this.store.getSortField(),
      sortDirection: this.store.getSortDirection(),
    };
    this.service
      .search(params)
      .pipe(timeout(10000))
      .subscribe({
        next: (res) => {
          this.store.setList(res.content || [], res.totalElements);
          this.store.setLoading(false);
        },
        error: () => {
          this.store.setLoading(false);
          this.slowResponse.set(true);
          this.toastService.error(this.translate.instant('common.slowResponseOrTimeout'), '', { sticky: true });
        },
      });
  }
}
