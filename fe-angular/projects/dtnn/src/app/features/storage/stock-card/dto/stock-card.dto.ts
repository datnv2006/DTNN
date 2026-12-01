import type { StorageFlow } from '../../shared/dto/storage-common.dto';
import type { StockCardDialogMode, StockCardDialogResult, StockCardSubmitRequest } from './stock-card-common.dto';

/**
 * Kiểu của màn **Thẻ kiểm kê** (Lưu kho). Tên field giữ ĐÚNG tên DTO Java
 * (`StockCardDto` / `StockLedgerDto` của `import-service`).
 */

/**
 * Luồng hàng suy từ Loại hàng (`flowOfCategoryCode` của import-goods) — 2 prototype LT·Muối / VT
 * chỉ khác danh sách ĐVT dự phòng.
 */
export type StockCardFlow = StorageFlow;

/**
 * Một dòng "Bảng chi tiết" (STOCK_LEDGER) — hệ thống sinh từ hàng tồn của Ngăn/Lô + Đơn giá; người dùng
 * chỉ nhập `actualQty`.
 */
export interface StockLedgerLine {
  ledgerId?: number | null;
  /** Chỉ ở FE: khóa dòng của bảng = Mã số + Đơn giá (cùng Mã số ở hai đơn giá là hai dòng) */
  rowKey?: string;
  goodsId?: number | null;
  goodsName: string;
  goodsCode: string;
  uom: string | null;
  /** Đơn giá của dòng — 1 thẻ kiểm soát 1 hoặc nhiều đơn giá, mỗi (mặt hàng, đơn giá) một dòng */
  unitPrice?: number | null;
  /** Số lượng tồn (hệ thống tính) */
  bookQty?: number | null;
  /** Số lượng tồn (thực tế kiểm kê) */
  actualQty: number | null;
}

/** Một thẻ kiểm kê như backend trả về (kèm field chỉ đọc suy từ cây kho). */
export interface StockCardRecord {
  /** Alias của `stockCardId` — base facade/bảng chọn nhiều dòng cần `id`. */
  id: number;
  stockCardId: number;
  cardNo?: string | null;
  goodsCategoryId?: number | null;
  /** RFC 3339 */
  cutoffTime?: string | null;
  /** `yyyy-MM-dd` */
  cardDate?: string | null;
  /** Lô, hoặc Ngăn khi thẻ kiểm kê cả ngăn */
  warehouseId?: number | null;
  /** Đơn giá đầu của thẻ — cột Đơn giá ở danh sách (prototype `donGia = donGias[0]`) */
  unitPrice?: number | null;
  /** Các đơn giá thẻ kiểm soát (= đơn giá của các dòng) */
  unitPrices?: number[] | null;
  description?: string | null;
  approvalStatus?: string | null;
  lines: StockLedgerLine[];

  branchName?: string | null;
  siteName?: string | null;
  buildingName?: string | null;
  compartmentName?: string | null;
  lotName?: string | null;
  siteId?: number | null;
  buildingId?: number | null;
  compartmentId?: number | null;
  /** null khi thẻ kiểm kê cả ngăn */
  lotId?: number | null;
  /** Mã QHNS của Chi cục */
  budgetRelCode?: string | null;
  goodsName?: string | null;
  uom?: string | null;
  /** Tổng Số lượng tồn (hệ thống tính) */
  totalBookQty?: number | null;
  /** Tổng Số lượng tồn (thực tế kiểm kê) */
  totalQty?: number | null;

  createdBy?: string | null;
  createdAt?: string | null;
  updatedBy?: string | null;
  updatedAt?: string | null;

  // ----- Luồng duyệt (StockCardWorkflowSupport, inout-service) -------------------------------
  /** Gửi duyệt trong hệ thống hay văn bản đã duyệt bên ngoài — xem `QualitySubmitRequest`. */
  signSubmitMode?: string | null;
  extApprovalNo?: string | null;
  /** ISO `yyyy-MM-dd`. */
  extApprovalDate?: string | null;
  approvedDate?: string | null;
  /** Người bấm Phê duyệt gần nhất */
  approvedBy?: string | null;
  /**
   * BE tính: người đang đăng nhập được Hủy không — chỉ người đã Phê duyệt gần nhất (quy-uoc-ql-nk.md); thẻ chưa ghi
   * người duyệt (trình duyệt bên ngoài / duyệt trước 28/10) thì ai cũng Hủy được, như prototype.
   */
  cancellable?: boolean | null;
  rejectReason?: string | null;
  rejectedDate?: string | null;
  cancelReason?: string | null;
  cancelledDate?: string | null;
}

/**
 * Payload create/update. Danh sách hàng + tồn hệ thống do backend tự lấy theo `warehouseId` +
 * `unitPrices` + `goodsCategoryId` (loại hàng đang chọn ở màn danh sách); `lines` chỉ mang số thực tế, khớp theo
 * (`goodsId`, `unitPrice`).
 */
export interface StockCardRequest {
  stockCardId?: number | null;
  goodsCategoryId: number | null;
  cutoffTime: string | null;
  /** Lô; bỏ trống Lô thì là Ngăn */
  warehouseId: number | null;
  /** Chọn 1 hoặc nhiều đơn giá (the-kiem-ke.md) */
  unitPrices: number[];
  description: string | null;
  lines: Array<{ goodsId: number | null; unitPrice: number | null; actualQty: number | null }>;
  /**
   * Chỉ khi "Lưu và gửi duyệt": hình thức trình ký đi kèm để backend lưu + gửi duyệt trong MỘT transaction.
   * `documentIds` = id văn bản đã upload trước (bắt buộc khi trình ký ngoài hệ thống).
   */
  submit?: (StockCardSubmitRequest & { documentIds?: number[] | null }) | null;
}

export interface StockCardSearchCriteria {
  goodsCategoryId?: number | null;
  keyword?: string | null;
  goodsName?: string | null;
  siteId?: number | null;
  buildingId?: number | null;
  approvalStatus?: string | null;
  /** `yyyy-MM-dd` */
  cutoffFrom?: string | null;
  cutoffTo?: string | null;
}

/** Dữ liệu truyền xuống trang chi tiết. */
export interface StockCardFormData {
  mode: StockCardDialogMode;
  goodsCategoryId: number | null;
  flow: StockCardFlow;
  editData?: StockCardRecord;
}

/**
 * Kết quả trang chi tiết trả về khi Lưu. "Lưu và gửi duyệt" chọn hình thức trình ký TRƯỚC rồi mới lưu
 * (the-kiem-ke.md:163); backend lưu và gửi duyệt cùng một transaction nên `submitted` = true nghĩa là thẻ
 * đã được gửi duyệt xong (bản ghi trả về mang trạng thái mới).
 */
export type StockCardSavedResult = StockCardDialogResult<StockCardRecord> & {
  submitted?: boolean;
  /** Hình thức trình ký đã chọn khi "Lưu và gửi duyệt" — chọn nhãn toast (trong hệ thống / bên ngoài). */
  signSubmitMode?: StockCardSubmitRequest['signSubmitMode'];
};

/** Dữ liệu bản in "THẺ KIỂM KÊ" — dựng từ bản ghi đã lưu hoặc từ form đang nhập. */
export interface StockCardPrintData {
  branchName: string;
  siteName: string;
  buildingName: string;
  compartmentName: string;
  lotName: string;
  /** Mã QHNS của Chi cục */
  budgetRelCode: string | null;
  cutoffTime: string | null;
  cardDate: string | null;
  description: string | null;
  /** Đơn giá in theo từng dòng (`StockLedgerLine.unitPrice`) */
  lines: StockLedgerLine[];
}
