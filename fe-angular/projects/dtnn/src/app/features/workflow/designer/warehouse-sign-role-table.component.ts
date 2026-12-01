import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output, computed, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { CmmSelectComponent, CmmTextDirective } from '@cdtnn-core/ui';
import { TranslatePipe } from '@ngx-translate/core';

import {
  PreservationDiaryTreeSelectComponent,
  SelectedLocationInfo,
} from '../../lookup/preservation-diary/components/preservation-diary-tree-select/preservation-diary-tree-select.component';
import type { WarehouseTreeNode } from '../../quality/shared/services/quality-option.service';
import { WarehouseRowError, WarehouseSignRoleRow, validateWarehouseRows } from './bpmn/sign-role-by-warehouse';

export interface SelectOption {
  value: string;
  label: string;
}

/**
 * Bảng "Vai ký riêng theo kho" của 1 bước: mỗi dòng = 1 kho + vai ký + cấp (tuỳ chọn).
 * Component thuần hiển thị: nhận dòng + danh mục, phát `rowsChange` với mảng MỚI (không sửa tại chỗ);
 * panel cha lo ghi vào BPMN. Lỗi hiện inline bằng cùng luật với bộ kiểm sơ đồ ({@link validateWarehouseRows}).
 */
@Component({
  selector: 'cdtnn-warehouse-sign-role-table',
  standalone: true,
  imports: [CommonModule, FormsModule, TranslatePipe, CmmSelectComponent, CmmTextDirective, PreservationDiaryTreeSelectComponent],
  templateUrl: './warehouse-sign-role-table.component.html',
  styleUrl: './warehouse-sign-role-table.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class WarehouseSignRoleTableComponent {
  readonly rowList = signal<WarehouseSignRoleRow[]>([]);
  readonly names = signal<Map<number, string>>(new Map());
  readonly errors = computed<(WarehouseRowError | null)[]>(() => validateWarehouseRows(this.rowList()));

  @Input() set rows(value: WarehouseSignRoleRow[] | null | undefined) {
    this.rowList.set(value ?? []);
  }
  @Input() roleOptions: SelectOption[] = [];
  @Input() scopeOptions: SelectOption[] = [];
  @Input() readOnly = false;
  @Input() set warehouseRoots(value: WarehouseTreeNode[] | null | undefined) {
    this.roots = value ?? [];
    this.names.set(collectNames(this.roots));
  }
  roots: WarehouseTreeNode[] = [];

  @Output() readonly rowsChange = new EventEmitter<WarehouseSignRoleRow[]>();

  add(): void {
    this.emit([...this.rowList(), { warehouseId: null, signRole: '', scopeLevel: '' }]);
  }

  remove(index: number): void {
    this.emit(this.rowList().filter((_, i) => i !== index));
  }

  setWarehouse(index: number, info: SelectedLocationInfo | null): void {
    this.patch(index, { warehouseId: info?.id ?? null });
  }

  patch(index: number, change: Partial<WarehouseSignRoleRow>): void {
    this.emit(this.rowList().map((r, i) => (i === index ? { ...r, ...change } : r)));
  }

  /** Id đã khai nhưng không còn trong cây kho (kho bị xoá) ⇒ báo thay vì để ô trống. Cây chưa nạp ⇒ không báo. */
  isUnknown(row: WarehouseSignRoleRow): boolean {
    return row.warehouseId !== null && this.roots.length > 0 && !this.names().has(row.warehouseId);
  }

  private emit(next: WarehouseSignRoleRow[]): void {
    this.rowList.set(next);
    this.rowsChange.emit(next);
  }
}

function collectNames(nodes: WarehouseTreeNode[], out = new Map<number, string>()): Map<number, string> {
  for (const n of nodes) {
    out.set(n.id, n.name);
    if (n.children?.length) { collectNames(n.children, out); }
  }
  return out;
}
