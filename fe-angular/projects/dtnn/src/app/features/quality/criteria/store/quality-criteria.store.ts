import { Injectable, computed, signal } from '@angular/core';
import { QualityListStore } from '../../shared/store/quality-list.store';
import type { QualityCriteriaItem, QualityCriteriaSet } from '../dto/quality-criteria.dto';

/**
 * State màn bộ chỉ tiêu (dùng chung 2 màn Chỉ tiêu chất lượng / Chỉ tiêu kho).
 *
 * Ngoài phần nền còn giữ `selectedSet` + `items`: panel "Danh sách chỉ tiêu" bung INLINE ngay dưới
 * bảng master, nên trạng thái mở/đóng phải sống cùng danh sách chứ không nằm trong dialog.
 *
 * `selectedSet` khai riêng thay vì dùng `selectedRow` của lớp nền để tên gọi bám nghiệp vụ —
 * "bộ chỉ tiêu đang mở" rõ hơn "dòng đang chọn" khi đọc ở facade và template.
 *
 * KHÔNG có state "nhóm đang chọn": `criteriaGroup` cố định theo màn (`HANG`/`KHO`, chốt
 * 2026-09-12) nên facade đọc thẳng từ cấu hình màn, không cần giữ trong store.
 */
@Injectable()
export class QualityCriteriaStore extends QualityListStore<QualityCriteriaSet> {
  private readonly selectedSet = signal<QualityCriteriaSet | null>(null);
  private readonly items = signal<QualityCriteriaItem[]>([]);
  private readonly itemsLoading = signal(false);

  getSelectedSet = computed(() => this.selectedSet());
  getItems = computed(() => this.items());
  getItemsLoading = computed(() => this.itemsLoading());

  /** Đóng panel (truyền `null`) thì xóa luôn lưới chỉ tiêu để lần mở sau không thấy dữ liệu cũ. */
  setSelectedSet(set: QualityCriteriaSet | null): void {
    this.selectedSet.set(set);
    if (!set) {
      this.items.set([]);
    }
  }

  setItems(items: QualityCriteriaItem[]): void {
    this.items.set(items);
  }

  setItemsLoading(loading: boolean): void {
    this.itemsLoading.set(loading);
  }

  override reset(): void {
    super.reset();
    this.selectedSet.set(null);
    this.items.set([]);
    this.itemsLoading.set(false);
  }
}
