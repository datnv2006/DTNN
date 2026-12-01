/**
 * Định dạng số dùng CHUNG toàn app (Rule/frontend-angular.md §11.3).
 *
 * Chốt với tester/BA:
 * - Tối đa **2 chữ số thập phân** cho tiền tệ, khối lượng, độ dài. Ngoại lệ giữ nguyên độ chính
 *   xác: chỉ tiêu chất lượng (4), định mức hao hụt % (4), toạ độ GPS (6), giá trị động EAV (4).
 * - Hiển thị: phân cách nghìn bằng `.`, thập phân bằng `,` → `1.234.567,89`.
 * - API truyền **số JSON thô** (`1234567.89`); phân cách chỉ thuộc tầng hiển thị.
 */

/** Số chữ số thập phân mặc định (tiền tệ / khối lượng / độ dài). */
export const DEFAULT_FRACTION_DIGITS = 2;

/** Ngoại lệ giữ độ chính xác cao hơn mặc định — xem §11.3. */
export const PRECISION = {
  /** Chỉ tiêu chất lượng. */
  QUALITY: 4,
  /** Định mức hao hụt (%). */
  LOSS_RATE: 4,
  /** Toạ độ GPS. */
  GPS: 6,
  /** Giá trị thuộc tính động (EAV). */
  DYNAMIC_ATTRIBUTE: 4,
} as const;

/**
 * Làm tròn **half-up** (≥ 0,5 lên) cho khớp `BigDecimal.HALF_UP` của backend.
 *
 * Quy về số nguyên trước khi chia để tránh sai số dấu phẩy động của JS
 * (`0.1 + 0.2 = 0.30000000000000004`). `Number.EPSILON` bù trường hợp giá trị đã lệch sẵn
 * một vài ulp trước khi vào đây (vd `1.005` thực chất là `1.00499999999999989`).
 */
export const roundHalfUp = (value: number, fractionDigits = DEFAULT_FRACTION_DIGITS): number => {
  if (!Number.isFinite(value)) {
    return 0;
  }
  const factor = 10 ** fractionDigits;
  const scaled = value * factor;
  const nudged = scaled >= 0 ? scaled + Number.EPSILON * Math.abs(scaled) : scaled - Number.EPSILON * Math.abs(scaled);
  const rounded = scaled >= 0 ? Math.round(nudged) : -Math.round(-nudged);
  return rounded / factor;
};

/**
 * Số → chuỗi hiển thị `1.234.567,89`. Số âm giữ dấu `-` đằng trước.
 *
 * @param fractionDigits số chữ số thập phân TỐI ĐA; phần thập phân bằng 0 thì không hiện.
 */
export const formatNumber = (
  value?: number | string | null,
  fractionDigits = DEFAULT_FRACTION_DIGITS,
): string => {
  if (value === null || value === undefined || value === '') {
    return '';
  }
  const numeric = typeof value === 'number' ? value : Number(value);
  if (!Number.isFinite(numeric)) {
    return '';
  }
  return roundHalfUp(numeric, fractionDigits).toLocaleString('vi-VN', {
    minimumFractionDigits: 0,
    maximumFractionDigits: fractionDigits,
  });
};

/**
 * Chuỗi người dùng gõ (`1.234.567,89`) → số thô để gửi API.
 *
 * Trả `null` khi rỗng hoặc không phải số — bên gọi tự quyết coi đó là lỗi hay bỏ qua.
 */
export const parseNumber = (value?: string | number | null): number | null => {
  if (value === null || value === undefined || value === '') {
    return null;
  }
  if (typeof value === 'number') {
    return Number.isFinite(value) ? value : null;
  }
  const normalized = value.trim().replaceAll('.', '').replace(',', '.');
  const numeric = Number(normalized);
  return Number.isFinite(numeric) ? numeric : null;
};
