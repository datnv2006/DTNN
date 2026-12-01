import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { TEMPLATE_DEFAULT_SORT } from '../constants/template.const';
import type { ApDomainOption, NtfTemplate } from '../dto/template.dto';

const DEFAULT_PAGE_SIZE = 10;

/** Chỉ signal, KHÔNG inject service (Rule §3). Provide ở ROUTE nên state huỷ khi rời màn. */
@Injectable()
export class TemplateStore extends StoreBase {
  private readonly list = signal<NtfTemplate[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(TEMPLATE_DEFAULT_SORT.field);
  private readonly sortDirection = signal<string>(TEMPLATE_DEFAULT_SORT.direction);

  /** 4 danh mục mã — nạp MỘT lần khi vào màn rồi giữ, không gọi lại mỗi lần mở dialog. */
  private readonly orgUnits = signal<ApDomainOption[]>([]);
  private readonly modules = signal<ApDomainOption[]>([]);
  private readonly channels = signal<ApDomainOption[]>([]);
  private readonly smsEndpoints = signal<ApDomainOption[]>([]);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());
  getOrgUnits = computed(() => this.orgUnits());
  getModules = computed(() => this.modules());
  getChannels = computed(() => this.channels());
  getSmsEndpoints = computed(() => this.smsEndpoints());

  setList(list: NtfTemplate[], totalRecords: number): void {
    this.list.set(list);
    this.totalRecords.set(totalRecords);
  }

  setLoading(value: boolean): void {
    this.loading.set(value);
  }

  setCurrentPage(value: number): void {
    this.currentPage.set(value);
  }

  setPageSize(value: number): void {
    this.pageSize.set(value);
  }

  setSort(field: string, direction: string): void {
    this.sortField.set(field);
    this.sortDirection.set(direction);
  }

  setOrgUnits(value: ApDomainOption[]): void {
    this.orgUnits.set(value);
  }

  setModules(value: ApDomainOption[]): void {
    this.modules.set(value);
  }

  setChannels(value: ApDomainOption[]): void {
    this.channels.set(value);
  }

  setSmsEndpoints(value: ApDomainOption[]): void {
    this.smsEndpoints.set(value);
  }

  /** Bắt buộc theo `StoreBase` — facade gọi khi rời màn. */
  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(0);
    this.pageSize.set(DEFAULT_PAGE_SIZE);
    this.sortField.set(TEMPLATE_DEFAULT_SORT.field);
    this.sortDirection.set(TEMPLATE_DEFAULT_SORT.direction);
  }
}
