import { computed, Injectable, signal } from '@angular/core';
import { StoreBase } from '@core/base/store';
import {
  DOCUMENT_MANAGEMENT_DEFAULT_PAGE_SIZE,
  type DocumentManagementOption,
} from '../constants/document-management.const';
import type { DocumentManagement } from '../dto/document-management.dto';

@Injectable()
export class DocumentManagementStore extends StoreBase {
  private readonly list = signal<DocumentManagement[]>([]);
  private readonly totalRecords = signal(0);
  private readonly loading = signal(false);
  private readonly currentPage = signal(0);
  private readonly pageSize = signal(DOCUMENT_MANAGEMENT_DEFAULT_PAGE_SIZE);
  private readonly donViOptions = signal<{ label: string; value: string }[]>([]);
  private readonly loaiHangOptions = signal<DocumentManagementOption[]>([]);
  /** Tên trạng thái duyệt theo mã (`AP_DOMAIN APPROVE_STATUS`). */
  private readonly statusNames = signal<Record<string, string>>({});
  /** Hình thức đã nạp, khoá `methodKey(chiều, loại hàng)`. */
  private readonly methodOptions = signal<Record<string, DocumentManagementOption[]>>({});

  getList = computed(() => this.list());
  getTotalRecords = computed(() => this.totalRecords());
  getLoading = computed(() => this.loading());
  getCurrentPage = computed(() => this.currentPage());
  getPageSize = computed(() => this.pageSize());
  getDonViOptions = computed(() => this.donViOptions());
  getLoaiHangOptions = computed(() => this.loaiHangOptions());
  getStatusNames = computed(() => this.statusNames());
  getMethodOptions = computed(() => this.methodOptions());

  setList(list: DocumentManagement[], totalRecords: number): void {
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

  setDonViOptions(options: { label: string; value: string }[]): void {
    this.donViOptions.set(options);
  }

  setStatusNames(names: Record<string, string>): void {
    this.statusNames.set(names);
  }

  setLoaiHangOptions(options: DocumentManagementOption[]): void {
    this.loaiHangOptions.set(options);
  }

  setMethodOptions(key: string, options: DocumentManagementOption[]): void {
    this.methodOptions.update((current) => ({ ...current, [key]: options }));
  }

  override reset(): void {
    this.list.set([]);
    this.totalRecords.set(0);
    this.loading.set(false);
    this.currentPage.set(0);
    this.pageSize.set(DOCUMENT_MANAGEMENT_DEFAULT_PAGE_SIZE);
    this.donViOptions.set([]);
    // Loại hàng / Hình thức giữ lại: nguồn danh mục, không phụ thuộc màn — trang chi tiết dùng chung facade và
    // không được mất chúng khi trang danh sách đóng.
  }
}
