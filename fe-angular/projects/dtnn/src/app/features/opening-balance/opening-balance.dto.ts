/** Màn Hệ thống › Số dư khởi tạo — config-engine-service `/opening-balance` (md luu-kho/so-du-khoi-tao.md). */

export type OpeningBalanceLevel = 'SITE' | 'BUILDING' | 'COMPARTMENT' | 'LOT';

/** Một dòng số dư: vị trí sâu nhất (Ngăn/Lô) × mặt hàng × đơn giá. `id` NULL = dòng mới chưa lưu. */
export interface OpeningBalanceLine {
  id?: number | null;
  warehouseId: number | null;
  goodsId: number | null;
  unitPrice: number | null;
  qty: number | null;
  /** Tích lượng kho sử dụng (m²) — chỉ hàng `requireArea`. */
  usedArea?: number | null;
  /** BE: số dư đã phát sinh xuất kho ⇒ không sửa/xoá. */
  consumed?: boolean | null;
  /** BE: số dòng Excel của dòng nhập từ file. */
  rowNo?: number | null;
}

export interface OpeningBalanceState {
  /** `yyyy-MM-dd`; null = chưa đặt. */
  openingDate: string | null;
  locked: boolean;
  lockedBy: string | null;
  lockedAt: string | null;
  lines: OpeningBalanceLine[];
}

export interface OpeningBalanceLocation {
  id: number;
  parentId: number | null;
  code: string;
  name: string;
  level: OpeningBalanceLevel;
  usableArea: number | null;
}

export interface OpeningBalanceGoods {
  id: number;
  code: string;
  name: string;
  uom: string | null;
  uomName: string | null;
  requireArea: boolean;
}

export interface OpeningBalanceOptions {
  locations: OpeningBalanceLocation[];
  goods: OpeningBalanceGoods[];
}

export interface OpeningBalanceSaveRequest {
  openingDate: string | null;
  lines: OpeningBalanceLine[];
}

/** Dòng hiển thị trên lưới — dòng gốc kèm tên các cấp vị trí + mặt hàng. */
export interface OpeningBalanceRow extends OpeningBalanceLine {
  /** Khoá cục bộ (dòng mới chưa có id). */
  key: number;
  siteName: string;
  buildingName: string;
  compartmentName: string;
  lotName: string;
  goodsLabel: string;
  uomLabel: string;
}

/** Vị trí đầy đủ của một nút Ngăn/Lô theo cascade Điểm kho → Nhà kho → Ngăn → Lô. */
export interface OpeningBalancePath {
  siteId: number | null;
  buildingId: number | null;
  compartmentId: number | null;
  lotId: number | null;
}

export interface SelectOption {
  value: number;
  label: string;
}

export interface OpeningBalanceLineDialogData {
  options: OpeningBalanceOptions;
  line?: OpeningBalanceLine;
}
