import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { REPORT_DEFAULT_PAGE_SIZE } from '../../shared/constants/report-shared.const';
import { ParamOptionRow, ReportCatalogItem, ReportForm, ReportInstance } from '../dto/report-viewer.dto';

@Injectable()
export class ReportViewerStore extends StoreBase {
  /** Danh mục báo cáo bên trái. */
  private readonly catalog = signal<ReportCatalogItem[]>([]);
  private readonly catalogKeyword = signal('');
  private readonly selectedCode = signal<string | null>(null);

  /** Định nghĩa form của báo cáo đang chọn. */
  private readonly form = signal<ReportForm | null>(null);
  private readonly loadingForm = signal(false);

  /** Option động theo `hiddenName` của tham số. */
  private readonly paramOptions = signal<Record<string, ParamOptionRow[]>>({});

  /** URL blob của bản xem trước PDF; `null` = chưa xem. */
  private readonly previewUrl = signal<string | null>(null);
  private readonly exporting = signal(false);
  private readonly instances = signal<ReportInstance[]>([]);
  private readonly instancesTotal = signal(0);
  private readonly loadingInstances = signal(false);
  private readonly instancesPage = signal(0);
  private readonly instancesPageSize = signal(REPORT_DEFAULT_PAGE_SIZE);

  getCatalog = computed(() => this.catalog());
  getSelectedCode = computed(() => this.selectedCode());
  getForm = computed(() => this.form());
  getLoadingForm = computed(() => this.loadingForm());
  getParamOptions = computed(() => this.paramOptions());
  getPreviewUrl = computed(() => this.previewUrl());
  getExporting = computed(() => this.exporting());
  getInstances = computed(() => this.instances());
  getInstancesTotal = computed(() => this.instancesTotal());
  getLoadingInstances = computed(() => this.loadingInstances());
  getInstancesPage = computed(() => this.instancesPage());
  getInstancesPageSize = computed(() => this.instancesPageSize());

  /** Lọc danh mục tại FE — danh sách báo cáo nhỏ, không cần gọi API mỗi lần gõ. */
  getFilteredCatalog = computed(() => {
    const keyword = this.catalogKeyword().trim().toUpperCase();
    if (!keyword) {
      return this.catalog();
    }
    return this.catalog().filter(
      (item) => item.code.toUpperCase().includes(keyword) || item.name.toUpperCase().includes(keyword),
    );
  });

  setCatalog(items: ReportCatalogItem[]): void {
    this.catalog.set(items);
  }

  setCatalogKeyword(keyword: string): void {
    this.catalogKeyword.set(keyword);
  }

  setSelectedCode(code: string | null): void {
    this.selectedCode.set(code);
  }

  setForm(form: ReportForm | null): void {
    this.form.set(form);
  }

  setLoadingForm(loading: boolean): void {
    this.loadingForm.set(loading);
  }

  setParamOptions(hiddenName: string, rows: ParamOptionRow[]): void {
    this.paramOptions.update((current) => ({ ...current, [hiddenName]: rows }));
  }

  clearParamOptions(): void {
    this.paramOptions.set({});
  }

  /** Thu hồi URL blob cũ trước khi đặt cái mới, tránh giữ file trong RAM. */
  setPreviewUrl(url: string | null): void {
    const previous = this.previewUrl();
    if (previous) {
      URL.revokeObjectURL(previous);
    }
    this.previewUrl.set(url);
  }

  setExporting(exporting: boolean): void {
    this.exporting.set(exporting);
  }

  setInstances(rows: ReportInstance[], total: number): void {
    this.instances.set(rows);
    this.instancesTotal.set(total);
  }

  setLoadingInstances(loading: boolean): void {
    this.loadingInstances.set(loading);
  }

  setInstancesPage(page: number): void {
    this.instancesPage.set(page);
  }

  setInstancesPageSize(size: number): void {
    this.instancesPageSize.set(size);
  }

  resetInstances(): void {
    this.instances.set([]);
    this.instancesTotal.set(0);
    this.loadingInstances.set(false);
    this.instancesPage.set(0);
    this.instancesPageSize.set(REPORT_DEFAULT_PAGE_SIZE);
  }

  override reset(): void {
    this.setPreviewUrl(null);
    this.catalog.set([]);
    this.catalogKeyword.set('');
    this.selectedCode.set(null);
    this.form.set(null);
    this.loadingForm.set(false);
    this.paramOptions.set({});
    this.exporting.set(false);
    this.resetInstances();
  }
}
