import { Injectable, inject } from '@angular/core';
import {
  type CDTNNPaginatorState,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { TranslateService } from '@ngx-translate/core';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import type { ApDomain } from '../ap-domain/dto/ap-domain.dto';
import { ApDomainService } from '../ap-domain/services/ap-domain.service';
import { DocFieldKeyFormDialogComponent } from './components/doc-field-key-form-dialog/doc-field-key-form-dialog.component';
import { DOC_FIELD_KEY_DEFAULT_SORT, DOC_LINK_TYPE_DOMAIN } from './constants/doc-field-key.const';
import type {
  DocFieldKeyDialogMode,
  DocFieldKeyDto,
  DocFieldKeyPageResponse,
  DocFieldKeySearchCriteria,
  DocFieldKeySearchParams,
  DocFieldKeySummary,
} from './dto/doc-field-key.dto';
import { DocFieldKeyService } from './services/doc-field-key.service';
import { DocFieldKeyStore } from './store/doc-field-key.store';

@Injectable()
export class DocFieldKeyFacade extends FacadeRegistry {
  private readonly service = inject(DocFieldKeyService);
  private readonly apDomainService = inject(ApDomainService);
  private readonly store = inject(DocFieldKeyStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);

  private currentCriteria: DocFieldKeySearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly summary = this.store.getSummary;
  readonly linkTypeOptions = this.store.getLinkTypeOptions;

  init(): void {
    this.loadLinkTypeOptions();
    this.fetchSummary();
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
  }

  /** Dropdown "Vai liên kết chứng từ" — nạp từ AP_DOMAIN TYPE=LINK_TYPE. */
  loadLinkTypeOptions(): void {
    this.apDomainService.getByTypeActive(DOC_LINK_TYPE_DOMAIN).subscribe({
      next: (rows: ApDomain[]) =>
        this.store.setLinkTypeOptions(
          (rows ?? []).map((row) => ({ value: row.code, label: `${row.code} - ${row.name}` })),
        ),
      error: () => this.store.setLinkTypeOptions([]),
    });
  }

  search(criteria: DocFieldKeySearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.store.setSort(DOC_FIELD_KEY_DEFAULT_SORT.sortField, DOC_FIELD_KEY_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage((event.currentPage ?? 1) - 1);
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  fetchSummary(): void {
    this.service.getSummary().subscribe({
      next: (sum: DocFieldKeySummary) => this.store.setSummary(sum),
      error: () => this.store.setSummary(null),
    });
  }

  fetchList(): void {
    this.store.setLoading(true);
    const params: DocFieldKeySearchParams = {
      ...this.currentCriteria,
      page: this.store.getCurrentPage() + 1,
      pageSize: this.store.getPageSize(),
      sortField: this.store.getSortField(),
      sortDirection: this.store.getSortDirection(),
    };

    this.service.search(params).subscribe({
      next: (res: DocFieldKeyPageResponse) => {
        this.store.setList(res.content || [], res.totalElements || 0);
        this.store.setLoading(false);
      },
      error: () => {
        this.store.setList([], 0);
        this.store.setLoading(false);
      },
    });
  }

  openFormDialog(mode: DocFieldKeyDialogMode, editData?: DocFieldKeyDto): void {
    this.apDomainService.getByTypeActive(DOC_LINK_TYPE_DOMAIN).subscribe({
      next: (rows) => {
        this.store.setLinkTypeOptions(rows.map((row) => ({ value: row.code, label: `${row.code} - ${row.name}` })));
        this.showFormDialog(editData?.status === 0 ? 'view' : mode, editData);
      },
      error: () => undefined,
    });
  }

  private showFormDialog(mode: DocFieldKeyDialogMode, editData?: DocFieldKeyDto): void {
    this.dialogService
      .openDialog(
        DocFieldKeyFormDialogComponent,
        { mode, editData, linkTypeOptions: this.store.getLinkTypeOptions() },
        { width: '820px', dismissableMask: true },
      )
      .subscribe((result) => {
        if (result) {
          const saved = result as DocFieldKeyDto;
          this.toastService.success(this.translate.instant('docFieldKey.message.saveSuccess', { key: saved.fieldKey }));
          this.fetchSummary();
          this.fetchList();
        }
      });
  }

  confirmDelete(row: DocFieldKeyDto): void {
    if (row.status !== 1) {
      return;
    }
    const docFieldKeyId = row.docFieldKeyId;
    if (!docFieldKeyId) {
      return;
    }
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('docFieldKey.message.deleteTitle'),
        description: this.translate.instant('docFieldKey.message.deleteConfirm', {
          fieldKey: row.fieldKey,
          labelVi: row.labelVi,
        }),
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.delete',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          this.service.delete(docFieldKeyId).subscribe({
            next: () => {
              dialogRef.close(true);
              this.toastService.success(this.translate.instant('docFieldKey.message.deleteSuccess', { key: row.fieldKey }));
              this.fetchSummary();
              this.fetchList();
            },
            // AppInterceptor đã hiện toast lỗi từ backend (vd. khoá hệ thống / đang được dùng) —
            // không hiện thêm để tránh 2 toast.
            error: () => {
              // AppInterceptor chịu trách nhiệm hiển thị lỗi backend.
            },
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }
}
