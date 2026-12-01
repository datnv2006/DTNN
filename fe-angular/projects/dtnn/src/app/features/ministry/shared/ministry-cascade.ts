import { computed, signal } from '@angular/core';
import type { MinistryWarehouseOption } from './ministry-catalog.dto';
import type { MinistryFacadeBase } from './ministry.facade';
import { buildWarehouseTree, type SelectOption, toIdOptions, toWarehouseOptions } from './ministry-options';

/**
 * Chuỗi phụ thuộc của combobox (md): Bộ/Ngành → Danh mục hàng DTQG + Kho dự trữ; Danh mục → Tên hàng.
 * Dùng chung cho bộ lọc nâng cao và form Thêm/Sửa — khác nhau ở chỗ bộ lọc có `Tất cả`
 * (`allowAll`): Bộ/Danh mục = Tất cả thì nạp theo phạm vi rộng hơn, còn ở form thì để trống.
 *
 * Mỗi lượt nạp có số thứ tự: câu trả lời của lượt cũ về muộn (người dùng đã đổi Bộ) bị bỏ,
 * không ghi đè danh mục của Bộ mới.
 */
export class MinistryCascade {
  readonly categories = signal<SelectOption<number>[]>([]);
  readonly goods = signal<SelectOption<number>[]>([]);
  readonly warehouseRows = signal<MinistryWarehouseOption[]>([]);
  readonly warehouseOptions = computed(() => toWarehouseOptions(this.warehouseRows()));
  readonly warehouseTree = computed(() => buildWarehouseTree(this.warehouseRows()));

  private ministryRun = 0;
  private goodsRun = 0;

  constructor(
    private readonly facade: Pick<MinistryFacadeBase, 'categories' | 'goods' | 'warehouses'>,
    private readonly allowAll: boolean,
  ) {}

  /** Đổi Bộ/Ngành: nạp lại Danh mục + Kho, xoá Tên hàng cũ. `null` = Tất cả (chỉ bộ lọc). */
  loadMinistry(code: string | null): void {
    const run = ++this.ministryRun;
    this.categories.set([]);
    this.warehouseRows.set([]);
    if (!(code || this.allowAll)) {
      this.loadGoods(null, null);
      return;
    }
    this.facade.categories(code).subscribe({
      next: (rows) => run === this.ministryRun && this.categories.set(toIdOptions(rows)),
    });
    this.facade.warehouses(code).subscribe({
      next: (rows) => run === this.ministryRun && this.warehouseRows.set(rows),
    });
    this.loadGoods(null, code);
  }

  /** Đổi Danh mục: nạp lại Tên hàng. Danh mục trống: bộ lọc → mọi tên hàng của Bộ; form → để trống. */
  loadGoods(categoryId: number | null, ministryCode: string | null): void {
    const run = ++this.goodsRun;
    this.goods.set([]);
    if (categoryId === null && !this.allowAll) {
      return;
    }
    this.facade.goods(categoryId, ministryCode).subscribe({
      next: (rows) => run === this.goodsRun && this.goods.set(toIdOptions(rows)),
    });
  }

  clear(): void {
    this.ministryRun++;
    this.goodsRun++;
    this.categories.set([]);
    this.goods.set([]);
    this.warehouseRows.set([]);
  }
}
