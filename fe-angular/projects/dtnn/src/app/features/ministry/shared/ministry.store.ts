import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import type { MinistryOption, MinistryParams } from './ministry-catalog.dto';
import { MINISTRY_DEFAULT_PAGE_SIZE } from './ministry.const';
import type { MinistryRecord } from './ministry.dto';

const DEFAULT_PARAMS: MinistryParams = { validDays: 7, lockDays: 7 };

/**
 * State dùng chung của Nhập / Xuất. Mỗi màn khai một lớp con rỗng (`MinistryImportStore`…) để có
 * token DI riêng và provider theo route — KHÔNG `providedIn: 'root'` (Rule §3).
 */
@Injectable()
export class MinistryStore extends StoreBase {
  private readonly list = signal<MinistryRecord[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(MINISTRY_DEFAULT_PAGE_SIZE);
  private readonly ministries = signal<MinistryOption[]>([]);
  private readonly methods = signal<MinistryOption[]>([]);
  private readonly params = signal<MinistryParams>(DEFAULT_PARAMS);
  private readonly defaultMinistryCode = signal<string | null>(null);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getMinistries = computed(() => this.ministries());
  getMethods = computed(() => this.methods());
  getParams = computed(() => this.params());
  getDefaultMinistryCode = computed(() => this.defaultMinistryCode());

  setList(list: MinistryRecord[], totalRecords: number): void {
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

  setMinistries(options: MinistryOption[]): void {
    this.ministries.set(options);
  }

  setMethods(options: MinistryOption[]): void {
    this.methods.set(options);
  }

  setParams(params: MinistryParams): void {
    this.params.set(params);
  }

  setDefaultMinistryCode(code: string | null): void {
    this.defaultMinistryCode.set(code);
  }

  reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(0);
    this.pageSize.set(MINISTRY_DEFAULT_PAGE_SIZE);
    this.ministries.set([]);
    this.methods.set([]);
    this.params.set(DEFAULT_PARAMS);
    this.defaultMinistryCode.set(null);
  }
}
