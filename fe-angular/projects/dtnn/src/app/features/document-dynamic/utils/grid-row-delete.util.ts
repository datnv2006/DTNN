import { evaluateGridCellReadonly, type FieldValues, isAlwaysHidden } from './document-field-dependency.util';

/**
 * `DOC_TYPE_GRID.ALLOW_DEL_ROW = 2`: chỉ xoá được dòng mà KHÔNG ô nào bị khoá theo điều kiện của chính dòng đó
 * (READONLY_WHEN khác `ALWAYS`, xét ngữ cảnh đầu form + dòng). Dùng cho lưới nạp dòng từ nguồn cho thêm dòng tay (vd BB kiểm
 * kê thêm hàng thừa — BA chốt vòng 8 Q10): cột Tên hàng khai `READONLY_WHEN = <cột đánh dấu dòng nạp>='1'` ⇒ dòng nạp khoá
 * Tên hàng và không xoá được, dòng thêm tay sửa / xoá được. Giá trị 0 / 1 giữ nguyên nghĩa cũ (không xoá / xoá mọi dòng).
 */
export const GRID_DEL_ROW_UNLOCKED_ONLY = 2;

export interface DeletableGridDef {
  allowDelRow?: number | null;
  cols?: ReadonlyArray<{ visibleWhen?: string | null; readonlyWhen?: string | null }> | null;
}

/** Dòng `row` của lưới `grid` có được xoá không (đã biết lưới cho xoá ở cấp lưới). */
export function isGridRowDeletable(
  grid: DeletableGridDef | null | undefined,
  row: Record<string, unknown> | null | undefined,
  header: () => FieldValues,
): boolean {
  if (grid?.allowDelRow !== GRID_DEL_ROW_UNLOCKED_ONLY) {
    return true;
  }
  return !(grid.cols ?? []).some((col) => {
    const expr = (col.readonlyWhen ?? '').trim();
    if (!expr || expr.toUpperCase() === 'ALWAYS' || isAlwaysHidden(col.visibleWhen)) {
      return false;
    }
    return evaluateGridCellReadonly(expr, header, row);
  });
}
