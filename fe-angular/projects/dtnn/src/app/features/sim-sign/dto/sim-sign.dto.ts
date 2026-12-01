/** Kiểu dữ liệu của hợp đồng ký số SIM (ĐT §7, §8) — chỉ phần FE dùng. */

/** `GET /config-engine/api/sim-sign/config`. `pinOnWeb`: true = nhập PIN ngay trên web (fake); false = nhập trên điện thoại. */
export interface SimSignConfig {
  enabled: boolean;
  pinOnWeb: boolean;
  sourceSystem?: string;
}

/** Tài liệu cần ký — `GET <luồng>/{id}/sim-sign/document` (ĐT §8.1). */
export interface SimSignDocument {
  tenFile: string;
  pdfBase64: string;
  viTri?: { trang: number; x1: number; y1: number; x2: number; y2: number } | null;
  sourceSystem: string;
  sourceRef: string;
  lyDo?: string | null;
  moTa?: string | null;
  kyNoiTiep?: boolean;
}

export interface SimCertificate {
  subject: string;
  serial: string;
  notAfter: string;
  checkedAt: string;
}

/** Hồ sơ người ký — ĐT §7.1. */
export interface SignerProfile {
  userId: string;
  hasPhone: boolean;
  phoneMasked: string | null;
  simCertificate: SimCertificate | null;
}

/** Mẫu chữ ký — ĐT §7.3. */
export interface SignatureTemplate {
  id: string;
  name: string;
  code: string | null;
  contentType: string;
  width: number | null;
  height: number | null;
  isDefault: boolean;
  createdAt: string;
}

/** Phần `data` (JSON) của POST/PUT mẫu chữ ký. */
export interface SignatureTemplateInput {
  name: string;
  code?: string;
  width?: number;
  height?: number;
  isDefault: boolean;
}

export interface SimPage<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export type SimTransactionStatus =
  | 'PREPARED'
  | 'WAITING_CONFIRM'
  | 'SIGNATURE_RECEIVED'
  | 'COMPLETED'
  | 'FAILED'
  | 'EXPIRED'
  | 'CANCELLED';

/**
 * Giao dịch ký — ĐT §7.4/7.5. `status` nhận cả chuỗi lạ: server có thể trả trạng thái mới, FE chỉ hỏi tiếp.
 * `string & {}` giữ gợi ý các trạng thái đã biết (`| string` trần nuốt mất union).
 */
export interface SimTransaction {
  transactionId: string;
  status: SimTransactionStatus | (string & {});
  sourceSystem?: string;
  sourceRef?: string;
  expiresAt?: string | null;
  errorCode?: string | null;
  errorMessage?: string | null;
}

/** Thân JSON của `POST <baseUrl>/{id}/sim-sign/transactions`: chỉ vị trí + mẫu chữ ký; PDF do BE tự lấy. */
export interface SimCreateRequest {
  page: number;
  rect: [number, number, number, number];
  templateId: string;
}

/** Nơi gọi: `baseUrl` = gốc API của luồng (vd `/config-engine/api/business-minutes`), `id` = id bản ghi. */
export interface SimSignTarget {
  baseUrl: string;
  id: number | string;
}

/** `signed` = đã ký + lưu; `cancelled` = người dùng bỏ; `disabled` = SIM tắt ⇒ chạy luồng cũ. */
export type SimSignOutcome = 'signed' | 'cancelled' | 'disabled';

/** Khung chữ ký, toạ độ pixel trên viewport đang hiển thị, gốc ở góc trên trái trang. */
export interface SignFrame {
  x: number;
  y: number;
  w: number;
  h: number;
}
