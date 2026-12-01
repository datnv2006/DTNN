/**
 * Tên lưới (DOC_TYPE_GRID.NAME) có thể chứa biến `{FIELD_KEY}` — thay bằng NHÃN của ô cùng tên trên form
 * (vd "Đại diện Chi cục … {ORG_UNIT_ID}" ⇒ tên đơn vị). Ô chưa có giá trị ⇒ bỏ cụm biến, không để `{…}` lộ ra màn hình.
 * Biến có thể kèm chữ dự phòng `{FIELD_KEY|chữ dự phòng}`: ô chưa có giá trị thì hiện chữ dự phòng
 * (vd "Bên nhận — Đại diện {TEST_ORG_NAME|đơn vị thử nghiệm}").
 * Hậu tố `:lower` viết thường nhãn khi chèn giữa câu (vd nhãn cột lưới "… lô/ngăn {GOODS_CATEGORY:lower|thóc (gạo)} …"
 * ⇒ "… lô/ngăn muối …"); chữ dự phòng giữ nguyên như khai.
 */

const VARIABLE_RE = /\{(\w+)(:lower)?(?:\|([^}]*))?\}/g;

/** Nhãn hiển thị của giá trị ô `key` (ô chọn: nhãn của lựa chọn đang chọn), `undefined` khi ô chưa có giá trị. */
export type GridTitleValueOf = (key: string) => string | undefined;

export function resolveGridTitle(raw: string, labelOf: GridTitleValueOf): string {
  if (!raw.includes('{')) {
    return raw;
  }
  const text = raw.replaceAll(
    VARIABLE_RE,
    (_m, key: string, lower?: string, fallback?: string) => {
      const label = labelOf(key);
      if (label === undefined) {
        return fallback?.trim() ?? '';
      }
      return lower ? label.toLocaleLowerCase('vi') : label;
    },
  );
  return (
    trimTrailingSeparators(text.replaceAll(/\s{2,}/g, ' ')).trim() || stripBraceGroups(raw).trim()
  );
}

/** Bỏ đuôi gồm khoảng trắng và `-—–:` (tương đương `/[\s\-—–:]+$/`, nhưng chạy tuyến tính). */
function trimTrailingSeparators(text: string): string {
  let end = text.length;
  while (end > 0 && /[\s\-—–:]/.test(text[end - 1])) {
    end--;
  }
  return text.slice(0, end);
}

/** Bỏ mọi cụm `{…}` (tương đương `replaceAll(/\{[^}]*\}/g, '')`, nhưng chạy tuyến tính). */
function stripBraceGroups(text: string): string {
  let result = '';
  let pos = 0;
  for (;;) {
    const open = text.indexOf('{', pos);
    const close = open < 0 ? -1 : text.indexOf('}', open + 1);
    if (close < 0) {
      return result + text.slice(pos);
    }
    result += text.slice(pos, open);
    pos = close + 1;
  }
}
