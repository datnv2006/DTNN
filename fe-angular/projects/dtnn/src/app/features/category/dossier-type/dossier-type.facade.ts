import { inject, Injectable } from '@angular/core';
import { FacadeRegistry } from '@core/base/facade-registry';
import { TranslateService } from '@ngx-translate/core';
import { CDTNNPaginatorState, CommonDialogService, DIALOG_ICON_ENUM, DialogConfirmComponent, ToastService } from '@cdtnn-core/ui';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { DossierTypeService } from './services/dossier-type.service';
import { DossierTypeStore } from './store/dossier-type.store';
import { DossierType, DossierTypeDialogMode, DossierTypeSearchCriteria } from './dto/dossier-type.dto';
import {  DOSSIER_TYPE_DEFAULT_SORT } from './constants/dossier-type.const';
import { DossierTypeFormDialogComponent } from './components/dossier-type-form-dialog/dossier-type-form-dialog.component';

@Injectable()
export class DossierTypeFacade extends FacadeRegistry {
  private readonly service = inject(DossierTypeService);
  private readonly store = inject(DossierTypeStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);

  private currentCriteria: DossierTypeSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  
readonly statusOptions = [
  {
    label: this.translate.instant('common.active'),
    value: 1,
  },
  {
    label: this.translate.instant('common.inactive'),
    value: 0,
  },
];
  init(): void {
   
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
  }
  search(criteria: DossierTypeSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.store.setSort(DOSSIER_TYPE_DEFAULT_SORT.sortField, DOSSIER_TYPE_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(Math.max(0, (event.currentPage ?? 1) - 1));
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  openFormDialog(mode: DossierTypeDialogMode, editData?: DossierType): void {
    this.dialogService
      .openDialog(DossierTypeFormDialogComponent, { mode, editData }, { width: '720px' })
      .subscribe((result) => {
        if (result) {
          const messageKey = mode === 'edit' ? 'dossierType.message.updateSuccess' : 'dossierType.message.createSuccess';
          this.toastService.success(this.translate.instant(messageKey));
          this.fetchList();
        }
      });
  }

  confirmDelete(row: DossierType): void {
    const description = this.translate.instant('dossierType.message.deleteConfirm', { name: row.name || row.code });
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('dossierType.message.deleteTitle'),
        description,
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.delete',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          this.service.delete(row.dossierTypeId).subscribe({
            next: () => {
              dialogRef.close(true);
              this.toastService.success(this.translate.instant('dossierType.message.deleteSuccess'));
              this.fetchList();
            },
            error: (err) => {
              this.toastService.error(err?.error?.error || err?.error?.message || this.translate.instant('common.deleteFailed'));
            },
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  private fetchList(): void {
    this.store.setLoading(true);
    this.service
      .search({
        ...this.currentCriteria,
        page: this.store.getCurrentPage() + 1,
        pageSize: this.store.getPageSize(),
        sortField: this.store.getSortField(),
        sortDirection: this.store.getSortDirection(),
      })
      .subscribe({
        next: (res) => {
          this.store.setList(res.content, res.totalElements);
          this.store.setLoading(false);
        },
        error: () => this.store.setLoading(false),
      });
  }
}
