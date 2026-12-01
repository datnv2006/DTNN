import { ParamOptionRow } from '../dto/report-viewer.dto';

/** Một cột của ô chọn dạng lưới. `key` là tên cột THẬT trong kết quả nguồn (đã khớp hoa thường). */
export interface ParamGridColumn {
  key: string;
  header: string;
  /** Độ rộng CSS (`100px`); `null` ⇒ cột tự giãn. */
  width: string | null;
}

/** Tách `a, b ,c` theo dấu phẩy — GIỮ ô rỗng để tiêu đề / độ rộng khớp đúng vị trí cột. */
const splitList = (value?: string | null): string[] => (value ?? '').split(',').map((item) => item.trim());

const columnOf = (row: ParamOptionRow | undefined, name: string): string =>
  (row && Object.keys(row).find((key) => key.toLowerCase() === name.toLowerCase())) || name;

/**
 * Lưới cột của ô chọn từ cấu hình tham số: `COLUMNS_SHOW` (cột), `HEADERS_SHOW` (tiêu đề),
 * `SIZE_COLUMNS_SHOW` (độ rộng px) — cùng thứ tự, phân cách dấu phẩy.
 *
 * Không khai cột ⇒ `[]` (ô chọn hiện một nhãn như cũ). Thiếu tiêu đề ⇒ dùng tên cột; độ rộng
 * không phải số px dương ⇒ cột tự giãn. Tên cột so không phân biệt hoa thường (Oracle trả CHỮ HOA).
 */
export function buildParamGridColumns(
  columnsShow?: string | null,
  headersShow?: string | null,
  sizeColumnsShow?: string | null,
  sampleRow?: ParamOptionRow,
): ParamGridColumn[] {
  const headers = splitList(headersShow);
  const sizes = splitList(sizeColumnsShow);
  return splitList(columnsShow).flatMap((name, i) => {
    if (!name) {
      return [];
    }
    return [{ key: columnOf(sampleRow, name), header: headers[i] || name, width: toPixelWidth(sizes[i]) }];
  });
}

/** `100` / `100px` ⇒ `100px`; còn lại (rỗng, `abc`, `0x20`, âm, `%`) ⇒ `null` = tự giãn. Chỉ nhận số thập phân thuần. */
function toPixelWidth(size?: string): string | null {
  const match = /^(\d+(?:\.\d+)?)(?:px)?$/i.exec(size ?? '');
  const px = match ? Number(match[1]) : 0;
  return px > 0 ? `${px}px` : null;
}
