import type { ProcessGroupOption, ProcessOption } from '@core/services/process-option.service';
import type { MenuItemProcess } from '@features/menu-item/dto/menu-item.dto';

import type { ProcessStepDoc, WfNode } from '../dto/document-dynamic.dto';

/** Hàm thuần dựng ngữ cảnh màn động từ 1 mục menu — tách khỏi component để test được riêng. */

/** Chiều chứng từ dạng route/UI (`import`/`export`) — suy từ `ProcessDirection` của `AP_DOMAIN` `MODULE_CODE`. */
export type DocumentDirection = 'import' | 'export';

/** Tổ hợp còn hiệu lực, xếp theo SORT_ORDER (BE đã lọc, lọc lại cho chắc khi dữ liệu tới từ API khác). */
export function activeProcs(procs?: MenuItemProcess[] | null): MenuItemProcess[] {
  return [...(procs ?? [])]
    .filter((p) => p.status === undefined || p.status === null || p.status !== 0)
    .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));
}

/** Tổ hợp khớp CHÍNH XÁC cặp (loại hàng, hình thức). Trục NULL khớp dòng khai NULL — như `findActive` ở BE. */
export function findProc(
  procs: MenuItemProcess[],
  categoryCode: string | null,
  method: string | null,
): MenuItemProcess | null {
  return procs.find((p) => (p.categoryCode ?? null) === categoryCode && (p.method ?? null) === method) ?? null;
}

/**
 * Thanh HÌNH THỨC xếp theo `MENU_ITEM_PROCESS.SORT_ORDER` của tổ hợp (loại hàng × hình thức) — thứ tự md (0-thiet-ke-tong-quan.md
 * §2.2: Nhập theo kế hoạch · Mua trực tiếp · Điều chuyển nội bộ · Chênh lệch kiểm kê · Nhập khác), không theo `AP_DOMAIN.ID`.
 * Hình thức chưa map tổ hợp đứng sau, giữ thứ tự `AP_DOMAIN`. `procs` đã xếp theo SORT_ORDER ({@link activeProcs}).
 */
export function sortMethodsByProcs<T extends ProcessOption>(
  methods: readonly T[],
  procs: readonly MenuItemProcess[],
  categoryCode: string | null,
): T[] {
  const rank = (method: string): number => {
    const i = procs.findIndex((p) => (p.categoryCode ?? null) === categoryCode && p.method === method);
    return i < 0 ? Number.MAX_SAFE_INTEGER : i;
  };
  // Array#sort ổn định: cùng hạng (chưa map) giữ thứ tự gốc
  return [...methods].sort((a, b) => rank(a.value) - rank(b.value));
}

/**
 * Giá trị mặc định cho 1 ô chọn: ưu tiên giá trị đầu tiên ĐÃ có quy trình (mở màn ra là dùng được
 * ngay), không có thì lấy giá trị đầu danh sách. Danh sách rỗng trả `null`.
 */
export function pickDefault(options: ProcessOption[], hasProcess: (value: string) => boolean): string | null {
  return (options.find((o) => hasProcess(o.value)) ?? options[0])?.value ?? null;
}

/**
 * Mã nhóm hàng ứng với lựa chọn mang từ màn trước (`?goods=`). Preset là mã nhóm ⇒ chính nó; là một mã
 * `GOODS_CATEGORY` nằm trong `categoryCodes` của nhóm nào (link thông báo cũ `?goods=VT-CHCN`) ⇒ mã nhóm đó;
 * không khớp ⇒ `null`.
 */
export function matchGroupPreset(groups: ProcessGroupOption[], preset?: string | null): string | null {
  if (!preset) {
    return null;
  }
  if (groups.some((g) => g.value === preset)) {
    return preset;
  }
  return groups.find((g) => g.categoryCodes.includes(preset))?.value ?? null;
}

/** Mã Loại kiểm tra trong `appliesWhen` dạng `INSPECTION_KIND=<mã>` (chấp nhận `==`, nháy đơn); điều kiện khác ⇒ `null`. */
export function inspectionKindOf(appliesWhen?: string | null): string | null {
  return appliesWhen?.match(/^\s*INSPECTION_KIND\s*==?\s*'?([^'\s]+)'?\s*$/i)?.[1] ?? null;
}

/**
 * Duyệt sâu cây bước theo thứ tự luồng, lấy các bước có khai `docType` (node nhóm không có thì bỏ qua).
 * Bước nằm trong nhóm `appliesWhen=INSPECTION_KIND=<mã>` mang theo mã đó.
 */
export function flattenStepDocs(nodes?: WfNode[] | null): ProcessStepDoc[] {
  const out: ProcessStepDoc[] = [];
  const walk = (list: WfNode[], parentKind: string | null): void => {
    for (const n of list) {
      const kind = inspectionKindOf(n.appliesWhen) ?? parentKind;
      if (n.docType?.trim()) {
        out.push({
          stepKey: n.stepKey,
          label: n.treeLabel || n.label,
          docType: n.docType.trim(),
          ...(kind ? { inspectionKind: kind } : {}),
        });
      }
      if (n.children?.length) {
        walk(n.children, kind);
      }
    }
  };
  walk(nodes ?? [], null);
  return out;
}
