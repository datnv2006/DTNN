/**
 * Đọc số thành chữ tiếng Việt cho ô "Bằng chữ" (vd Bảng kê cân hàng: Bằng chữ = Tổng trọng lượng hàng đã trừ bì, kèm đơn vị
 * tính — bang-ke-can-hang.md:218). Hỗ trợ số không âm đến hàng nghìn tỷ, phần thập phân đọc từng chữ số sau "phẩy".
 */

const DIGITS = ['không', 'một', 'hai', 'ba', 'bốn', 'năm', 'sáu', 'bảy', 'tám', 'chín'];
const GROUPS = ['', 'nghìn', 'triệu', 'tỷ'];

/** Chữ số hàng đơn vị đứng sau "mươi" (ten > 1): 1 ⇒ mốt, 4 ⇒ tư, 5 ⇒ lăm. */
function unitAfterTens(unit: number): string {
  if (unit === 1) {
    return 'mốt';
  }
  if (unit === 4) {
    return 'tư';
  }
  return unit === 5 ? 'lăm' : DIGITS[unit];
}

/** Phần chục + đơn vị của một nhóm 3 chữ số; `pad` = có hàng trăm đứng trước (đọc "linh"). */
function readTensAndUnit(ten: number, unit: number, pad: boolean): string[] {
  if (ten > 1) {
    return unit > 0 ? [`${DIGITS[ten]} mươi`, unitAfterTens(unit)] : [`${DIGITS[ten]} mươi`];
  }
  if (ten === 1) {
    if (unit === 0) {
      return ['mười'];
    }
    return ['mười', unit === 5 ? 'lăm' : DIGITS[unit]];
  }
  if (unit === 0) {
    return [];
  }
  return pad ? ['linh', unit === 5 ? 'năm' : DIGITS[unit]] : [DIGITS[unit]];
}

/** Đọc một nhóm 3 chữ số (0–999); `full` = có nhóm cao hơn đứng trước ⇒ đọc đủ "không trăm" / "linh". */
function readTriple(n: number, full: boolean): string {
  const hundred = Math.floor(n / 100);
  const ten = Math.floor((n % 100) / 10);
  const unit = n % 10;
  const pad = hundred > 0 || full;
  const parts: string[] = [];
  if (pad) {
    parts.push(`${DIGITS[hundred]} trăm`);
  }
  parts.push(...readTensAndUnit(ten, unit, pad));
  return parts.join(' ');
}

function readInteger(value: number): string {
  if (value === 0) {
    return DIGITS[0];
  }
  const triples: number[] = [];
  for (let rest = value; rest > 0; rest = Math.floor(rest / 1000)) {
    triples.push(rest % 1000);
  }
  const parts: string[] = [];
  for (let i = triples.length - 1; i >= 0; i--) {
    if (triples[i] === 0) {
      continue;
    }
    // Nhóm không phải nhóm đầu mà có số trăm bằng 0 vẫn đọc "không trăm" (1.001 = một nghìn không trăm linh một)
    const full = i < triples.length - 1;
    parts.push(readTriple(triples[i], full), GROUPS[i % GROUPS.length]);
  }
  return parts.filter(Boolean).join(' ');
}

/** `null` khi không phải số hữu hạn không âm hoặc vượt giới hạn đọc được. */
export function numberToVietnameseWords(value: number | string | null | undefined): string | null {
  if (typeof value === 'string' && value.trim() === '') {
    return null;
  }
  const n = typeof value === 'string' ? Number(value.trim().replace(',', '.')) : value;
  if (n === null || n === undefined || !Number.isFinite(n) || n < 0 || n >= 1e15) {
    return null;
  }
  const [intPart, fracPart] = String(n).split('.');
  const words = readInteger(Number(intPart));
  if (!fracPart) {
    return words;
  }
  return `${words} phẩy ${[...fracPart].map((d) => DIGITS[Number(d)]).join(' ')}`;
}

/** Câu "Bằng chữ": viết hoa chữ đầu, kèm đơn vị tính nếu có. Rỗng khi chưa có số. */
export function amountInWords(value: number | string | null | undefined, unit?: string | null): string {
  const words = numberToVietnameseWords(value);
  if (words === null) {
    return '';
  }
  const text = `${words.charAt(0).toUpperCase()}${words.slice(1)}`;
  return unit?.trim() ? `${text} ${unit.trim()}` : text;
}
