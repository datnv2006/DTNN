import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import { INSPECTION_ORG_DEFAULT_PAGE_SIZE, INSPECTION_ORG_DEFAULT_SORT } from '../constants/inspection-org.const';
import {
  InspectionOrgDto,
  InspectionOrgOption,
  ProvinceOption,
  WardOption,
} from '../dto/inspection-org.dto';

@Injectable()
export class InspectionOrgStore extends StoreBase {
  private readonly list = signal<InspectionOrgDto[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(1);
  private readonly pageSize = signal(INSPECTION_ORG_DEFAULT_PAGE_SIZE);
  private readonly sortField = signal<string>(INSPECTION_ORG_DEFAULT_SORT.sortField);
  private readonly sortDirection = signal<string>(INSPECTION_ORG_DEFAULT_SORT.sortDirection);

  /** Loại tổ chức — `AP_DOMAIN ORG_TYPE`. */
  private readonly orgTypeOptions = signal<InspectionOrgOption[]>([]);
  /** Dropdown Trạng thái — `AP_DOMAIN CATSTATUS`, cùng nguồn các màn danh mục khác. */
  private readonly statusOptions = signal<InspectionOrgOption<number>[]>([]);
  private readonly provinceOptions = signal<ProvinceOption[]>([]);
  private readonly wardOptions = signal<WardOption[]>([]);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getSortField = computed(() => this.sortField());
  getSortDirection = computed(() => this.sortDirection());
  getOrgTypeOptions = computed(() => this.orgTypeOptions());
  getStatusOptions = computed(() => this.statusOptions());
  getProvinceOptions = computed(() => this.provinceOptions());
  getWardOptions = computed(() => this.wardOptions());

  setList(list: InspectionOrgDto[], totalRecords: number): void {
    this.list.set(list);
    this.totalRecords.set(totalRecords);
  }
  setLoading(loading: boolean): void {
    this.loading.set(loading);
  }
  setCurrentPage(page: number): void {
    this.currentPage.set(page);
  }
  setPageSize(size: number): void {
    this.pageSize.set(size);
  }
  setSort(field: string, direction: string): void {
    this.sortField.set(field);
    this.sortDirection.set(direction);
  }
  setOrgTypeOptions(options: InspectionOrgOption[]): void {
    this.orgTypeOptions.set(options);
  }
  setStatusOptions(options: InspectionOrgOption<number>[]): void {
    this.statusOptions.set(options);
  }
  setProvinceOptions(options: ProvinceOption[]): void {
    this.provinceOptions.set(options);
  }
  setWardOptions(options: WardOption[]): void {
    this.wardOptions.set(options);
  }

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(1);
    this.pageSize.set(INSPECTION_ORG_DEFAULT_PAGE_SIZE);
    this.sortField.set(INSPECTION_ORG_DEFAULT_SORT.sortField);
    this.sortDirection.set(INSPECTION_ORG_DEFAULT_SORT.sortDirection);
    this.orgTypeOptions.set([]);
    this.statusOptions.set([]);
    this.provinceOptions.set([]);
    this.wardOptions.set([]);
  }
}
