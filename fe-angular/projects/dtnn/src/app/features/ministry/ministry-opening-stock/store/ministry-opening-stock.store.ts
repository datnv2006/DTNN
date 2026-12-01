import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import {
  MINISTRY_OPENING_STOCK_DEFAULT_DAYS,
  MINISTRY_OPENING_STOCK_DEFAULT_PAGE_SIZE,
  MINISTRY_OPENING_STOCK_EMPTY_FILTER,
} from '../constants/ministry-opening-stock.const';
import type {
  OpeningStockDto,
  OpeningStockFilter,
  OpeningStockOption,
  OpeningStockParams,
  OpeningStockWarehouseNode,
} from '../dto/ministry-opening-stock.dto';

const DEFAULT_PARAMS: OpeningStockParams = {
  dateRangeDays: MINISTRY_OPENING_STOCK_DEFAULT_DAYS,
  lockDays: MINISTRY_OPENING_STOCK_DEFAULT_DAYS,
};

/** Trạng thái màn Tồn kho ban đầu của Bộ/Ngành. Khai ở `providers` của route nên sống theo màn. */
@Injectable()
export class MinistryOpeningStockStore extends StoreBase {
  private readonly list = signal<OpeningStockDto[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  /** 1-based, khớp `pagination.page` của BE. */
  private readonly currentPage = signal(1);
  private readonly pageSize = signal(MINISTRY_OPENING_STOCK_DEFAULT_PAGE_SIZE);
  /** Điều kiện lọc ĐANG ÁP DỤNG cho lưới (khác giá trị đang gõ trong form). */
  private readonly filter = signal<OpeningStockFilter>(MINISTRY_OPENING_STOCK_EMPTY_FILTER);
  private readonly params = signal<OpeningStockParams>(DEFAULT_PARAMS);

  private readonly ministryOptions = signal<OpeningStockOption[]>([]);
  private readonly goodsCategoryOptions = signal<OpeningStockOption[]>([]);
  private readonly goodsOptions = signal<OpeningStockOption[]>([]);
  private readonly warehouseOptions = signal<OpeningStockOption[]>([]);
  private readonly goodsCategoryLoading = signal(false);
  private readonly goodsLoading = signal(false);
  private readonly warehouseTree = signal<OpeningStockWarehouseNode[]>([]);

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getFilter = computed(() => this.filter());
  getParams = computed(() => this.params());
  getMinistryOptions = computed(() => this.ministryOptions());
  getGoodsCategoryOptions = computed(() => this.goodsCategoryOptions());
  getGoodsOptions = computed(() => this.goodsOptions());
  getWarehouseOptions = computed(() => this.warehouseOptions());
  getGoodsCategoryLoading = computed(() => this.goodsCategoryLoading());
  getGoodsLoading = computed(() => this.goodsLoading());
  getWarehouseTree = computed(() => this.warehouseTree());

  setList(list: OpeningStockDto[], totalRecords: number): void {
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
  setFilter(filter: OpeningStockFilter): void {
    this.filter.set(filter);
  }
  setParams(params: OpeningStockParams): void {
    this.params.set(params);
  }
  setMinistryOptions(options: OpeningStockOption[]): void {
    this.ministryOptions.set(options);
  }
  setGoodsCategoryOptions(options: OpeningStockOption[]): void {
    this.goodsCategoryOptions.set(options);
  }
  setGoodsOptions(options: OpeningStockOption[]): void {
    this.goodsOptions.set(options);
  }
  setWarehouseOptions(options: OpeningStockOption[]): void {
    this.warehouseOptions.set(options);
  }
  setGoodsCategoryLoading(loading: boolean): void {
    this.goodsCategoryLoading.set(loading);
  }
  setGoodsLoading(loading: boolean): void {
    this.goodsLoading.set(loading);
  }
  setWarehouseTree(tree: OpeningStockWarehouseNode[]): void {
    this.warehouseTree.set(tree);
  }

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(1);
    this.pageSize.set(MINISTRY_OPENING_STOCK_DEFAULT_PAGE_SIZE);
    this.filter.set(MINISTRY_OPENING_STOCK_EMPTY_FILTER);
    this.params.set(DEFAULT_PARAMS);
    this.ministryOptions.set([]);
    this.goodsCategoryOptions.set([]);
    this.goodsOptions.set([]);
    this.warehouseOptions.set([]);
    this.goodsCategoryLoading.set(false);
    this.goodsLoading.set(false);
    this.warehouseTree.set([]);
  }
}
