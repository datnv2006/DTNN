/** Một loại hàng để chọn (Lương thực·Muối / Vật tư…) — nguồn ô "Loại hàng" của Lưu kho. */
export interface GoodsCategoryOption {
  id: number;
  categoryCode: string;
  categoryName: string;
}

/** Luồng hàng suy từ mã Loại hàng — BULK (Lương thực·Muối) hoặc EQUIPMENT (Vật tư). */
export type StorageFlow = 'BULK' | 'EQUIPMENT';

/**
 * Luồng hàng suy từ mã Loại hàng — `GOODS_CATEGORY` là danh mục người dùng tự khai mã/tên nên
 * không có cột nào nói rõ "hàng rời hay thiết bị". Mã đang gieo: `LT` (Lương thực), `MUOI` (Muối
 * trắng), `VT-CHCN`, `VT-DVCN` ⇒ tiền tố `VT` = vật tư. Khi backend bổ sung cờ phân luồng cho
 * `GOODS_CATEGORY` thì thay hàm này, KHÔNG rải điều kiện mã ra các component.
 *
 * Sao lại nguyên hàm cùng tên của `import-goods/constants/import-goods.const.ts` (xóa 2026-09-22
 * cùng module chứng từ tĩnh) — Lưu kho (Thẻ kho/Thẻ kiểm kê) vẫn cần đúng quy tắc này.
 */
export function flowOfCategoryCode(categoryCode?: string | null): StorageFlow {
  return (categoryCode ?? '').trim().toUpperCase().startsWith('VT') ? 'EQUIPMENT' : 'BULK';
}
